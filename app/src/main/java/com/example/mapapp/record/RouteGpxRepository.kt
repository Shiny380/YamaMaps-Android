package com.example.mapapp.record

import android.content.Context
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

    fun buildDefaultFileName(
        exportedAtEpochMillis: Long,
        regionSlug: String?,
    ): String {
        val timestamp = FILE_NAME_TIME_FORMATTER.format(
            Instant.ofEpochMilli(exportedAtEpochMillis).atOffset(ZoneOffset.UTC)
        )
        val suffix = sanitizeRouteFileStem(regionSlug).ifBlank { "route" }
        return "${timestamp}_${suffix}.gpx"
    }

    fun sanitizeRouteFileName(input: String): String {
        val stem = sanitizeRouteFileStem(
            input.trim().replace(Regex("\\.gpx$", RegexOption.IGNORE_CASE), "")
        )
        return "${stem.ifBlank { "route" }}.gpx"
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
        val document = XMLProvider.provider()
            .documentBuilderFactory()
            .newDocumentBuilder()
            .parse(path.toFile())
        return ParsedRouteGpx(gpx = gpx, document = document)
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
        internal const val GPX_EXTENSIONS_NAMESPACE_VALUE = GPX_EXTENSIONS_NAMESPACE
        private val INVALID_ROUTE_FILE_NAME_CHARS = Regex("[^a-z0-9_-]+")
        private val DUPLICATE_UNDERSCORES = Regex("_+")
        private val FILE_NAME_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}

data class ParsedRouteGpx(
    val gpx: GPX,
    val document: Document,
) {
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

    private fun findExtensionText(parentTag: String, localName: String): String? {
        val parent = document.getElementsByTagName(parentTag).item(0) as? Element ?: return null
        val elements = parent.getElementsByTagNameNS(
            RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
            localName,
        )
        return elements.item(0)?.textContent
    }
}
