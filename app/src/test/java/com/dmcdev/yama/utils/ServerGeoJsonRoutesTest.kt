package com.dmcdev.yama.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerGeoJsonRoutesTest {
    @Test
    fun geoJsonRoutes_useConfiguredBaseUrlAndQueryEncoding() {
        setDebugServerBaseUrlOverride("https://maps.example.com/root/")
        try {
            assertEquals(
                "https://maps.example.com/root/v1/be/me/entitlements",
                getEntitlementsURL(),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/billing/google/sync",
                getGoogleSubscriptionSyncURL(),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/geojson/list",
                getGeoJsonPrivateListURL(),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/geojson/doc-1",
                getGeoJsonPrivateDocumentURL("doc-1"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/geojson/doc-1/geojson",
                getGeoJsonPrivateDocumentDownloadURL("doc-1"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/geojson/doc-1/members",
                getGeoJsonDocumentMembersURL("doc-1"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/geojson/doc-1/members/user-2",
                getGeoJsonDocumentMemberURL("doc-1", "user-2"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/geojson/doc-1/share-links",
                getGeoJsonDocumentShareLinksURL("doc-1"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/geojson/doc-1/share-links/link-2",
                getGeoJsonDocumentShareLinkURL("doc-1", "link-2"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/users/search?q=dan%20smith",
                getUserSearchURL("dan smith"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/geojson/doc-1/publish",
                getGeoJsonPublishURL("doc-1"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/published/geojson?title=ridge%20line&bbox=1.0%2C2.0%2C3.0%2C4.0&limit=20&offset=40",
                getPublishedGeoJsonListURL(
                    title = "ridge line",
                    bbox = "1.0,2.0,3.0,4.0",
                    limit = 20,
                    offset = 40,
                ),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/published/geojson/slug-1/geojson",
                getPublishedGeoJsonDownloadURL("slug-1"),
            )
            assertEquals(
                "https://maps.example.com/root/v1/be/published/geojson/slug-1/report",
                getPublishedGeoJsonReportURL("slug-1"),
            )
        } finally {
            resetDebugServerBaseUrlOverride()
        }
    }
}
