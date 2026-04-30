package com.example.mapapp.record

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.example.mapapp.NavRegion
import com.example.mapapp.draw.DocumentUriIo
import com.example.mapapp.utils.isCoordinateInsideBounds
import com.example.mapapp.utils.normalizeFileNameWithExtension
import com.example.mapapp.utils.stripOptionalFileExtension
import io.jenetics.jpx.GPX
import io.jenetics.jpx.Metadata
import io.jenetics.jpx.Track
import io.jenetics.jpx.TrackSegment
import io.jenetics.jpx.WayPoint
import io.jenetics.jpx.XMLProvider
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.StringWriter
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

class RouteGpxRepository(private val filesDir: File) {
    constructor(context: Context) : this(context.filesDir)

    fun routesDirectory(): File = File(filesDir, ROUTES_DIRECTORY_NAME).also(File::mkdirs)

    fun listSavedRecordings(regionId: String): List<SavedRouteRecording> {
        if (regionId.isBlank()) {
            return emptyList()
        }
        val routeFiles = routesDirectory()
            .listFiles()
            .orEmpty()
            .asSequence()
            .filter { file -> file.isFile && file.extension.equals("gpx", ignoreCase = true) }
            .toList()
        val recordings = routeFiles
            .asSequence()
            .mapNotNull { file -> parseSavedRecording(file, regionId) }
            .sortedByDescending(SavedRouteRecording::updatedAtEpochMs)
            .toList()
        return recordings
    }

    fun deleteSavedRecording(recording: SavedRouteRecording): Boolean =
        recording.backingFile.delete()

    fun renameSavedRecording(
        recording: SavedRouteRecording,
        requestedName: String,
    ): SavedRouteRecording {
        val sanitizedFileName = sanitizeRouteFileName(requestedName)
        val renamedRouteName = stripOptionalFileExtension(sanitizedFileName, ".gpx")
        val targetFile = File(routesDirectory(), sanitizedFileName)
        val document = readRouteDocument(recording.backingFile.toPath()).document
        document.renameRoute(renamedRouteName)

        writeDocument(
            document = document,
            outputFile = targetFile,
        )

        if (recording.backingFile.absolutePath != targetFile.absolutePath &&
            recording.backingFile.exists() &&
            !recording.backingFile.delete()
        ) {
            targetFile.delete()
            error("Failed to delete original route file ${recording.backingFile.absolutePath}")
        }

        return SavedRouteRecording(
            id = targetFile.absolutePath,
            name = renamedRouteName,
            savedAtEpochMs = recording.savedAtEpochMs,
            updatedAtEpochMs = targetFile.lastModified().takeIf { it > 0L }
                ?: System.currentTimeMillis(),
            backingFile = targetFile,
            regionMetadata = recording.regionMetadata,
        )
    }

    fun buildDefaultFileName(
        exportedAtEpochMillis: Long,
        regionSlug: String?,
    ): String {
        val timestamp = FILE_NAME_TIME_FORMATTER.format(
            Instant.ofEpochMilli(exportedAtEpochMillis).atOffset(ZoneOffset.UTC)
        )
        val suffix = sanitizeRouteFileStem(regionSlug).ifBlank { "route" }
        return "${timestamp}_${suffix}"
    }

    fun sanitizeRouteFileName(input: String): String {
        val stem = sanitizeRouteFileStem(
            stripOptionalFileExtension(input, ".gpx")
        )
        return normalizeFileNameWithExtension(stem.ifBlank { "route" }, ".gpx")
    }

    fun saveRoute(
        route: RecordedRoute,
        requestedFileName: String,
    ): File {
        val outputFile = File(routesDirectory(), sanitizeRouteFileName(requestedFileName))
        val document = buildGpxDocument(route)
        outputFile.outputStream().use { outputStream ->
            val transformer = TransformerFactory.newInstance().newTransformer().apply {
                setOutputProperty(OutputKeys.INDENT, "yes")
                setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2")
            }
            transformer.transform(DOMSource(document), StreamResult(outputStream))
        }
        return outputFile
    }

    fun importRouteFromUri(
        contentResolver: ContentResolver,
        sourceUri: Uri,
        availableRegionsRoot: NavRegion?,
    ): ImportedRouteSaveResult {
        val sourceBytes = contentResolver.openInputStream(sourceUri)
            ?.use(InputStream::readBytes)
            ?: throw GpxImportException("Unable to open the selected GPX file.")
        val importedPayload = importRouteBytes(
            sourceBytes = sourceBytes,
            fileDisplayName = DocumentUriIo.resolveDisplayName(
                contentResolver = contentResolver,
                sourceUri = sourceUri,
            ),
            availableRegionsRoot = availableRegionsRoot,
        )
        importedPayload.document.prepareImportedRouteDocument(importedPayload.route)
        val savedFile =
            File(routesDirectory(), sanitizeRouteFileName(importedPayload.requestedFileName))
        writeDocument(
            document = importedPayload.document,
            outputFile = savedFile,
        )
        val savedAtEpochMs = importedPayload.route.exportedAtEpochMillis
        val updatedAtEpochMs = savedFile.lastModified()
            .takeIf { it > 0L }
            ?.coerceAtLeast(savedAtEpochMs)
            ?: savedAtEpochMs
        return ImportedRouteSaveResult(
            recording = SavedRouteRecording(
                id = savedFile.absolutePath,
                name = importedPayload.route.name,
                savedAtEpochMs = savedAtEpochMs,
                updatedAtEpochMs = updatedAtEpochMs,
                backingFile = savedFile,
                regionMetadata = importedPayload.route.regionMetadata
                    ?: error("Imported GPX route is missing region metadata."),
            ),
            usedFallbackRegionMetadata = importedPayload.usedFallbackRegionMetadata,
        )
    }

    fun readRouteDocument(path: Path): ParsedRouteDocument =
        ParsedRouteDocument(document = readRouteXmlDocument(path))

    internal fun importRouteBytes(
        sourceBytes: ByteArray,
        fileDisplayName: String?,
        availableRegionsRoot: NavRegion?,
    ): ImportedRoutePayload {
        val document = try {
            readRouteXmlDocument(sourceBytes)
        } catch (error: Exception) {
            throw GpxImportException("Invalid GPX file.", error)
        }
        val parsed = ParsedRouteDocument(document)
        val points = parsed.trackPoints()
        if (points.isEmpty()) {
            throw GpxImportException("GPX file does not contain any valid track points.")
        }
        val importedName = parsed.importedRouteName(fileDisplayName)
        val resolvedRegionMetadata = parsed.recordingRegionMetadata()
            ?.takeIf { !it.regionId.isNullOrBlank() }
            ?: inferRouteRegionMetadata(
                points = points,
                availableRegionsRoot = availableRegionsRoot,
            )
        val requestedFileName = fileDisplayName
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: importedName
        return ImportedRoutePayload(
            document = document,
            route = RecordedRoute(
                name = importedName,
                exportedAtEpochMillis = parsed.importedRouteExportedAtEpochMillis(),
                recordedDurationMillis = parsed.routeRecordedDurationMillis(),
                points = points,
                regionMetadata = resolvedRegionMetadata,
            ),
            requestedFileName = requestedFileName,
            usedFallbackRegionMetadata = resolvedRegionMetadata.source == IMPORT_INFERRED_REGION_SOURCE,
        )
    }

    fun loadSavedRoute(recording: SavedRouteRecording): RecordedRoute? = runCatching {
        val parsed = readRouteDocument(recording.backingFile.toPath())
        val points = parsed.trackPoints()
        RecordedRoute(
            name = parsed.routeName()?.takeUnless { it.isBlank() } ?: recording.name,
            exportedAtEpochMillis = parsed.routeExportedAtEpochMillis()
                ?: recording.savedAtEpochMs,
            recordedDurationMillis = parsed.routeRecordedDurationMillis(),
            points = points,
            regionMetadata = parsed.recordingRegionMetadata() ?: recording.regionMetadata,
        )
    }.getOrNull()

    private fun readRouteXmlDocument(path: Path): Document = XMLProvider.provider()
        .documentBuilderFactory()
        .newDocumentBuilder()
        .parse(path.toFile())

    private fun readRouteXmlDocument(sourceBytes: ByteArray): Document = XMLProvider.provider()
        .documentBuilderFactory()
        .newDocumentBuilder()
        .parse(ByteArrayInputStream(sourceBytes))

    internal fun buildGpxDocument(route: RecordedRoute): Document {
        val serialized = ByteArrayOutputStream().use { outputStream ->
            GPX.Writer.DEFAULT.write(buildBaseGpx(route), outputStream)
            outputStream.toByteArray()
        }
        val document = XMLProvider.provider()
            .documentBuilderFactory()
            .newDocumentBuilder()
            .parse(ByteArrayInputStream(serialized))
        appendRouteMetadataExtensions(document, route)
        appendTrackPointExtensions(document, route.points)
        return document
    }

    internal fun serializeDocument(document: Document): String {
        val output = StringWriter()
        val transformer = newXmlTransformer()
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
        transformer.transform(DOMSource(document), StreamResult(output))
        return output.toString()
    }

    fun serializeRoute(route: RecordedRoute): String {
        return serializeDocument(buildGpxDocument(route))
    }

    private fun buildBaseGpx(route: RecordedRoute): GPX {
        val metadata = Metadata.builder()
            .name(route.name)
            .desc(buildDescription(route.regionMetadata))
            .time(Instant.ofEpochMilli(route.exportedAtEpochMillis))
            .build()

        val trackSegment = TrackSegment.builder().apply {
            route.points.forEach { point ->
                addPoint(
                    WayPoint.builder()
                        .lat(point.latitude)
                        .lon(point.longitude)
                        .time(Instant.ofEpochMilli(point.timeEpochMillis))
                        .apply {
                            point.elevationMeters?.let(::ele)
                        }
                        .build()
                )
            }
        }.build()

        val track = Track.builder()
            .name(route.name)
            .addSegment(trackSegment)
            .build()

        return GPX.builder()
            .creator(GPX_CREATOR)
            .metadata(metadata)
            .addTrack(track)
            .build()
    }

    private fun buildDescription(regionMetadata: RecordingRegionMetadata?): String? {
        regionMetadata ?: return null
        return listOfNotNull(
            regionMetadata.regionName,
            regionMetadata.regionId?.let { "id=$it" },
            "source=${regionMetadata.source}",
        ).joinToString(separator = " | ")
    }

    private fun writeDocument(
        document: Document,
        outputFile: File,
    ) {
        outputFile.parentFile?.mkdirs()
        outputFile.outputStream().use { outputStream ->
            newXmlTransformer().transform(DOMSource(document), StreamResult(outputStream))
        }
    }

    private fun newXmlTransformer() = TransformerFactory.newInstance().newTransformer().apply {
        setOutputProperty(OutputKeys.INDENT, "yes")
        setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2")
    }

    private fun appendRouteMetadataExtensions(
        document: Document,
        route: RecordedRoute,
    ) {
        val metadataElement = document.getElementsByTagName("metadata")
            .item(0) as? Element ?: return
        val extensionsElement = document.createExtensionsElement()
        val routeElement = document.createMapAppElement("route")
        routeElement.appendTextChild("name", route.name)
        routeElement.appendTextChild(
            "exportedAt",
            Instant.ofEpochMilli(route.exportedAtEpochMillis).toString()
        )
        route.recordedDurationMillis?.let { durationMillis ->
            routeElement.appendTextChild(
                "recordedDurationMillis",
                durationMillis.toString()
            )
        }
        route.regionMetadata?.let { metadata ->
            val regionElement = document.createMapAppElement("region")
            metadata.regionId?.let { regionElement.appendTextChild("id", it) }
            metadata.regionName?.let { regionElement.appendTextChild("name", it) }
            metadata.regionSlug?.let { regionElement.appendTextChild("slug", it) }
            regionElement.appendTextChild("source", metadata.source)
            metadata.mapOpenKey?.let { regionElement.appendTextChild("mapOpenKey", it) }
            metadata.bounds?.let { bounds ->
                val boundsElement = document.createMapAppElement("bounds")
                boundsElement.appendTextChild("north", bounds.north.toString())
                boundsElement.appendTextChild("east", bounds.east.toString())
                boundsElement.appendTextChild("south", bounds.south.toString())
                boundsElement.appendTextChild("west", bounds.west.toString())
                regionElement.appendChild(boundsElement)
            }
            routeElement.appendChild(regionElement)
        }
        extensionsElement.appendChild(routeElement)
        metadataElement.appendChild(extensionsElement)
    }

    private fun appendTrackPointExtensions(
        document: Document,
        points: List<RecordedTrackPoint>,
    ) {
        val trackPointNodes = document.getElementsByTagName("trkpt")
        points.forEachIndexed { index, point ->
            val trackPointElement = trackPointNodes.item(index) as? Element ?: return@forEachIndexed
            val pointExtensions = document.createExtensionsElement()
            var hasExtensions = false

            point.speedMetersPerSecond?.let {
                pointExtensions.appendChild(
                    document.createMapAppElement("speedMetersPerSecond").also { element ->
                        element.textContent = it.toString()
                    })
                hasExtensions = true
            }
            point.bearingDegrees?.let {
                pointExtensions.appendChild(
                    document.createMapAppElement("bearingDegrees").also { element ->
                        element.textContent = it.toString()
                    })
                hasExtensions = true
            }
            point.horizontalAccuracyMeters?.let {
                pointExtensions.appendChild(
                    document.createMapAppElement("horizontalAccuracyMeters").also { element ->
                        element.textContent = it.toString()
                    })
                hasExtensions = true
            }
            point.verticalAccuracyMeters?.let {
                pointExtensions.appendChild(
                    document.createMapAppElement("verticalAccuracyMeters").also { element ->
                        element.textContent = it.toString()
                    })
                hasExtensions = true
            }

            if (hasExtensions) {
                trackPointElement.appendChild(pointExtensions)
            }
        }
    }

    private fun sanitizeRouteFileStem(input: String?): String = input
        ?.trim()
        ?.lowercase()
        ?.replace(INVALID_ROUTE_FILE_NAME_CHARS, "_")
        ?.replace(DUPLICATE_UNDERSCORES, "_")
        ?.trim('_')
        .orEmpty()

    private fun parseSavedRecording(
        file: File,
        expectedRegionId: String,
    ): SavedRouteRecording? {
        val parsed = runCatching { readRouteDocument(file.toPath()) }
            .getOrNull()
            ?: return null
        val regionMetadata = parsed.recordingRegionMetadata()
        if (regionMetadata == null) return null
        if (regionMetadata.regionId != expectedRegionId) {
            return null
        }

        val savedAtEpochMs = parsed.routeExportedAtEpochMillis()
            ?: file.lastModified().takeIf { it > 0L }
            ?: 0L
        val updatedAtEpochMs = file.lastModified()
            .takeIf { it > 0L }
            ?.coerceAtLeast(savedAtEpochMs)
            ?: savedAtEpochMs

        return SavedRouteRecording(
            id = file.absolutePath,
            name = parsed.routeName()?.takeUnless { it.isBlank() } ?: file.nameWithoutExtension,
            savedAtEpochMs = savedAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
            backingFile = file,
            regionMetadata = regionMetadata,
        )
    }

    private fun inferRouteRegionMetadata(
        points: List<RecordedTrackPoint>,
        availableRegionsRoot: NavRegion?,
    ): RecordingRegionMetadata {
        val matchedRegion = findMatchingLeafRegion(
            routeStart = points.firstOrNull()
                ?: throw GpxImportException("GPX file does not contain any valid track points."),
            routeEnd = points.lastOrNull()
                ?: throw GpxImportException("GPX file does not contain any valid track points."),
            root = availableRegionsRoot,
        ) ?: throw GpxImportException("No available region contains this route.")
        return RecordingRegionMetadata(
            regionId = matchedRegion.id,
            regionName = matchedRegion.name,
            regionSlug = slugifyRegionValue(matchedRegion.name.ifBlank { matchedRegion.id }),
            source = IMPORT_INFERRED_REGION_SOURCE,
            bounds = RegionBoundsSnapshot(
                north = matchedRegion.bounds.latitudeNorth,
                east = matchedRegion.bounds.longitudeEast,
                south = matchedRegion.bounds.latitudeSouth,
                west = matchedRegion.bounds.longitudeWest,
            ),
        )
    }

    private fun findMatchingLeafRegion(
        routeStart: RecordedTrackPoint,
        routeEnd: RecordedTrackPoint,
        root: NavRegion?,
    ): NavRegion? {
        root ?: return null
        return flattenLeafRegions(root).firstOrNull { region ->
            region.id.isNotBlank() &&
                    isCoordinateInsideBounds(
                        routeStart.latitude,
                        routeStart.longitude,
                        region.bounds
                    ) &&
                    isCoordinateInsideBounds(routeEnd.latitude, routeEnd.longitude, region.bounds)
        }
    }

    private fun flattenLeafRegions(region: NavRegion): Sequence<NavRegion> =
        if (region.subRegions.isEmpty()) {
            sequenceOf(region)
        } else {
            region.subRegions.asSequence().flatMap(::flattenLeafRegions)
        }

    private fun slugifyRegionValue(value: String?): String? = value
        ?.trim()
        ?.lowercase()
        ?.replace(Regex("[^a-z0-9_-]+"), "_")
        ?.replace(Regex("_+"), "_")
        ?.trim('_')
        ?.takeIf { it.isNotBlank() }

    private fun Document.createExtensionsElement(): Element =
        createElement("extensions").apply {
            setAttribute("xmlns:mapapp", GPX_EXTENSIONS_NAMESPACE)
        }

    private fun Document.createMapAppElement(localName: String): Element =
        createElementNS(GPX_EXTENSIONS_NAMESPACE, "mapapp:$localName")

    private fun Element.appendTextChild(
        localName: String,
        value: String,
    ) {
        ownerDocument.createMapAppElement(localName).also { child ->
            child.textContent = value
            appendChild(child)
        }
    }

    companion object {
        private const val GPX_CREATOR = "MapApp"
        private const val ROUTES_DIRECTORY_NAME = "routes"
        private const val GPX_EXTENSIONS_NAMESPACE = "https://mapapp.example/gpx/extensions/v1"
        internal const val IMPORT_INFERRED_REGION_SOURCE = "import_inferred_online_region"
        internal const val GPX_EXTENSIONS_NAMESPACE_VALUE = GPX_EXTENSIONS_NAMESPACE
        private val INVALID_ROUTE_FILE_NAME_CHARS = Regex("[^a-z0-9_-]+")
        private val DUPLICATE_UNDERSCORES = Regex("_+")
        private val FILE_NAME_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}

data class ImportedRoutePayload(
    val document: Document,
    val route: RecordedRoute,
    val requestedFileName: String,
    val usedFallbackRegionMetadata: Boolean,
)

data class ImportedRouteSaveResult(
    val recording: SavedRouteRecording,
    val usedFallbackRegionMetadata: Boolean,
)

class GpxImportException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

interface ParsedRouteDocumentView {
    val document: Document

    fun metadataExtension(localName: String): String? = findExtensionText(
        parentTag = "metadata",
        localName = localName,
    )

    fun pointExtension(pointIndex: Int, localName: String): String? {
        val pointElement =
            document.getElementsByTagName("trkpt").item(pointIndex) as? Element ?: return null
        val extensionElements = pointElement.getElementsByTagNameNS(
            RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
            localName,
        )
        return extensionElements.item(0)?.textContent
    }

    fun routeName(): String? = routeExtensionElement()
        ?.extensionChildText("name")
        ?.takeUnless(String::isBlank)

    fun routeExportedAtEpochMillis(): Long? = routeExtensionElement()
        ?.extensionChildText("exportedAt")
        ?.let { exportedAt -> runCatching { Instant.parse(exportedAt).toEpochMilli() }.getOrNull() }

    fun routeRecordedDurationMillis(): Long? = routeExtensionElement()
        ?.extensionChildText("recordedDurationMillis")
        ?.toLongOrNull()

    fun importedRouteName(fileDisplayName: String?): String = routeName()
        ?: metadataName()
        ?: firstTrackName()
        ?: fileDisplayName
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf(String::isNotEmpty)
        ?: "Imported route"

    fun importedRouteExportedAtEpochMillis(): Long = routeExportedAtEpochMillis()
        ?: metadataTimeEpochMillis()
        ?: System.currentTimeMillis()

    fun trackPoints(): List<RecordedTrackPoint> {
        val trackPointNodes = document.getElementsByTagName("trkpt")
        val points = buildList {
            for (index in 0 until trackPointNodes.length) {
                val pointElement = trackPointNodes.item(index) as? Element ?: continue
                val rawLatitude = pointElement.getAttribute("lat")
                val rawLongitude = pointElement.getAttribute("lon")
                val latitude = rawLatitude.toDoubleOrNull()
                val longitude = rawLongitude.toDoubleOrNull()
                if (latitude == null || longitude == null) {
                    continue
                }
                val rawTime = pointElement.directChildText("time")
                val rawElevation = pointElement.directChildText("ele")
                val extensionsElement = pointElement.directChildElement("extensions")
                val rawSpeed = extensionsElement.extensionChildText("speedMetersPerSecond")
                val rawBearing = extensionsElement.extensionChildText("bearingDegrees")
                val rawHorizontalAccuracy = extensionsElement.extensionChildText(
                    "horizontalAccuracyMeters"
                )
                val rawVerticalAccuracy = extensionsElement.extensionChildText(
                    "verticalAccuracyMeters"
                )
                val parsedTime = rawTime
                    ?.let { candidateTime ->
                        runCatching { Instant.parse(candidateTime).toEpochMilli() }
                            .getOrDefault(0L)
                    } ?: 0L
                val parsedElevation = rawElevation?.toDoubleOrNull()
                val parsedSpeed = rawSpeed?.toDoubleOrNull()
                val parsedBearing = rawBearing?.toDoubleOrNull()
                val parsedHorizontalAccuracy = rawHorizontalAccuracy?.toDoubleOrNull()
                val parsedVerticalAccuracy = rawVerticalAccuracy?.toDoubleOrNull()
                add(
                    RecordedTrackPoint(
                        latitude = latitude,
                        longitude = longitude,
                        timeEpochMillis = parsedTime,
                        elevationMeters = parsedElevation,
                        speedMetersPerSecond = parsedSpeed,
                        bearingDegrees = parsedBearing,
                        horizontalAccuracyMeters = parsedHorizontalAccuracy,
                        verticalAccuracyMeters = parsedVerticalAccuracy,
                    )
                )
            }
        }
        return points
    }

    fun recordingRegionMetadata(): RecordingRegionMetadata? {
        val regionElement = routeExtensionElement()
            ?.directExtensionChild("region")
            ?: return null
        val source = regionElement.extensionChildText("source") ?: return null
        return RecordingRegionMetadata(
            regionId = regionElement.extensionChildText("id"),
            regionName = regionElement.extensionChildText("name"),
            regionSlug = regionElement.extensionChildText("slug"),
            source = source,
            mapOpenKey = regionElement.extensionChildText("mapOpenKey"),
            bounds = regionElement.directExtensionChild("bounds")?.toBoundsSnapshot(),
        )
    }

    private fun findExtensionText(parentTag: String, localName: String): String? {
        val parent = document.getElementsByTagName(parentTag).item(0) as? Element ?: return null
        val elements = parent.getElementsByTagNameNS(
            RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
            localName,
        )
        return elements.item(0)?.textContent
    }

    private fun routeExtensionElement(): Element? = metadataExtensionsElement()
        ?.directExtensionChild("route")

    private fun metadataName(): String? =
        (document.getElementsByTagName("metadata").item(0) as? Element)
            ?.directChildText("name")

    private fun metadataTimeEpochMillis(): Long? =
        (document.getElementsByTagName("metadata").item(0) as? Element)
            ?.directChildText("time")
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

    private fun firstTrackName(): String? =
        (document.getElementsByTagName("trk").item(0) as? Element)
            ?.directChildText("name")

    private fun metadataExtensionsElement(): Element? {
        val metadata = document.getElementsByTagName("metadata").item(0) as? Element ?: return null
        val children = metadata.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            if (child.tagName == "extensions" || child.localName == "extensions") {
                return child
            }
        }
        return null
    }
}

data class ParsedRouteDocument(
    override val document: Document,
) : ParsedRouteDocumentView

private fun Element.directExtensionChild(localName: String): Element? {
    val children = childNodes
    for (index in 0 until children.length) {
        val child = children.item(index) as? Element ?: continue
        if (child.namespaceURI == RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE &&
            child.localName == localName
        ) {
            return child
        }
    }
    return null
}

private fun Element.directChildText(localName: String): String? {
    val children = childNodes
    for (index in 0 until children.length) {
        val child = children.item(index) as? Element ?: continue
        if (child.localName == localName || child.tagName == localName) {
            return child.textContent?.takeUnless(String::isBlank)
        }
    }
    return null
}

private fun Element?.directChildElement(localName: String): Element? {
    this ?: return null
    val children = childNodes
    for (index in 0 until children.length) {
        val child = children.item(index) as? Element ?: continue
        if (child.localName == localName || child.tagName == localName) {
            return child
        }
    }
    return null
}

private fun Element?.extensionChildText(localName: String): String? =
    this?.directExtensionChild(localName)
        ?.textContent
        ?.takeUnless(String::isBlank)

private fun Element.toBoundsSnapshot(): RegionBoundsSnapshot? {
    val north = extensionChildText("north")?.toDoubleOrNull() ?: return null
    val east = extensionChildText("east")?.toDoubleOrNull() ?: return null
    val south = extensionChildText("south")?.toDoubleOrNull() ?: return null
    val west = extensionChildText("west")?.toDoubleOrNull() ?: return null
    return RegionBoundsSnapshot(
        north = north,
        east = east,
        south = south,
        west = west,
    )
}

private fun Document.renameRoute(routeName: String) {
    getElementsByTagName("metadata")
        .item(0)
        ?.let { it as? Element }
        ?.setDirectChildText("name", routeName)

    val trackNodes = getElementsByTagName("trk")
    for (index in 0 until trackNodes.length) {
        val trackElement = trackNodes.item(index) as? Element ?: continue
        trackElement.setDirectChildText("name", routeName)
    }

    val routeElement = (ParsedRouteDocument(document = this)).document
        .getElementsByTagName("metadata")
        .item(0) as? Element
    routeElement
        ?.directChildElement("extensions")
        ?.directExtensionChild("route")
        ?.setExtensionChildText("name", routeName)
}

private fun Document.prepareImportedRouteDocument(route: RecordedRoute) {
    val rootElement = documentElement ?: return
    val metadataElement = (getElementsByTagName("metadata").item(0) as? Element)
        ?: createElement("metadata").also { metadata ->
            val firstTrack = getElementsByTagName("trk").item(0)
            if (firstTrack != null) {
                rootElement.insertBefore(metadata, firstTrack)
            } else {
                rootElement.appendChild(metadata)
            }
        }
    metadataElement.setDirectChildText("name", route.name)
    metadataElement.setDirectChildText(
        "time",
        Instant.ofEpochMilli(route.exportedAtEpochMillis).toString(),
    )
    val extensionsElement = metadataElement.directChildElement("extensions")
        ?: createElement("extensions").also(metadataElement::appendChild)
    extensionsElement.setAttribute(
        "xmlns:mapapp",
        RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE
    )
    val routeElement = extensionsElement.directExtensionChild("route")
        ?: createElementNS(
            RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
            "mapapp:route",
        ).also(extensionsElement::appendChild)
    routeElement.setExtensionChildText("name", route.name)
    routeElement.setExtensionChildText(
        "exportedAt",
        Instant.ofEpochMilli(route.exportedAtEpochMillis).toString(),
    )
    route.recordedDurationMillis?.let { durationMillis ->
        routeElement.setExtensionChildText(
            "recordedDurationMillis",
            durationMillis.toString(),
        )
    } ?: routeElement.removeExtensionChild("recordedDurationMillis")
    route.regionMetadata?.let { metadata ->
        val regionElement = routeElement.directExtensionChild("region")
            ?: createElementNS(
                RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
                "mapapp:region",
            ).also(routeElement::appendChild)
        metadata.regionId?.let { regionElement.setExtensionChildText("id", it) }
        metadata.regionName?.let { regionElement.setExtensionChildText("name", it) }
        metadata.regionSlug?.let { regionElement.setExtensionChildText("slug", it) }
        regionElement.setExtensionChildText("source", metadata.source)
        metadata.mapOpenKey?.let { regionElement.setExtensionChildText("mapOpenKey", it) }
        metadata.bounds?.let { bounds ->
            val boundsElement = regionElement.directExtensionChild("bounds")
                ?: createElementNS(
                    RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
                    "mapapp:bounds",
                ).also(regionElement::appendChild)
            boundsElement.setExtensionChildText("north", bounds.north.toString())
            boundsElement.setExtensionChildText("east", bounds.east.toString())
            boundsElement.setExtensionChildText("south", bounds.south.toString())
            boundsElement.setExtensionChildText("west", bounds.west.toString())
        }
    }

    val trackNodes = getElementsByTagName("trk")
    for (index in 0 until trackNodes.length) {
        val trackElement = trackNodes.item(index) as? Element ?: continue
        trackElement.setDirectChildText("name", route.name)
    }
}

private fun Element.setDirectChildText(
    localName: String,
    value: String,
) {
    val child = directChildElement(localName)
        ?: ownerDocument.createElement(localName).also(::appendChild)
    child.textContent = value
}

private fun Element.setExtensionChildText(
    localName: String,
    value: String,
) {
    val child = directExtensionChild(localName)
        ?: ownerDocument.createElementNS(
            RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
            "mapapp:$localName",
        ).also(::appendChild)
    child.textContent = value
}

private fun Element.removeExtensionChild(localName: String) {
    directExtensionChild(localName)?.let(::removeChild)
}
