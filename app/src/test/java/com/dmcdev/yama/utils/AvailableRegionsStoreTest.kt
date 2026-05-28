package com.dmcdev.yama.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailableRegionsStoreTest {

    @Test
    fun parseProviders_returnsProviders_whenJsonIsValid() {
        val providers = AvailableRegionsStore.parseProviders(validProvidersJson)
        val provider = providers?.singleOrNull { it.id == "yama_maps" }
        val childRegion = provider?.navRegions?.singleOrNull()?.subRegions?.singleOrNull()

        assertNotNull(providers)
        assertEquals(2, providers?.size)
        assertEquals("Yama Maps", provider?.name)
        assertEquals("Countries", provider?.navRegions?.singleOrNull()?.name)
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
    fun parseProviders_returnsNull_whenJsonIsInvalid() {
        val providers = AvailableRegionsStore.parseProviders("""{"name":"missing wrapper"}""")

        assertNull(providers)
    }

    @Test
    fun hashPayload_isStableForIdenticalPayloads() {
        val first = AvailableRegionsStore.hashPayload(validProvidersJson)
        val second = AvailableRegionsStore.hashPayload(validProvidersJson)

        assertEquals(first, second)
    }

    @Test
    fun hashPayload_changesWhenPayloadChanges() {
        val first = AvailableRegionsStore.hashPayload(validProvidersJson)
        val second =
            AvailableRegionsStore.hashPayload(validProvidersJson.replace("Yama Maps", "Other"))

        assertNotEquals(first, second)
    }

    @Test
    fun parseProviders_normalizesEmptyInfoFieldsToNull() {
        val providers = AvailableRegionsStore.parseProviders(
            providersJsonWithLeafInfo(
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

        assertNull(
            providers
                ?.singleOrNull { it.id == "yama_maps" }
                ?.navRegions
                ?.singleOrNull()
                ?.subRegions
                ?.singleOrNull()
                ?.info
        )
    }

    @Test
    fun parseProviders_dropsConditionsReport_whenUrlInvalid() {
        val providers = AvailableRegionsStore.parseProviders(
            providersJsonWithLeafInfo(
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

        val info = providers
            ?.singleOrNull { it.id == "yama_maps" }
            ?.navRegions
            ?.singleOrNull()
            ?.subRegions
            ?.singleOrNull()
            ?.info
        assertEquals("Main range", info?.description)
        assertNull(info?.conditionsReport)
    }

    @Test
    fun parseProviders_ignoresMisspelledConditionsReportKey() {
        val providers = AvailableRegionsStore.parseProviders(
            providersJsonWithLeafInfo(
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

        val info = providers
            ?.singleOrNull { it.id == "yama_maps" }
            ?.navRegions
            ?.singleOrNull()
            ?.subRegions
            ?.singleOrNull()
            ?.info
        assertEquals("Main range", info?.description)
        assertNull(info?.conditionsReport)
        assertTrue(info != null)
    }

    companion object {
        private val validProvidersJson = """
            {
              "yama_maps": {
                "name": "Yama Maps",
                "nav_regions": [
                  {
                    "name": "Countries",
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
                ]
              },
              "mapbox": {
                "name": "MapBox",
                "nav_regions": []
              }
            }
        """.trimIndent()

        private fun providersJsonWithLeafInfo(infoJson: String): String = """
            {
              "yama_maps": {
                "name": "Yama Maps",
                "nav_regions": [
                  {
                    "name": "Countries",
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
                ]
              }
            }
        """.trimIndent()
    }
}
