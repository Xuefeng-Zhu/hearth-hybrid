package com.frankzhu.hearthhybrid.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GeocodeParsingTest {
    @Test
    fun buildGeocodeUrlEncodesTrimmedCityName() {
        assertEquals(
            "https://geocoding-api.open-meteo.com/v1/search?count=1&name=New%20York",
            HearthHelpers.buildGeocodeUrl("  New York  "),
        )
        assertEquals("", HearthHelpers.buildGeocodeUrl("   "))
        assertEquals("", HearthHelpers.buildGeocodeUrl(null))
    }

    @Test
    fun parseGeocodeResponseExtractsNameAdmin1CountryAndCoords() {
        val raw = """
            {
              "results": [
                {
                  "id": 5809844,
                  "name": "Seattle",
                  "latitude": 47.60621,
                  "longitude": -122.33207,
                  "admin1": "Washington",
                  "country": "United States"
                }
              ]
            }
        """.trimIndent()

        val parsed = HearthHelpers.parseGeocodeResponse(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals("Seattle", parsed.name)
        assertEquals("Washington", parsed.admin1)
        assertEquals("United States", parsed.country)
        assertEquals("Seattle, Washington, United States", parsed.label)
        assertEquals(47.60621, parsed.lat, 1e-6)
        assertEquals(-122.33207, parsed.lon, 1e-6)
    }

    @Test
    fun parseGeocodeResponseHandlesMissingAdmin1OrNullFields() {
        val raw = """
            {
              "results": [
                {
                  "name": "Singapore",
                  "latitude": 1.28967,
                  "longitude": 103.85007,
                  "admin1": null,
                  "country": "Singapore"
                }
              ]
            }
        """.trimIndent()

        val parsed = HearthHelpers.parseGeocodeResponse(raw)
        assertNotNull(parsed)
        assertEquals("Singapore, Singapore", parsed?.label)
    }

    @Test
    fun parseGeocodeResponseReturnsNullOnEmptyMalformedOrOutOfRange() {
        assertNull(HearthHelpers.parseGeocodeResponse("""{"results": []}"""))
        assertNull(HearthHelpers.parseGeocodeResponse("""{}"""))
        assertNull(HearthHelpers.parseGeocodeResponse("""not-json"""))
        assertNull(
            HearthHelpers.parseGeocodeResponse(
                """{"results":[{"name":"Invalid","latitude":95.0,"longitude":10.0}]}"""
            )
        )
        assertNull(
            HearthHelpers.parseGeocodeResponse(
                """{"results":[{"name":"   ","latitude":47.6,"longitude":-122.3}]}"""
            )
        )
    }
}
