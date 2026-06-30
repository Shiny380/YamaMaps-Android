package com.dmcdev.yama.community

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.dmcdev.yama.draw.cloud.GeoJsonBoundingBox
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentListResponse
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedListQuery

internal data class CommunityPublishedQuery(
    val title: String?,
    val bbox: GeoJsonBoundingBox?,
)

internal class CommunityPagingSource(
    private val query: CommunityPublishedQuery,
    private val loadPage: suspend (GeoJsonPublishedListQuery) -> GeoJsonPublishedDocumentListResponse,
) : PagingSource<Int, CommunityListItem>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, CommunityListItem> {
        val offset = params.key ?: 0
        return runCatching {
            val response = loadPage(
                GeoJsonPublishedListQuery(
                    title = query.title,
                    bbox = query.bbox,
                    limit = params.loadSize,
                    offset = offset,
                ),
            )
            val pageSize = response.limit.takeIf { it > 0 } ?: params.loadSize
            LoadResult.Page(
                data = response.documents.map { it.toCommunityListItem() },
                prevKey = offset.takeIf { it > 0 }?.let { (it - pageSize).coerceAtLeast(0) },
                nextKey = if (response.documents.size < pageSize) {
                    null
                } else {
                    offset + response.documents.size
                },
            )
        }.getOrElse { error ->
            LoadResult.Error(error)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, CommunityListItem>): Int? {
        val anchorPosition = state.anchorPosition ?: return null
        val anchorPage = state.closestPageToPosition(anchorPosition) ?: return null
        return anchorPage.prevKey?.plus(state.config.pageSize)
            ?: anchorPage.nextKey?.minus(state.config.pageSize)
    }
}
