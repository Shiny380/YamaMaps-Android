package com.dmcdev.yama.map.snap

import com.dmcdev.yama.draw.ScreenPoint
import com.dmcdev.yama.draw.snap.PathSnapConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point

class RenderedPathSnapProviderTest {
    @Test
    fun allowlistFiltersAndQueryBoxPassedCorrectly() {
        val queries = mutableListOf<Pair<RenderedQueryBox, String>>()
        val provider = provider(
            queryClient = RenderedFeatureQueryClient { box, layerId ->
                queries += box to layerId
                if (layerId == "roads") {
                    listOf(lineFeature(id = "road-1"))
                } else {
                    emptyList()
                }
            },
        )

        val candidates = provider.findCandidates(
            screenPoint = ScreenPoint(x = 50f, y = 80f),
            config = PathSnapConfig(queryRadiusPx = 12f),
            snapLayerIds = linkedSetOf("roads", "ignored"),
        )

        assertEquals(2, queries.size)
        assertEquals(RenderedQueryBox(38f, 68f, 62f, 92f), queries[0].first)
        assertEquals("roads", queries[0].second)
        assertEquals("ignored", queries[1].second)
        assertEquals(1, candidates.size)
    }

    @Test
    fun missingFeatureId_usesCoordinateHashFallback() {
        val provider = provider(
            queryClient = RenderedFeatureQueryClient { _, _ ->
                listOf(
                    Feature.fromGeometry(
                        LineString.fromLngLats(
                            listOf(
                                Point.fromLngLat(0.0, 0.0),
                                Point.fromLngLat(1.0, 0.0),
                            ),
                        ),
                    ),
                )
            },
        )

        val candidate = provider.findCandidates(
            screenPoint = ScreenPoint(x = 0f, y = 0f),
            config = PathSnapConfig(),
            snapLayerIds = setOf("roads"),
        ).single()

        assertNull(candidate.featureRef.featureId)
        assertNotNull(candidate.featureRef.coordinateHash)
        assertTrue(candidate.featureRef.stableId.startsWith("source|source-layer|"))
    }

    @Test
    fun unidentifiableFeatureDroppedWhenSourceMissing() {
        val provider = RenderedPathSnapProvider(
            queryClient = RenderedFeatureQueryClient { _, _ -> listOf(lineFeature(id = "road-1")) },
            layerMetadataResolver = SnapLayerMetadataResolver { null },
            screenProjector = testProjector(),
        )

        val candidates = provider.findCandidates(
            screenPoint = ScreenPoint(x = 0f, y = 0f),
            config = PathSnapConfig(),
            snapLayerIds = setOf("roads"),
        )

        assertTrue(candidates.isEmpty())
    }

    @Test
    fun nonLineStringGeometriesIgnored() {
        val provider = provider(
            queryClient = RenderedFeatureQueryClient { _, _ ->
                listOf(
                    Feature.fromGeometry(
                        MultiLineString.fromLngLats(
                            listOf(
                                listOf(
                                    Point.fromLngLat(0.0, 0.0),
                                    Point.fromLngLat(1.0, 0.0),
                                ),
                            ),
                        ),
                    ),
                )
            },
        )

        val candidates = provider.findCandidates(
            screenPoint = ScreenPoint(x = 0f, y = 0f),
            config = PathSnapConfig(),
            snapLayerIds = setOf("roads"),
        )

        assertTrue(candidates.isEmpty())
    }

    @Test
    fun nearestProjectionCapturesSegmentAndDistance() {
        val provider = provider(
            queryClient = RenderedFeatureQueryClient { _, _ -> listOf(lineFeature(id = "road-1")) },
        )

        val candidate = provider.findCandidates(
            screenPoint = ScreenPoint(x = 50f, y = 10f),
            config = PathSnapConfig(),
            snapLayerIds = setOf("roads"),
        ).single()

        assertEquals(0, candidate.segmentIndex)
        assertEquals(0.5, candidate.segmentT, 1e-9)
        assertEquals(10f, candidate.tapDistancePx, 1e-6f)
        assertEquals(0.0, candidate.snappedPoint.latitude, 1e-9)
        assertEquals(0.5, candidate.snappedPoint.longitude, 1e-9)
    }

    private fun provider(
        queryClient: RenderedFeatureQueryClient,
    ): RenderedPathSnapProvider = RenderedPathSnapProvider(
        queryClient = queryClient,
        layerMetadataResolver = SnapLayerMetadataResolver {
            SnapLayerMetadata(sourceId = "source", sourceLayerId = "source-layer")
        },
        screenProjector = testProjector(),
    )

    private fun testProjector(): ScreenProjector = ScreenProjector { point ->
        ScreenPoint(
            x = (point.longitude * 100.0).toFloat(),
            y = (point.latitude * 100.0).toFloat(),
        )
    }

    private fun lineFeature(id: String): Feature = Feature.fromGeometry(
        LineString.fromLngLats(
            listOf(
                Point.fromLngLat(0.0, 0.0),
                Point.fromLngLat(1.0, 0.0),
            ),
        ),
        null,
        id,
    )
}
