package com.dmcdev.yama.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailableRegionsStoreTest {

    @Test
    fun parseRegion_returnsRegion_whenJsonIsValid() {
        val region = AvailableRegionsStore.parseRegion(validRegionJson)
        val childRegion = region?.subRegions?.singleOrNull()

        assertNotNull(region)
        assertEquals("Root", region?.name)
        assertNull(region?.bounds)
        assertEquals("child-1", childRegion?.id)
        assertEquals(listOf("basic", "terrain"), childRegion?.availableStyleIds)
        assertEquals("terrain", childRegion?.defaultStyleId)
        assertEquals(
            "NSW Kosciusko National Park and Main Range",
            childRegion?.info?.description,
        )
        assertEquals("2m", childRegion?.info?.demPrecision)
        assertEquals("MSC", childRegion?.info?.conditionsReport?.name)
        assertEquals(
            "Mountain Safety Collective",
            childRegion?.info?.conditionsReport?.description,
        )
        assertEquals(
            "https://reports.mountainsafetycollective.org/main-range",
            childRegion?.info?.conditionsReport?.url,
        )
    }

    @Test
    fun parseRegion_returnsNull_whenJsonIsInvalid() {
        val region = AvailableRegionsStore.parseRegion("""{"name":"missing bounds"}""")

        assertNull(region)
    }

    @Test
    fun hashPayload_isStableForIdenticalPayloads() {
        val first = AvailableRegionsStore.hashPayload(validRegionJson)
        val second = AvailableRegionsStore.hashPayload(validRegionJson)

        assertEquals(first, second)
    }

    @Test
    fun hashPayload_changesWhenPayloadChanges() {
        val first = AvailableRegionsStore.hashPayload(validRegionJson)
        val second = AvailableRegionsStore.hashPayload(validRegionJson.replace("Root", "Other"))

        assertNotEquals(first, second)
    }

    @Test
    fun parseRegion_normalizesEmptyInfoFieldsToNull() {
        val region = AvailableRegionsStore.parseRegion(
            regionJsonWithLeafInfo(
                infoJson = """
            "info": {
              "description": "   ",
              "dem_precision": "",
              "conditions_report": {
                "name": "  ",
                "description": "",
                "url": "   "
              }
            }
        """.trimIndent()
            )
        )

        assertNull(region?.subRegions?.singleOrNull()?.info)
    }

    @Test
    fun parseRegion_dropsConditionsReport_whenUrlInvalid() {
        val region = AvailableRegionsStore.parseRegion(
            regionJsonWithLeafInfo(
                infoJson = """
            "info": {
              "description": "Main range",
              "conditions_report": {
                "name": "MSC",
                "description": "Mountain Safety Collective",
                "url": "ftp://reports.mountainsafetycollective.org/main-range"
              }
            }
        """.trimIndent()
            )
        )

        val info = region?.subRegions?.singleOrNull()?.info
        assertEquals("Main range", info?.description)
        assertNull(info?.conditionsReport)
    }

    @Test
    fun parseRegion_ignoresMisspelledConditionsReportKey() {
        val region = AvailableRegionsStore.parseRegion(
            regionJsonWithLeafInfo(
                infoJson = """
            "info": {
              "description": "Main range",
              "conditionas_report": {
                "name": "MSC",
                "description": "Mountain Safety Collective",
                "url": "https://reports.mountainsafetycollective.org/main-range"
              }
            }
        """.trimIndent()
            )
        )

        val info = region?.subRegions?.singleOrNull()?.info
        assertEquals("Main range", info?.description)
        assertNull(info?.conditionsReport)
        assertTrue(info != null)
    }

    companion object {
        private val validRegionJson = """
            {
              "tile_id": "root-1",
              "name": "Root",
              "subRegions": [
                {
                  "tile_id": "child-1",
                  "name": "Child",
                  "bounds": {
                    "north": 9.0,
                    "east": 19.0,
                    "south": 1.0,
                    "west": -9.0
                  },
                  "available_styles": ["basic", "terrain"],
                  "default_style": "terrain",
                  "info": {
                    "description": "NSW Kosciusko National Park and Main Range",
                    "dem_precision": "2m",
                    "conditions_report": {
                      "name": "MSC",
                      "description": "Mountain Safety Collective",
                      "url": "https://reports.mountainsafetycollective.org/main-range"
                    }
                  },
                  "subRegions": []
                }
              ]
            }
        """.trimIndent()

        private fun regionJsonWithLeafInfo(infoJson: String): String = """
            {
              "tile_id": "root-1",
              "name": "Root",
              "subRegions": [
                {
                  "tile_id": "child-1",
                  "name": "Child",
                  "bounds": {
                    "north": 9.0,
                    "east": 19.0,
                    "south": 1.0,
                    "west": -9.0
                  },
                  $infoJson,
                  "subRegions": []
                }
              ]
            }
        """.trimIndent()
    }
}
