package com.dmcdev.yama.community

import androidx.paging.PagingSource
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentListResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityPagingSourceTest {
    @Test
    fun load_refreshReturnsMappedPageAndNextOffset() {
        val pagingSource = CommunityPagingSource(
            query = CommunityPublishedQuery(
                title = "ridge",
                bbox = null,
            ),
            loadPage = { query ->
                GeoJsonPublishedDocumentListResponse(
                    documents = List(query.limit) { index ->
                        GeoJsonPublishedDocumentListItem(
                            slug = "plan-${query.offset + index}",
                            title = "Plan ${query.offset + index}",
                            description = "Description ${query.offset + index}",
                            sizeBytes = 2048,
                            bbox = null,
                            centroid = null,
                            createdAt = "2026-06-15T00:00:00Z",
                            updatedAt = "2026-06-15T01:00:00Z",
                        )
                    },
                    limit = query.limit,
                    offset = query.offset,
                )
            },
        )

        val result = runBlocking {
            pagingSource.load(
                PagingSource.LoadParams.Refresh(
                    key = null,
                    loadSize = COMMUNITY_PAGE_SIZE,
                    placeholdersEnabled = false,
                ),
            )
        }

        require(result is PagingSource.LoadResult.Page)
        assertEquals(COMMUNITY_PAGE_SIZE, result.data.size)
        assertEquals("plan-0", result.data.first().slug)
        assertNull(result.prevKey)
        assertEquals(COMMUNITY_PAGE_SIZE, result.nextKey)
    }

    @Test
    fun load_appendReturnsNullNextKeyWhenShortPage() {
        val pagingSource = CommunityPagingSource(
            query = CommunityPublishedQuery(
                title = null,
                bbox = null,
            ),
            loadPage = { query ->
                GeoJsonPublishedDocumentListResponse(
                    documents = List(3) { index ->
                        GeoJsonPublishedDocumentListItem(
                            slug = "plan-${query.offset + index}",
                            title = "Plan ${query.offset + index}",
                            description = "Description ${query.offset + index}",
                            sizeBytes = 2048,
                            bbox = null,
                            centroid = null,
                            createdAt = "2026-06-15T00:00:00Z",
                            updatedAt = "2026-06-15T01:00:00Z",
                        )
                    },
                    limit = COMMUNITY_PAGE_SIZE,
                    offset = query.offset,
                )
            },
        )

        val result = runBlocking {
            pagingSource.load(
                PagingSource.LoadParams.Append(
                    key = COMMUNITY_PAGE_SIZE,
                    loadSize = COMMUNITY_PAGE_SIZE,
                    placeholdersEnabled = false,
                ),
            )
        }

        require(result is PagingSource.LoadResult.Page)
        assertEquals(3, result.data.size)
        assertEquals(0, result.prevKey)
        assertNull(result.nextKey)
    }

    @Test
    fun load_returnsErrorWhenApiFails() {
        val pagingSource = CommunityPagingSource(
            query = CommunityPublishedQuery(
                title = null,
                bbox = null,
            ),
            loadPage = {
                error("boom")
            },
        )

        val result = runBlocking {
            pagingSource.load(
                PagingSource.LoadParams.Refresh(
                    key = null,
                    loadSize = COMMUNITY_PAGE_SIZE,
                    placeholdersEnabled = false,
                ),
            )
        }

        assertTrue(result is PagingSource.LoadResult.Error)
        assertEquals("boom", (result as PagingSource.LoadResult.Error).throwable.message)
    }
}
