package com.example.mapapp.record

import android.content.Context
import android.os.SystemClock
import android.util.Log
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
            Log.d(TAG, "listSavedRecordings skipped because regionId is blank")
            return emptyList()
        }
        val routeFiles = routesDirectory()
            .listFiles()
            .orEmpty()
            .asSequence()
            .filter { file -> file.isFile && file.extension.equals("gpx", ignoreCase = true) }
            .toList()
        Log.d(
            TAG,
            "listSavedRecordings requestedRegionId=$regionId routesDir=${routesDirectory().absolutePath} candidateFiles=${routeFiles.map { it.name }}"
        )
        val recordings = routeFiles
            .asSequence()
            .mapNotNull { file -> parseSavedRecording(file, regionId) }
            .sortedByDescending(SavedRouteRecording::updatedAtEpochMs)
            .toList()
        Log.d(
            TAG,
            "listSavedRecordings resolved ${recordings.size} recordings for regionId=$regionId names=${
                recordings.map(
                    SavedRouteRecording::name
                )
            }"
        )
        return recordings
    }

    fun deleteSavedRecording(recording: SavedRouteRecording): Boolean =
        recording.backingFile.delete()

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

    fun readGpx(path: Path): GPX = GPX.read(path)

    fun readRouteFile(path: Path): ParsedRouteGpx {
        val gpx = readGpx(path)
        val document = readRouteXmlDocument(path)
        return ParsedRouteGpx(gpx = gpx, document = document)
    }

    fun readRouteDocument(path: Path): ParsedRouteDocument =
        ParsedRouteDocument(document = readRouteXmlDocument(path))

    fun loadSavedRoute(recording: SavedRouteRecording): RecordedRoute? = runCatching {
        Log.d(
            TAG,
            "loadSavedRoute reading file=${recording.backingFile.absolutePath} recordingId=${recording.id}"
        )
        val parsed = readRouteDocument(recording.backingFile.toPath())
        val trackCount = parsed.document.getElementsByTagName("trk").length
        val segmentCount = parsed.document.getElementsByTagName("trkseg").length
        val trackPointCount = parsed.document.getElementsByTagName("trkpt").length
        Log.d(
            TAG,
            "loadSavedRoute document stats file=${recording.backingFile.name} trk=$trackCount trkseg=$segmentCount trkpt=$trackPointCount"
        )
        val points = parsed.trackPoints()
        Log.d(
            TAG,
            "loadSavedRoute parsed file=${recording.backingFile.name} points=${points.size} routeName=${parsed.routeName()} exportedAt=${parsed.routeExportedAtEpochMillis()} duration=${parsed.routeRecordedDurationMillis()} regionId=${parsed.recordingRegionMetadata()?.regionId}"
        )
        if (points.isNotEmpty()) {
            val firstPoint = points.first()
            val lastPoint = points.last()
            Log.d(
                TAG,
                "loadSavedRoute point span file=${recording.backingFile.name} first=(${firstPoint.latitude},${firstPoint.longitude},${firstPoint.timeEpochMillis}) last=(${lastPoint.latitude},${lastPoint.longitude},${lastPoint.timeEpochMillis})"
            )
        }
        RecordedRoute(
            name = parsed.routeName()?.takeUnless { it.isBlank() } ?: recording.name,
            exportedAtEpochMillis = parsed.routeExportedAtEpochMillis()
                ?: recording.savedAtEpochMs,
            recordedDurationMillis = parsed.routeRecordedDurationMillis() ?: 0L,
            points = points,
            regionMetadata = parsed.recordingRegionMetadata() ?: recording.regionMetadata,
        )
    }.onFailure { error ->
        Log.e(
            TAG,
            "loadSavedRoute failed for file=${recording.backingFile.absolutePath}",
            error,
        )
    }.getOrNull()

    private fun readRouteXmlDocument(path: Path): Document = XMLProvider.provider()
        .documentBuilderFactory()
        .newDocumentBuilder()
        .parse(path.toFile())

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
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
            setOutputProperty(OutputKeys.INDENT, "yes")
        }
        transformer.transform(DOMSource(document), StreamResult(output))
        return output.toString()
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
        routeElement.appendTextChild(
            "recordedDurationMillis",
            route.recordedDurationMillis.toString()
        )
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
        Log.d(
            TAG,
            "parseSavedRecording reading file=${file.absolutePath} expectedRegionId=$expectedRegionId"
        )
        val parsed = runCatching { readRouteDocument(file.toPath()) }
            .onFailure { error ->
                Log.w(TAG, "parseSavedRecording failed to parse file=${file.name}", error)
            }
            .getOrNull()
            ?: return null
        val regionMetadata = parsed.recordingRegionMetadata()
        if (regionMetadata == null) {
            Log.d(
                TAG,
                "parseSavedRecording skipped file=${file.name} because region metadata was missing"
            )
            return null
        }
        Log.d(
            TAG,
            "parseSavedRecording parsed file=${file.name} regionId=${regionMetadata.regionId} regionName=${regionMetadata.regionName} source=${regionMetadata.source} mapOpenKey=${regionMetadata.mapOpenKey}"
        )
        if (regionMetadata.regionId != expectedRegionId) {
            Log.d(
                TAG,
                "parseSavedRecording skipped file=${file.name} because regionId=${regionMetadata.regionId} did not match expectedRegionId=$expectedRegionId"
            )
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
        ).also { recording ->
            Log.d(
                TAG,
                "parseSavedRecording accepted file=${file.name} recordingName=${recording.name} updatedAt=${recording.updatedAtEpochMs}"
            )
        }
    }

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
        private const val TAG = "RouteGpxRepository"
        private const val GPX_CREATOR = "MapApp"
        private const val ROUTES_DIRECTORY_NAME = "routes"
        private const val GPX_EXTENSIONS_NAMESPACE = "https://mapapp.example/gpx/extensions/v1"
        internal const val GPX_EXTENSIONS_NAMESPACE_VALUE = GPX_EXTENSIONS_NAMESPACE
        private val INVALID_ROUTE_FILE_NAME_CHARS = Regex("[^a-z0-9_-]+")
        private val DUPLICATE_UNDERSCORES = Regex("_+")
        private val FILE_NAME_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}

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

    fun trackPoints(): List<RecordedTrackPoint> {
        val trackPointNodes = document.getElementsByTagName("trkpt")
        val parseStartElapsed = SystemClock.elapsedRealtime()
        Log.d(
            "RouteGpxRepository",
            "trackPoints start trkptCount=${trackPointNodes.length}"
        )
        val points = buildList {
            for (index in 0 until trackPointNodes.length) {
                val pointElement = trackPointNodes.item(index) as? Element ?: continue
                val rawLatitude = pointElement.getAttribute("lat")
                val rawLongitude = pointElement.getAttribute("lon")
                val latitude = rawLatitude.toDoubleOrNull()
                val longitude = rawLongitude.toDoubleOrNull()
                if (latitude == null || longitude == null) {
                    Log.w(
                        "RouteGpxRepository",
                        "trackPoints skipped trkpt index=$index because lat/lon was invalid lat=$rawLatitude lon=$rawLongitude"
                    )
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
                            .onFailure { error ->
                                Log.w(
                                    "RouteGpxRepository",
                                    "trackPoints failed to parse time at index=$index value=$candidateTime",
                                    error,
                                )
                            }
                            .getOrDefault(0L)
                    } ?: 0L
                val parsedElevation = rawElevation?.toDoubleOrNull().also { parsedValue ->
                    if (rawElevation != null && parsedValue == null) {
                        Log.w(
                            "RouteGpxRepository",
                            "trackPoints failed to parse elevation at index=$index value=$rawElevation"
                        )
                    }
                }
                val parsedSpeed = rawSpeed?.toDoubleOrNull().also { parsedValue ->
                    if (rawSpeed != null && parsedValue == null) {
                        Log.w(
                            "RouteGpxRepository",
                            "trackPoints failed to parse speed at index=$index value=$rawSpeed"
                        )
                    }
                }
                val parsedBearing = rawBearing?.toDoubleOrNull().also { parsedValue ->
                    if (rawBearing != null && parsedValue == null) {
                        Log.w(
                            "RouteGpxRepository",
                            "trackPoints failed to parse bearing at index=$index value=$rawBearing"
                        )
                    }
                }
                val parsedHorizontalAccuracy =
                    rawHorizontalAccuracy?.toDoubleOrNull().also { parsedValue ->
                        if (rawHorizontalAccuracy != null && parsedValue == null) {
                            Log.w(
                                "RouteGpxRepository",
                                "trackPoints failed to parse horizontalAccuracy at index=$index value=$rawHorizontalAccuracy"
                            )
                        }
                    }
                val parsedVerticalAccuracy =
                    rawVerticalAccuracy?.toDoubleOrNull().also { parsedValue ->
                        if (rawVerticalAccuracy != null && parsedValue == null) {
                            Log.w(
                                "RouteGpxRepository",
                                "trackPoints failed to parse verticalAccuracy at index=$index value=$rawVerticalAccuracy"
                            )
                        }
                    }
                if (index < 3 || index == trackPointNodes.length - 1) {
                    Log.d(
                        "RouteGpxRepository",
                        "trackPoints accepted trkpt index=$index lat=$latitude lon=$longitude time=$parsedTime ele=$parsedElevation"
                    )
                } else if (index > 0 && index % 500 == 0) {
                    Log.d(
                        "RouteGpxRepository",
                        "trackPoints progress index=$index parsedSoFar=${this.size + 1} total=${trackPointNodes.length}"
                    )
                }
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
        if (points.isEmpty()) {
            Log.w("RouteGpxRepository", "trackPoints parsed 0 valid trkpt elements")
        } else {
            Log.d(
                "RouteGpxRepository",
                "trackPoints finished parsedCount=${points.size} elapsedMs=${SystemClock.elapsedRealtime() - parseStartElapsed}"
            )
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

data class ParsedRouteGpx(
    val gpx: GPX,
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
