package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.utils.resetDebugServerBaseUrlOverride
import com.dmcdev.yama.utils.setDebugServerBaseUrlOverride
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeoJsonCloudApiShareLinkTest {
    private val requests = mutableListOf<Request>()

    @Before
    fun setUp() {
        setDebugServerBaseUrlOverride("https://maps.example.test")
    }

    @After
    fun tearDown() {
        resetDebugServerBaseUrlOverride()
    }

    @Test
    fun detailDownloadAndUpdate_attachTokenOnlyWhenProvided() = runBlocking {
        val client = client { request ->
            when {
                request.method == "GET" && request.url.encodedPath.endsWith("/geojson") ->
                    success(request, sampleGeoJson())

                request.method == "GET" ->
                    success(request, sampleDetail())

                request.method == "PUT" ->
                    success(
                        request,
                        """{"documentId":"doc-1","version":4,"created":false}""",
                    )

                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }
        val api = GeoJsonCloudApi(client)

        api.getPrivateDocument("doc-1", "token-1")
        api.downloadPrivateDocument("doc-1", "token-2")
        api.updatePrivateDocument(
            documentId = "doc-1",
            geoJson = sampleGeoJson(),
            expectedVersion = 3,
            shareToken = "token-3",
        )
        api.getPrivateDocument("doc-1", null)

        assertEquals("token-1", requests[0].header("X-GeoJSON-Share-Token"))
        assertEquals("token-2", requests[1].header("X-GeoJSON-Share-Token"))
        assertEquals("token-3", requests[2].header("X-GeoJSON-Share-Token"))
        assertEquals("\"3\"", requests[2].header("If-Match"))
        assertNull(requests[3].header("X-GeoJSON-Share-Token"))
    }

    @Test
    fun shareLinkManagement_usesExpectedPathsMethodsAndBody() = runBlocking {
        val client = client { request ->
            when (request.method) {
                "GET" -> success(
                    request,
                    """
                    {
                      "shareLinks":[
                        {
                          "id":"link-listed",
                          "name":"Listed link",
                          "token":"token-listed",
                          "permission":"viewer",
                          "restrictions":["copy"],
                          "expiresAt":null,
                          "createdBy":"user-1",
                          "createdAt":"2026-09-25T00:00:00Z"
                        }
                      ]
                    }
                    """.trimIndent(),
                )
                "POST" -> success(
                    request,
                    """
                    {
                      "id":"link-1",
                      "name":"Created link",
                      "permission":"editor",
                      "restrictions":["copy"],
                      "expiresAt":null,
                      "createdBy":"user-1",
                      "createdAt":"2026-09-25T00:00:00Z",
                      "token":"token-created"
                    }
                    """.trimIndent(),
                    code = 201,
                )
                "PATCH" -> success(
                    request,
                    """
                    {
                      "id":"link-1",
                      "name":"Family",
                      "permission":"editor",
                      "restrictions":[],
                      "expiresAt":null,
                      "createdBy":"user-1",
                      "createdAt":"2026-09-25T00:00:00Z",
                      "token":"token-created"
                    }
                    """.trimIndent(),
                )
                "DELETE" -> success(request, "", code = 204)
                else -> error("Unexpected method ${request.method}")
            }
        }
        val api = GeoJsonCloudApi(client)

        val listed = api.listDocumentShareLinks("doc-1")
        val created = api.createDocumentShareLink(
            documentId = "doc-1",
            name = "  Created link  ",
            permission = GeoJsonDocumentPermission.EDITOR,
            expiresAt = null,
            restrictions = setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY),
        )
        val patched = api.patchDocumentShareLink(
            documentId = "doc-1",
            linkId = "link-1",
            name = "Family",
            expiresAt = null,
            restrictions = emptySet(),
        )
        api.revokeDocumentShareLink("doc-1", "link-1")

        assertTrue(requests[0].url.encodedPath.endsWith("/geojson/doc-1/share-links"))
        assertEquals("GET", requests[0].method)
        assertEquals("Listed link", listed.single().name)
        assertEquals("token-listed", listed.single().token)
        assertEquals(setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY), listed.single().restrictions)
        assertTrue(requests[1].url.encodedPath.endsWith("/geojson/doc-1/share-links"))
        assertEquals("POST", requests[1].method)
        assertTrue(requestBody(requests[1]).contains("\"name\":\"Created link\""))
        assertTrue(requestBody(requests[1]).contains("\"permission\":\"editor\""))
        assertTrue(requestBody(requests[1]).contains("\"restrictions\":[\"copy\"]"))
        assertTrue(requestBody(requests[1]).contains("\"expiresAt\":null"))
        assertEquals("Created link", created.name)
        assertEquals("token-created", created.token)
        assertEquals(setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY), created.restrictions)

        assertTrue(requests[2].url.encodedPath.endsWith("/geojson/doc-1/share-links/link-1"))
        assertEquals("PATCH", requests[2].method)
        assertTrue(requestBody(requests[2]).contains("\"name\":\"Family\""))
        assertTrue(requestBody(requests[2]).contains("\"restrictions\":[]"))
        assertTrue(requestBody(requests[2]).contains("\"expiresAt\":null"))
        assertEquals("Family", patched.name)
        assertTrue(patched.restrictions.isEmpty())

        assertTrue(requests[3].url.encodedPath.endsWith("/geojson/doc-1/share-links/link-1"))
        assertEquals("DELETE", requests[3].method)
    }

    @Test
    fun updateMember_sendsRestrictions() = runBlocking {
        val api = GeoJsonCloudApi(client { request -> success(request, "") })

        api.putDocumentMember(
            documentId = "doc-1",
            userId = "member-1",
            permission = GeoJsonDocumentPermission.VIEWER,
            restrictions = setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY),
        )

        assertEquals("PUT", requests.single().method)
        assertTrue(requestBody(requests.single()).contains("\"permission\":\"viewer\""))
        assertTrue(requestBody(requests.single()).contains("\"restrictions\":[\"copy\"]"))
    }

    @Test
    fun patchShareLink_canSetFutureExpiry() = runBlocking {
        val client = client { request ->
            success(
                request,
                """
                {
                  "id":"link-1",
                  "name":"Family",
                  "token":"token-1",
                  "permission":"viewer",
                  "expiresAt":"2026-10-20T00:00:00Z",
                  "createdBy":"user-1",
                  "createdAt":"2026-09-25T00:00:00Z"
                }
                """.trimIndent(),
            )
        }
        val api = GeoJsonCloudApi(client)

        val updated = api.patchDocumentShareLink(
            documentId = "doc-1",
            linkId = "link-1",
            name = "Family",
            expiresAt = "2026-10-20T00:00:00Z",
            restrictions = emptySet(),
        )

        assertEquals("PATCH", requests.single().method)
        assertTrue(requestBody(requests.single()).contains("\"name\":\"Family\""))
        assertTrue(requestBody(requests.single()).contains("\"expiresAt\":\"2026-10-20T00:00:00Z\""))
        assertEquals("2026-10-20T00:00:00Z", updated.expiresAt)
    }

    @Test
    fun createShareLink_rejectsManagerBeforeRequest() = runBlocking {
        val api = GeoJsonCloudApi(client { request -> success(request, "{}") })

        val result = runCatching {
            api.createDocumentShareLink(
                documentId = "doc-1",
                name = "Manager link",
                permission = GeoJsonDocumentPermission.MANAGER,
                expiresAt = null,
                restrictions = emptySet(),
            )
        }

        assertTrue(result.isFailure)
        assertTrue(requests.isEmpty())
    }

    private fun client(
        responder: (Request) -> Response,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            requests += request
            responder(request)
        }
        .build()

    private fun success(
        request: Request,
        body: String,
        code: Int = 200,
    ): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("OK")
        .body(body.toResponseBody())
        .build()

    private fun requestBody(request: Request): String {
        val buffer = Buffer()
        request.body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    private fun sampleDetail(): String = """
        {
          "documentId":"doc-1",
          "owner":{
            "userId":"owner-1",
            "username":"owner",
            "displayName":"Plan Owner",
            "avatarPath":null
          },
          "name":"Shared",
          "version":3,
          "permission":"editor",
          "sizeBytes":100,
          "bbox":null,
          "centroid":null,
          "createdAt":"2026-09-24T00:00:00Z",
          "updatedAt":"2026-09-25T00:00:00Z",
          "publishedSlug":null,
          "geojson":${sampleGeoJson()}
        }
    """.trimIndent()

    private fun sampleGeoJson(): String = """
        {
          "type":"FeatureCollection",
          "metadata":{"canvasName":"Shared","regionId":"region-1"},
          "features":[]
        }
    """.trimIndent()
}
