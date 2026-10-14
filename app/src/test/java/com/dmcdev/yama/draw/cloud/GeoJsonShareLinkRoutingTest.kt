package com.dmcdev.yama.draw.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeoJsonShareLinkRoutingTest {
    private val documentId = "123e4567-e89b-12d3-a456-426614174000"

    @Test
    fun parse_validCanonicalLink() {
        assertEquals(
            PendingGeoJsonShareLink(documentId, "AbCd_123-xyz"),
            parseGeoJsonShareLinkUrl(
                "https://yamamaps.com/share/plan/$documentId?token=AbCd_123-xyz"
            ),
        )
    }

    @Test
    fun parse_allowsExtraQueryParametersAndDecodesToken() {
        assertEquals(
            PendingGeoJsonShareLink(documentId, "token/value"),
            parseGeoJsonShareLinkUrl(
                "https://yamamaps.com/share/plan/$documentId?source=friend&token=token%2Fvalue"
            ),
        )
    }

    @Test
    fun parse_rejectsMissingOrEmptyToken() {
        assertNull(parseGeoJsonShareLinkUrl("https://yamamaps.com/share/plan/$documentId"))
        assertNull(parseGeoJsonShareLinkUrl("https://yamamaps.com/share/plan/$documentId?token="))
    }

    @Test
    fun parse_rejectsMissingOrInvalidDocumentId() {
        assertNull(parseGeoJsonShareLinkUrl("https://yamamaps.com/share/plan/?token=abc"))
        assertNull(parseGeoJsonShareLinkUrl("https://yamamaps.com/share/plan/not-a-uuid?token=abc"))
    }

    @Test
    fun parse_rejectsWrongSchemeHostOrPath() {
        assertNull(
            parseGeoJsonShareLinkUrl(
                "http://yamamaps.com/share/plan/$documentId?token=abc"
            )
        )
        assertNull(
            parseGeoJsonShareLinkUrl(
                "https://api.yamamaps.com/share/plan/$documentId?token=abc"
            )
        )
        assertNull(
            parseGeoJsonShareLinkUrl(
                "https://yamamaps.com/plans/$documentId?token=abc"
            )
        )
    }

    @Test
    fun build_createsCanonicalLink() {
        assertEquals(
            "https://yamamaps.com/share/plan/$documentId?token=abc_def-123",
            buildGeoJsonShareUrl(documentId, "abc_def-123"),
        )
    }
}
