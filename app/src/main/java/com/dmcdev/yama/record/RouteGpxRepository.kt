package com.dmcdev.yama.record

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.dmcdev.yama.draw.DocumentUriIo
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.NavRegionContentResolver
import com.dmcdev.yama.offline.NavRegionCoordinate
import com.dmcdev.yama.utils.normalizeFileNameWithExtension
import com.dmcdev.yama.utils.stripOptionalFileExtension
import io.jenetics.jpx.GPX
import io.jenetics.jpx.Metadata
import io.jenetics.jpx.Track
import io.jenetics.jpx.TrackSegment
import io.jenetics.jpx.WayPoint
import io.jenetics.jpx.XMLProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.StringWriter
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

class RouteGpxRepository(private val filesDir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val _changeToken = MutableStateFlow(0L)
    val changeToken: StateFlow<Long> = _changeToken.asStateFlow()
    private val recordingMetadataStore = RecordingMetadataStore(filesDir)

    fun routesDirectory(): File = File(filesDir, ROUTES_DIRECTORY_NAME).also(File::mkdirs)

    fun listSavedRecordings(
        userId: String?,
        regionId: String,
    ): List<SavedRouteRecording> {
        if (regionId.isBlank()) {
            return emptyList()
        }
        val recordings = listRouteFiles(
            directories = sequenceOf(routesDirectory())
                .plus(
                    userId
                        ?.takeIf(String::isNotBlank)
                        ?.let(::userRoutesDirectory)
                        ?.let(::sequenceOf)
                        ?: emptySequence()
                )
        )
            .asSequence()
            .mapNotNull(::parseSavedRecording)
            .filter { recording -> recording.regionMetadata.regionId == regionId }
            .distinctBy(SavedRouteRecording::id)
            .sortedByDescending(SavedRouteRecording::updatedAtEpochMs)
            .toList()
        return recordings
    }

    fun listAllSavedRecordingsForUser(userId: String): List<SavedRouteRecording> {
        if (userId.isBlank()) return emptyList()
        return listRouteFiles(sequenceOf(userRoutesDirectory(userId)))
            .asSequence()
            .mapNotNull(::parseSavedRecording)
            .distinctBy(SavedRouteRecording::id)
            .sortedByDescending(SavedRouteRecording::updatedAtEpochMs)
            .toList()
    }

    fun deleteSavedRecording(
        userId: String,
        recording: SavedRouteRecording,
    ): Boolean {
        requireRecordingWritableByUser(userId, recording)
        return recording.backingFile.delete().also { deleted ->
            if (deleted) {
                recordingMetadataStore.remove(recording.backingFile)
                bumpChangeToken()
            }
        }
    }

    fun updateSavedRecordingInfo(
        userId: String,
        recording: SavedRouteRecording,
        requestedName: String,
        requestedNotes: String,
    ): SavedRouteRecording {
        requireRecordingWritableByUser(userId, recording)
        val renamedRouteName = requestedName.trim()
        require(renamedRouteName.isNotEmpty()) { "Activity title must not be blank." }
        val sanitizedFileName = sanitizeRouteFileName(
            buildFileName(renamedRouteName)
        )
        val normalizedNotes = requestedNotes.takeUnless(String::isBlank).orEmpty()
        val targetFile =
            File(recording.backingFile.parentFile ?: routesDirectory(), sanitizedFileName)
        val document = readRouteDocument(recording.backingFile.toPath()).document
        document.updateRouteInfo(
            routeName = renamedRouteName,
            routeNotes = normalizedNotes,
        )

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
        if (recording.backingFile.absolutePath != targetFile.absolutePath) {
            recordingMetadataStore.move(recording.backingFile, targetFile)
        }

        val updatedRecording = SavedRouteRecording(
            id = targetFile.absolutePath,
            name = renamedRouteName,
            savedAtEpochMs = recording.savedAtEpochMs,
            updatedAtEpochMs = targetFile.lastModified().takeIf { it > 0L }
                ?: System.currentTimeMillis(),
            backingFile = targetFile,
            regionMetadata = recording.regionMetadata,
            notes = normalizedNotes,
        )
        recordingMetadataStore.save(updatedRecording)
        bumpChangeToken()
        return updatedRecording
    }

    fun buildDefaultRouteTitle(
        exportedAtEpochMillis: Long,
        regionName: String?,
    ): String {
        val timestamp = ROUTE_TITLE_TIME_FORMATTER.format(
            Instant.ofEpochMilli(exportedAtEpochMillis).atZone(ZoneId.systemDefault())
        )
        val region = regionName?.trim().takeUnless { it.isNullOrEmpty() } ?: "Region"
        return "$timestamp $region"
    }

    fun resolveRouteTitle(
        requestedTitle: String,
        exportedAtEpochMillis: Long,
        regionName: String?,
    ): String = requestedTitle.trim().ifEmpty {
        buildDefaultRouteTitle(exportedAtEpochMillis, regionName)
    }

    fun buildFileName(title: String): String =
        sanitizeRouteFileStem(title).ifBlank { "recording" }

    fun sanitizeRouteFileName(input: String): String {
        val stem = sanitizeRouteFileStem(
            stripOptionalFileExtension(input, ".gpx")
        )
        return normalizeFileNameWithExtension(stem.ifBlank { "route" }, ".gpx")
    }

    fun saveRoute(
        userId: String,
        route: RecordedRoute,
        requestedFileName: String,
    ): File {
        val outputFile = writeRoute(
            userId = userId,
            route = route,
            fileName = sanitizeRouteFileName(requestedFileName),
        )
        route.regionMetadata?.let { metadata ->
            recordingMetadataStore.save(savedRouteRecording(outputFile, route, metadata))
        }
        bumpChangeToken()
        return outputFile
    }

    fun saveRouteAsNewRecording(
        userId: String,
        route: RecordedRoute,
        requestedFileName: String,
    ): SavedRouteRecording {
        val directory = userRoutesDirectory(userId)
        val outputFile = writeRoute(
            userId = userId,
            route = route,
            fileName = collisionSafeRouteFileName(directory, requestedFileName),
        )
        val recording = savedRouteRecording(
            outputFile = outputFile,
            route = route,
            metadata = requireNotNull(route.regionMetadata) {
                "Route is missing region metadata."
            },
        )
        recordingMetadataStore.save(recording)
        bumpChangeToken()
        return recording
    }

    fun importRouteFromUri(
        userId: String,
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
            File(
                userRoutesDirectory(userId),
                sanitizeRouteFileName(importedPayload.requestedFileName)
            )
        writeDocument(
            document = importedPayload.document,
            outputFile = savedFile,
        )
        bumpChangeToken()
        val savedAtEpochMs = importedPayload.route.exportedAtEpochMillis
        val updatedAtEpochMs = savedFile.lastModified()
            .takeIf { it > 0L }
            ?.coerceAtLeast(savedAtEpochMs)
            ?: savedAtEpochMs
        val recording = SavedRouteRecording(
            id = savedFile.absolutePath,
            name = importedPayload.route.name,
            savedAtEpochMs = savedAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
            backingFile = savedFile,
            regionMetadata = importedPayload.route.regionMetadata
                ?: error("Imported GPX route is missing region metadata."),
            notes = importedPayload.route.notes,
        )
        recordingMetadataStore.save(recording)
        return ImportedRouteSaveResult(
            recording = recording,
            usedFallbackRegionMetadata = importedPayload.usedFallbackRegionMetadata,
        )
    }

    fun restoreRouteFromCloudBytes(
        userId: String,
        sourceBytes: ByteArray,
        fileDisplayName: String?,
        availableRegionsRoot: NavRegion?,
        fallbackRegionMetadata: RecordingRegionMetadata?,
    ): ImportedRouteSaveResult {
        val importedPayload = importRouteBytes(
            sourceBytes = sourceBytes,
            fileDisplayName = fileDisplayName,
            availableRegionsRoot = availableRegionsRoot,
            fallbackRegionMetadata = fallbackRegionMetadata,
        )
        val savedFile = File(
            userRoutesDirectory(userId),
            collisionSafeRouteFileName(
                userRoutesDirectory(userId),
                importedPayload.requestedFileName
            ),
        )
        savedFile.writeBytes(sourceBytes)
        val metadata = requireNotNull(importedPayload.route.regionMetadata)
        val savedAt = importedPayload.route.exportedAtEpochMillis
        val recording = SavedRouteRecording(
            id = savedFile.absolutePath,
            name = importedPayload.route.name,
            savedAtEpochMs = savedAt,
            updatedAtEpochMs = savedFile.lastModified().takeIf { it > 0L } ?: savedAt,
            backingFile = savedFile,
            regionMetadata = metadata,
            notes = importedPayload.route.notes,
        )
        recordingMetadataStore.save(recording)
        bumpChangeToken()
        return ImportedRouteSaveResult(
            recording = recording,
            usedFallbackRegionMetadata = importedPayload.usedFallbackRegionMetadata,
        )
    }

    fun readRouteDocument(path: Path): ParsedRouteDocument =
        ParsedRouteDocument(document = readRouteXmlDocument(path))

    internal fun importRouteBytes(
        sourceBytes: ByteArray,
        fileDisplayName: String?,
        availableRegionsRoot: NavRegion?,
        fallbackRegionMetadata: RecordingRegionMetadata? = null,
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
            ?: fallbackRegionMetadata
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
                exportedAtEpochMillis = parsed.importedRouteExportedAtEpochMillis(points),
                recordedDurationMillis = deriveRecordedRouteDurationMillis(points),
                points = points,
                regionMetadata = resolvedRegionMetadata,
                barometricCalibration = parsed.recordingBarometricCalibration(),
                notes = parsed.preferredRouteNotes().orEmpty(),
            ),
            requestedFileName = requestedFileName,
            usedFallbackRegionMetadata = resolvedRegionMetadata.source == IMPORT_INFERRED_REGION_SOURCE,
        )
    }

    fun loadSavedRoute(recording: SavedRouteRecording): RecordedRoute? = runCatching {
        val parsed = readRouteDocument(recording.backingFile.toPath())
        val points = parsed.trackPoints()
        RecordedRoute(
            name = parsed.preferredRouteName()?.takeUnless { it.isBlank() } ?: recording.name,
            exportedAtEpochMillis = parsed.preferredRouteTimeEpochMillis(points)
                ?: recording.savedAtEpochMs,
            recordedDurationMillis = deriveRecordedRouteDurationMillis(points),
            points = points,
            regionMetadata = parsed.recordingRegionMetadata() ?: recording.regionMetadata,
            barometricCalibration = parsed.recordingBarometricCalibration(),
            notes = parsed.preferredRouteNotes() ?: recording.notes,
        )
    }.getOrNull()

    private fun bumpChangeToken() {
        _changeToken.value += 1L
    }

    private fun readRouteXmlDocument(path: Path): Document {
        path.toFile().inputStream().use(::rejectGpxDoctype)
        return XMLProvider.provider().documentBuilderFactory().newDocumentBuilder().parse(path.toFile())
    }

    private fun readRouteXmlDocument(sourceBytes: ByteArray): Document {
        ByteArrayInputStream(sourceBytes).use(::rejectGpxDoctype)
        return XMLProvider.provider().documentBuilderFactory().newDocumentBuilder()
            .parse(ByteArrayInputStream(sourceBytes))
    }

    private fun userRoutesDirectory(userId: String): File =
        File(routesDirectory(), stableKeyPart(userId)).also(File::mkdirs)

    private fun requireRecordingWritableByUser(
        userId: String,
        recording: SavedRouteRecording,
    ) {
        val parentDirectory = recording.backingFile.parentFile ?: return
        val routesRoot = routesDirectory()
        val userDirectory = userRoutesDirectory(userId)
        check(parentDirectory == routesRoot || parentDirectory == userDirectory) {
            "Saved route is not writable for current user."
        }
    }

    private fun stableKeyPart(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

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
            .time(
                Instant.ofEpochMilli(
                    route.derivedStartTimeEpochMillis() ?: route.exportedAtEpochMillis
                )
            )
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
            .apply {
                route.notes.takeUnless(String::isBlank)?.let(::desc)
            }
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
        document.ensureYamaNamespaceDeclaration()
        val metadataElement = document.getElementsByTagName("metadata")
            .item(0) as? Element ?: return
        metadataElement.setDirectChildText(
            "time",
            Instant.ofEpochMilli(route.derivedStartTimeEpochMillis() ?: route.exportedAtEpochMillis)
                .toString(),
        )
        metadataElement.setMetadataBounds(route.derivedBounds())

        val routeElement = document.createMapAppElement("route")
        route.regionMetadata?.let { metadata ->
            val regionElement = document.createMapAppElement("region")
            metadata.regionId?.let { regionElement.appendTextChild("id", it) }
            metadata.regionName?.let { regionElement.appendTextChild("name", it) }
            metadata.regionSlug?.let { regionElement.appendTextChild("slug", it) }
            regionElement.appendTextChild("source", metadata.source)
            metadata.mapOpenKey?.let { regionElement.appendTextChild("mapOpenKey", it) }
            routeElement.appendChild(regionElement)
        }
        route.barometricCalibration?.let { calibration ->
            val element = document.createMapAppElement("barometricCalibration")
            element.appendTextChild("source", calibration.source.gpxValue)
            element.appendTextChild(
                "absoluteBaselineMeters",
                calibration.absoluteBaselineMeters.toString()
            )
            element.appendTextChild(
                "firstBarometerRelativeMeters",
                calibration.firstBarometerRelativeMeters.toString(),
            )
            routeElement.appendChild(element)
        }
        val extensionsElement = metadataElement.directChildElement("extensions")
            ?: document.createExtensionsElement().also(metadataElement::appendChild)
        if (routeElement.childNodes.length > 0) {
            extensionsElement.appendChild(routeElement)
        }
    }

    private fun appendTrackPointExtensions(
        document: Document,
        points: List<RecordedTrackPoint>,
    ) {
        document.ensureYamaNamespaceDeclaration()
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
            point.rawGpsElevationMeters?.let {
                pointExtensions.appendChild(
                    document.createMapAppElement("rawGpsElevationMeters").also { element ->
                        element.textContent = it.toString()
                    })
                hasExtensions = true
            }
            point.barometerRelativeAltitudeMeters?.let {
                pointExtensions.appendChild(
                    document.createMapAppElement("barometerRelativeAltitudeMeters")
                        .also { element ->
                            element.textContent = it.toString()
                        })
                hasExtensions = true
            }
            point.barometerFilteredRelativeAltitudeMeters?.let {
                pointExtensions.appendChild(
                    document.createMapAppElement("barometerFilteredRelativeAltitudeMeters")
                        .also { element ->
                            element.textContent = it.toString()
                        })
                hasExtensions = true
            }
            point.elevationSource?.let {
                pointExtensions.appendChild(
                    document.createMapAppElement("elevationSource").also { element ->
                        element.textContent = it.gpxValue
                    })
                hasExtensions = true
            }

            if (hasExtensions) {
                trackPointElement.appendChild(pointExtensions)
            }
        }
    }

    private fun writeRoute(
        userId: String,
        route: RecordedRoute,
        fileName: String,
    ): File {
        val outputFile = File(userRoutesDirectory(userId), fileName)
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

    private fun savedRouteRecording(
        outputFile: File,
        route: RecordedRoute,
        metadata: RecordingRegionMetadata,
    ): SavedRouteRecording = SavedRouteRecording(
        id = outputFile.absolutePath,
        name = route.name,
        savedAtEpochMs = route.exportedAtEpochMillis,
        updatedAtEpochMs = outputFile.lastModified().takeIf { it > 0L }
            ?.coerceAtLeast(route.exportedAtEpochMillis)
            ?: route.exportedAtEpochMillis,
        backingFile = outputFile,
        regionMetadata = metadata,
        notes = route.notes,
    )

    private fun sanitizeRouteFileStem(input: String?): String = input
        ?.trim()
        ?.lowercase()
        ?.replace(INVALID_ROUTE_FILE_NAME_CHARS, "_")
        ?.replace(DUPLICATE_UNDERSCORES, "_")
        ?.trim('_')
        .orEmpty()

    private fun collisionSafeRouteFileName(
        directory: File,
        requestedFileName: String,
    ): String {
        val normalized = sanitizeRouteFileName(requestedFileName)
        val existingNames = directory.listFiles().orEmpty().map(File::getName).toSet()
        return generateSequence(0) { it + 1 }
            .map { suffix ->
                if (suffix == 0) normalized else "${normalized.substringBeforeLast('.')}_$suffix.gpx"
            }
            .first { candidate -> candidate !in existingNames }
    }

    private fun listRouteFiles(directories: Sequence<File>): List<File> = directories
        .flatMap { directory -> directory.listFiles().orEmpty().asSequence() }
        .filter { file -> file.isFile && file.extension.equals("gpx", ignoreCase = true) }
        .toList()

    private fun parseSavedRecording(file: File): SavedRouteRecording? {
        recordingMetadataStore.loadSummary(file)?.let { return it }

        val parsed = runCatching { readRouteDocument(file.toPath()) }
            .getOrNull()
            ?: return null
        val regionMetadata = parsed.recordingRegionMetadata()
            ?: recordingMetadataStore.load(file)
            ?: return null
        val points = parsed.trackPoints()

        val savedAtEpochMs = parsed.preferredRouteTimeEpochMillis(points)
            ?: file.lastModified().takeIf { it > 0L }
            ?: 0L
        val updatedAtEpochMs = file.lastModified()
            .takeIf { it > 0L }
            ?.coerceAtLeast(savedAtEpochMs)
            ?: savedAtEpochMs
        val recording = SavedRouteRecording(
            id = file.absolutePath,
            name = parsed.preferredRouteName()?.takeUnless { it.isBlank() }
                ?: file.nameWithoutExtension,
            savedAtEpochMs = savedAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
            backingFile = file,
            regionMetadata = regionMetadata,
            notes = parsed.preferredRouteNotes().orEmpty(),
        )
        recordingMetadataStore.save(recording)
        return recording
    }

    private fun inferRouteRegionMetadata(
        points: List<RecordedTrackPoint>,
        availableRegionsRoot: NavRegion?,
    ): RecordingRegionMetadata {
        val matchedRegion = NavRegionContentResolver(availableRegionsRoot).resolve(
            points.map { point ->
                NavRegionCoordinate(latitude = point.latitude, longitude = point.longitude)
            },
        ) ?: throw GpxImportException("No available region contains this route.")
        val matchedBounds = matchedRegion.bounds
        return RecordingRegionMetadata(
            regionId = matchedRegion.regionId,
            regionName = matchedRegion.regionName,
            regionSlug = slugifyRegionValue(matchedRegion.regionName.ifBlank { matchedRegion.regionId }),
            source = IMPORT_INFERRED_REGION_SOURCE,
            bounds = RegionBoundsSnapshot(
                north = matchedBounds.latitudeNorth,
                east = matchedBounds.longitudeEast,
                south = matchedBounds.latitudeSouth,
                west = matchedBounds.longitudeWest,
            ),
        )
    }

    private fun slugifyRegionValue(value: String?): String? = value
        ?.trim()
        ?.lowercase()
        ?.replace(Regex("[^a-z0-9_-]+"), "_")
        ?.replace(Regex("_+"), "_")
        ?.trim('_')
        ?.takeIf { it.isNotBlank() }

    private fun Document.createExtensionsElement(): Element = createElement("extensions")

    private fun Document.createMapAppElement(localName: String): Element =
        createElementNS(GPX_EXTENSIONS_NAMESPACE, "yama:$localName")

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
        private const val GPX_CREATOR = "Yama"
        private const val ROUTES_DIRECTORY_NAME = "routes"

        // Keep app-private GPX extensions only for region metadata and per-point telemetry.
        // Route name, track start time, and bounds stay in standard GPX fields.
        private const val GPX_EXTENSIONS_NAMESPACE = "https://yama.example/gpx/extensions/v1"
        internal const val IMPORT_INFERRED_REGION_SOURCE = "import_inferred_online_region"
        internal const val GPX_EXTENSIONS_NAMESPACE_VALUE = GPX_EXTENSIONS_NAMESPACE
        private val INVALID_ROUTE_FILE_NAME_CHARS = Regex("[^a-z0-9_-]+")
        private val DUPLICATE_UNDERSCORES = Regex("_+")
        private val ROUTE_TITLE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm")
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

    fun metadataExtension(localName: String): String? = findMetadataExtensionText(localName)

    fun pointExtension(pointIndex: Int, localName: String): String? {
        val pointElement =
            document.getElementsByTagName("trkpt").item(pointIndex) as? Element ?: return null
        val extensionElements = pointElement.getElementsByTagNameNS(
            RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
            localName,
        )
        return extensionElements.item(0)?.textContent
    }

    fun preferredRouteName(): String? =
        firstTrackName()
            ?: metadataName()

    fun preferredRouteTimeEpochMillis(points: List<RecordedTrackPoint>): Long? =
        metadataTimeEpochMillis()
            ?: deriveRecordedRouteStartTimeEpochMillis(points)

    fun preferredRouteNotes(): String? = firstTrackDescription()

    fun importedRouteName(fileDisplayName: String?): String = firstTrackName()
        ?: metadataName()
        ?: fileDisplayName
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf(String::isNotEmpty)
        ?: "Imported route"

    fun importedRouteExportedAtEpochMillis(points: List<RecordedTrackPoint>): Long =
        metadataTimeEpochMillis()
            ?: deriveRecordedRouteStartTimeEpochMillis(points)
            ?: System.currentTimeMillis()

    fun metadataBounds(): org.maplibre.android.geometry.LatLngBounds? =
        (document.getElementsByTagName("metadata").item(0) as? Element)
            ?.directChildElement("bounds")
            ?.toLatLngBounds()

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
                val rawGpsElevation = extensionsElement.extensionChildText("rawGpsElevationMeters")
                val rawBarometerRelativeAltitude = extensionsElement.extensionChildText(
                    "barometerRelativeAltitudeMeters"
                )
                val rawBarometerFilteredRelativeAltitude = extensionsElement.extensionChildText(
                    "barometerFilteredRelativeAltitudeMeters"
                )
                val rawElevationSource = extensionsElement.extensionChildText("elevationSource")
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
                val parsedRawGpsElevation = rawGpsElevation?.toDoubleOrNull()
                val parsedBarometerRelativeAltitude = rawBarometerRelativeAltitude?.toDoubleOrNull()
                val parsedBarometerFilteredRelativeAltitude =
                    rawBarometerFilteredRelativeAltitude?.toDoubleOrNull()
                val parsedElevationSource = RecordedElevationSource.fromGpxValue(rawElevationSource)
                add(
                    RecordedTrackPoint(
                        latitude = latitude,
                        longitude = longitude,
                        timeEpochMillis = parsedTime,
                        elevationMeters = parsedElevation,
                        rawGpsElevationMeters = parsedRawGpsElevation,
                        barometerRelativeAltitudeMeters = parsedBarometerRelativeAltitude,
                        barometerFilteredRelativeAltitudeMeters = parsedBarometerFilteredRelativeAltitude,
                        elevationSource = parsedElevationSource,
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
        )
    }

    fun recordingBarometricCalibration(): BarometricCalibration? {
        val element = routeExtensionElement()
            ?.directExtensionChild("barometricCalibration")
            ?: return null
        val source = BarometricCalibrationSource.fromGpxValue(
            element.extensionChildText("source")
        ) ?: return null
        val absoluteBaseline = element.extensionChildText("absoluteBaselineMeters")
            ?.toDoubleOrNull()
            ?.takeIf(Double::isFinite)
            ?: return null
        val firstRelative = element.extensionChildText("firstBarometerRelativeMeters")
            ?.toDoubleOrNull()
            ?.takeIf(Double::isFinite)
            ?: return null
        return BarometricCalibration(source, absoluteBaseline, firstRelative)
    }

    private fun findMetadataExtensionText(localName: String): String? {
        val parent = document.getElementsByTagName("metadata").item(0) as? Element ?: return null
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

    private fun firstTrackDescription(): String? =
        (document.getElementsByTagName("trk").item(0) as? Element)
            ?.directChildText("desc")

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

private fun Element.toLatLngBounds(): org.maplibre.android.geometry.LatLngBounds? {
    val minLat = getAttribute("minlat").toDoubleOrNull() ?: return null
    val minLon = getAttribute("minlon").toDoubleOrNull() ?: return null
    val maxLat = getAttribute("maxlat").toDoubleOrNull() ?: return null
    val maxLon = getAttribute("maxlon").toDoubleOrNull() ?: return null
    return org.maplibre.android.geometry.LatLngBounds.from(
        maxLat,
        maxLon,
        minLat,
        minLon,
    )
}

private fun Document.updateRouteInfo(
    routeName: String,
    routeNotes: String,
) {
    getElementsByTagName("metadata")
        .item(0)
        ?.let { it as? Element }
        ?.setDirectChildText("name", routeName)

    val trackNodes = getElementsByTagName("trk")
    for (index in 0 until trackNodes.length) {
        val trackElement = trackNodes.item(index) as? Element ?: continue
        trackElement.setDirectChildText("name", routeName)
        trackElement.setOptionalDirectChildText("desc", routeNotes.takeUnless(String::isBlank))
    }
}

private fun Document.prepareImportedRouteDocument(route: RecordedRoute) {
    ensureYamaNamespaceDeclaration()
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
        Instant.ofEpochMilli(route.derivedStartTimeEpochMillis() ?: route.exportedAtEpochMillis)
            .toString(),
    )
    metadataElement.setMetadataBounds(route.derivedBounds())
    val extensionsElement = metadataElement.directChildElement("extensions")
        ?: createElement("extensions").also(metadataElement::appendChild)
    val routeElement = extensionsElement.directExtensionChild("route")
        ?: createElementNS(
            RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
            "yama:route",
        ).also(extensionsElement::appendChild)
    routeElement.removeExtensionChild("name")
    routeElement.removeExtensionChild("exportedAt")
    routeElement.removeExtensionChild("recordedDurationMillis")
    route.regionMetadata?.let { metadata ->
        val regionElement = routeElement.directExtensionChild("region")
            ?: createElementNS(
                RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
                "yama:region",
            ).also(routeElement::appendChild)
        metadata.regionId?.let { regionElement.setExtensionChildText("id", it) }
        metadata.regionName?.let { regionElement.setExtensionChildText("name", it) }
        metadata.regionSlug?.let { regionElement.setExtensionChildText("slug", it) }
        regionElement.setExtensionChildText("source", metadata.source)
        metadata.mapOpenKey?.let { regionElement.setExtensionChildText("mapOpenKey", it) }
        regionElement.removeExtensionChild("bounds")
    }

    val trackNodes = getElementsByTagName("trk")
    for (index in 0 until trackNodes.length) {
        val trackElement = trackNodes.item(index) as? Element ?: continue
        trackElement.setDirectChildText("name", route.name)
        trackElement.setOptionalDirectChildText("desc", route.notes.takeUnless(String::isBlank))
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

private fun Element.setOptionalDirectChildText(
    localName: String,
    value: String?,
) {
    val existing = directChildElement(localName)
    if (value == null) {
        existing?.let(::removeChild)
        return
    }
    val child = existing ?: ownerDocument.createElement(localName).also(::appendChild)
    child.textContent = value
}

private fun Element.setMetadataBounds(bounds: org.maplibre.android.geometry.LatLngBounds?) {
    val existing = directChildElement("bounds")
    if (bounds == null) {
        existing?.let(::removeChild)
        return
    }
    val element = existing ?: ownerDocument.createElement("bounds").also(::appendChild)
    element.setAttribute("minlat", bounds.latitudeSouth.toString())
    element.setAttribute("minlon", bounds.longitudeWest.toString())
    element.setAttribute("maxlat", bounds.latitudeNorth.toString())
    element.setAttribute("maxlon", bounds.longitudeEast.toString())
}

private fun Element.setExtensionChildText(
    localName: String,
    value: String,
) {
    val child = directExtensionChild(localName)
        ?: ownerDocument.createElementNS(
            RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
            "yama:$localName",
        ).also(::appendChild)
    child.textContent = value
}

private fun Element.removeExtensionChild(localName: String) {
    directExtensionChild(localName)?.let(::removeChild)
}

private fun Document.ensureYamaNamespaceDeclaration() {
    val root = documentElement ?: return
    if (!root.hasAttribute("xmlns:yama")) {
        root.setAttribute("xmlns:yama", RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE)
    }
}
