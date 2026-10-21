package com.dmcdev.yama.offline

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapRegionProvidersTest {

    @Test
    fun buildAvailableRegionsRoot_wrapsProvidersAsSyntheticNodes() {
        val providers = listOf(
            MapRegionProvider(
                id = "yama_maps",
                name = "Yama Maps",
                navRegions = listOf(
                    NavRegion(
                        id = "kosciuszko",
                        name = "Kosciuszko",
                        bounds = null,
                    )
                ),
            )
        )

        val root = buildAvailableRegionsRoot(providers)

        assertEquals("Regions", root.name)
        assertEquals(1, root.subRegions.size)
        assertEquals("__provider__yama_maps", root.subRegions.single().id)
        assertEquals("Yama Maps", root.subRegions.single().name)
        assertEquals("Kosciuszko", root.subRegions.single().subRegions.single().name)
    }


    @Test
    fun parseMapRegionProviders_displaysOptionalNonLatinNamesRecursively() {
        val providers = parseMapRegionProviders(
            JSONObject(
                """
                {
                  "yama_maps": {
                    "name": "Yama Maps",
                    "nav_regions": [
                      {
                        "name": "Japan",
                        "name:nonlatin": " 日本 ",
                        "subRegions": [
                          {
                            "name": "Hakuba",
                            "name:nonlatin": "白馬",
                            "available": false
                          }
                        ]
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val japan = providers.single().navRegions.single()
        val hakuba = japan.subRegions.single()

        assertEquals("Japan", japan.name)
        assertEquals("日本", japan.nameNonLatin)
        assertEquals("日本  ·  Japan", japan.displayName)
        assertEquals("Hakuba", hakuba.name)
        assertEquals("白馬", hakuba.nameNonLatin)
        assertEquals("白馬  ·  Hakuba", hakuba.displayName)
    }

    @Test
    fun parseMapRegionProviders_usesOriginalNameWhenNonLatinNameMissingOrBlank() {
        val providers = parseMapRegionProviders(
            JSONObject(
                """
                {
                  "yama_maps": {
                    "nav_regions": [
                      { "name": "Australia", "available": false },
                      { "name": "Japan", "name:nonlatin": "  ", "available": false },
                      { "name": "Korea", "name:nonlatin": null, "available": false }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        assertEquals(listOf("Australia", "Japan", "Korea"), providers.single().navRegions.map { it.displayName })
        assertEquals(listOf(null, null, null), providers.single().navRegions.map { it.nameNonLatin })
    }


    @Test
    fun parseMapRegionProviders_displaysNativeCountryFlagWithExistingNames() {
        val providers = parseMapRegionProviders(
            JSONObject(
                """
                {
                  "yama_maps": {
                    "nav_regions": [
                      {
                        "name": "Japan",
                        "name:nonlatin": "日本",
                        "country_code": " jp ",
                        "subRegions": [
                          {
                            "name": "Hakuba",
                            "name:nonlatin": "白馬",
                            "available": false
                          }
                        ]
                      },
                      { "name": "Australia", "country_code": "AU", "available": false }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val japan = providers.single().navRegions[0]
        assertEquals("Japan", japan.name)
        assertEquals("JP", japan.countryCode)
        assertEquals("🇯🇵", japan.flagEmoji)
        assertEquals("日本  ·  Japan", japan.displayName)
        assertEquals("🇯🇵 日本  ·  Japan", japan.displayLabel)

        val hakuba = japan.subRegions.single()
        assertNull(hakuba.flagEmoji)
        assertEquals("白馬  ·  Hakuba", hakuba.displayLabel)

        val australia = providers.single().navRegions[1]
        assertEquals("🇦🇺 Australia", australia.displayLabel)
    }

    @Test
    fun parseMapRegionProviders_ignoresMissingAndInvalidCountryCodes() {
        val providers = parseMapRegionProviders(
            JSONObject(
                """
                {
                  "yama_maps": {
                    "nav_regions": [
                      { "name": "No code", "available": false },
                      { "name": "Blank", "country_code": "  ", "available": false },
                      { "name": "Unknown", "country_code": "ZZ", "available": false },
                      { "name": "Malformed", "country_code": "JPN", "available": false },
                      { "name": "Null", "country_code": null, "available": false }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val regions = providers.single().navRegions
        assertEquals(listOf("No code", "Blank", "Unknown", "Malformed", "Null"), regions.map { it.displayLabel })
        assertEquals(listOf(null, null, null, null, null), regions.map { it.flagEmoji })
    }


    @Test
    fun displayLabelSupportsAllNameModesAndFlagVisibility() {
        val region = NavRegion(id = "japan", name = "Japan", nameNonLatin = "日本", countryCode = "JP", bounds = null)
        val labels = RegionNameDisplayMode.entries.map { mode ->
            region.formattedDisplayLabel(RegionDisplayPreferences(mode, showFlags = true))
        }
        assertEquals(
            listOf("🇯🇵 日本  ·  Japan", "🇯🇵 Japan", "🇯🇵 日本", "🇯🇵 Japan  ·  日本"),
            labels,
        )
        assertEquals(
            "Japan  ·  日本",
            region.formattedDisplayLabel(RegionDisplayPreferences(RegionNameDisplayMode.ENGLISH_NATIVE, showFlags = false)),
        )
        assertEquals("Japan", NavRegion(id = "", name = "Japan", bounds = null)
            .formattedDisplayLabel(RegionDisplayPreferences(RegionNameDisplayMode.NATIVE_ONLY, showFlags = false)))
    }

    @Test
    fun parseMapRegionProviders_defaultsProviderNameToId() {
        val providers = parseMapRegionProviders(
            JSONObject(
                """
                {
                  "mapbox": {
                    "nav_regions": []
                  }
                }
                """.trimIndent()
            )
        )

        assertEquals(1, providers.size)
        assertEquals("mapbox", providers.single().name)
    }

    @Test
    fun parseMapRegionProviders_keepsUnavailableLeafWithoutBounds() {
        val providers = parseMapRegionProviders(
            JSONObject(
                """
                {
                  "mapbox": {
                    "name": "Mapbox",
                    "nav_regions": [
                      {
                        "name": "World",
                        "available": false,
                        "subRegions": []
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val region = providers.single().navRegions.single()
        assertEquals(false, region.available)
        assertNull(region.bounds)
    }
}
