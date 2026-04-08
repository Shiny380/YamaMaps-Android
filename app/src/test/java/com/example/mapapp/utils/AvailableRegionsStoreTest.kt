package com.example.mapapp.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AvailableRegionsStoreTest {

    @Test
    fun parseRegion_returnsRegion_whenJsonIsValid() {
        val region = AvailableRegionsStore.parseRegion(validRegionJson)

        assertNotNull(region)
        assertEquals("Root", region?.name)
        assertEquals("child-1", region?.subRegions?.singleOrNull()?.id)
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

    companion object {
        private val validRegionJson = """
            {
              "tile_id": "root-1",
              "name": "Root",
              "bounds": {
                "north": 10.0,
                "east": 20.0,
                "south": 0.0,
                "west": -10.0
              },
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
                  "subRegions": []
                }
              ]
            }
        """.trimIndent()
    }
}
