package com.dmcdev.yama.announcements

import com.dmcdev.yama.auth.SupabaseAuthRepository
import com.dmcdev.yama.auth.SupabaseClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

internal interface AnnouncementRemote {
    suspend fun serverCursor(): Int
    suspend fun fetchAfter(id: Int, limit: Int = 20): List<Announcement>
    suspend fun acknowledge(id: Int): Int

    /** Newest first; the server's read cursor bounds history. */
    suspend fun fetchHistory(
        throughId: Int,
        beforeId: Int? = null,
        limit: Int = 20,
    ): List<Announcement>
}

internal class SupabaseAnnouncementRemote(
    private val expectedUserId: String,
    private val client: SupabaseClient = SupabaseClientProvider.requireClient(),
) : AnnouncementRemote {
    private fun verifyAccount() {
        check(SupabaseAuthRepository.currentUser()?.id == expectedUserId) {
            "Authenticated user changed during announcement request"
        }
    }

    override suspend fun serverCursor(): Int {
        verifyAccount()
        return client.from("user_state")
            .select(columns = Columns.raw("last_read_announcement_id")) {
                limit(1)
            }
            .decodeList<JsonObject>()
            .firstOrNull()?.get("last_read_announcement_id")
            ?.jsonPrimitive?.intOrNull ?: 0
    }

    override suspend fun fetchAfter(id: Int, limit: Int): List<Announcement> {
        verifyAccount()
        return client.from("announcements")
            .select(
                columns = Columns.raw(
                    "id,title,summary,content_format,body_markdown,published_at,expires_at,min_android_version_code"
                )
            ) {
                filter { gt("id", id) }
                order("id", Order.ASCENDING)
                limit(limit.toLong())
            }
            .decodeList<JsonObject>()
            .map { it.toAnnouncement() }
    }

    override suspend fun fetchHistory(
        throughId: Int,
        beforeId: Int?,
        limit: Int,
    ): List<Announcement> {
        verifyAccount()
        return client.from("announcements")
            .select(
                columns = Columns.raw(
                    "id,title,summary,content_format,body_markdown,published_at,expires_at,min_android_version_code"
                )
            ) {
                filter {
                    lte("id", throughId)
                    beforeId?.let { lt("id", it) }
                    eq("content_format", "markdown")
                }
                order("id", Order.DESCENDING)
                limit(limit.toLong())
            }
            .decodeList<JsonObject>()
            .map { it.toAnnouncement() }
    }

    override suspend fun acknowledge(id: Int): Int {
        verifyAccount()
        return client.postgrest.rpc(
            "mark_announcement_read",
            buildJsonObject { put("p_announcement_id", JsonPrimitive(id)) },
        ).data.trim().toInt()
    }
}

private fun JsonObject.toAnnouncement(): Announcement = Announcement(
    id = requireNotNull(get("id")?.jsonPrimitive?.intOrNull) { "Announcement ID is missing" },
    title = requireNotNull(get("title")?.jsonPrimitive?.contentOrNull),
    summary = requireNotNull(get("summary")?.jsonPrimitive?.contentOrNull),
    contentFormat = requireNotNull(get("content_format")?.jsonPrimitive?.contentOrNull),
    bodyMarkdown = get("body_markdown")?.jsonPrimitive?.contentOrNull,
    expiresAt = get("expires_at")?.jsonPrimitive?.contentOrNull,
    minAndroidVersionCode = get("min_android_version_code")?.jsonPrimitive?.intOrNull,
    publishedAt = get("published_at")?.jsonPrimitive?.contentOrNull,
)
