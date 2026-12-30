package com.lazynotes.shared.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class NoteSyncPayload(
    val body: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val tagIds: List<String>,
)

@Serializable
internal data class TagSyncPayload(
    val name: String,
    val nameKey: String,
)

/** 同步操作载荷编解码工具；删除操作不编码载荷，避免残留已删正文。 */
internal object SyncPayloadCodec {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    fun encodeNote(
        body: String,
        createdAtMs: Long,
        updatedAtMs: Long,
        tagIds: List<String>
    ): String =
        json.encodeToString(NoteSyncPayload(body, createdAtMs, updatedAtMs, tagIds))

    fun encodeTag(name: String, nameKey: String): String =
        json.encodeToString(TagSyncPayload(name, nameKey))

    fun decodeNote(raw: String): NoteSyncPayload = json.decodeFromString(raw)

    fun decodeTag(raw: String): TagSyncPayload = json.decodeFromString(raw)
}
