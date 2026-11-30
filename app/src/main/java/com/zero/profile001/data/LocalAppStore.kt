package com.zero.profile001.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.zero.profile001.tech.StructuredManualKnowledge

/**
 * 端上轻量持久化：用 SharedPreferences + Gson 存储列表型业务数据与设备结构化说明书知识。
 */
class LocalAppStore internal constructor(private val sp: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("profile001.local_store.v1", Context.MODE_PRIVATE)
    )

    private val gson = Gson()

    data class HistoryRecord(
        val title: String,
        val timeText: String,
        val summary: String
    )

    data class CommunityPost(
        val id: String,
        val tag: String,
        val tagColor: String,
        val timeText: String,
        val title: String,
        val author: String,
        val content: String,
        val imageUri: String? = null,
        val views: Int = 0,
        val likes: Int = 0,
        val comments: List<Comment> = emptyList()
    )

    data class Comment(
        val author: String,
        val content: String,
        val timeText: String
    )

    data class MyDevice(
        val name: String,
        val type: String,
        val model: String,
        val imageUri: String? = null,
        val hasOfflineManual: Boolean = false,
        val manualUri: String? = null,
        val manualFileName: String? = null
    )

    data class InboxMessage(
        val id: Long,
        val role: String,
        val title: String,
        val content: String,
        val timeText: String,
        val unread: Boolean
    )

    data class RecentMedia(
        val uri: String,
        val timeText: String
    )

    data class SavedDeviceKnowledge(
        val deviceName: String,
        val manualId: String? = null,
        val knowledge: StructuredManualKnowledge,
        val updatedAtMs: Long = System.currentTimeMillis()
    )

    private inline fun <reified T : Any> readList(key: String): List<T> {
        return runCatching {
            val raw = sp.getString(key, null) ?: return emptyList()
            val type = TypeToken.getParameterized(List::class.java, T::class.java).type
            gson.fromJson<List<T?>>(raw, type).orEmpty().filterNotNull()
        }.getOrElse { emptyList() }
    }

    private fun <T> writeList(key: String, list: List<T>) {
        sp.edit().putString(key, gson.toJson(list)).apply()
    }

    fun getHistory(): List<HistoryRecord> = readList(KEY_HISTORY)

    fun prependHistory(item: HistoryRecord, max: Int = 60) {
        val now = listOf(item) + getHistory()
        writeList(KEY_HISTORY, now.take(max))
    }

    fun getCommunityPosts(): List<CommunityPost> =
        readList<CommunityPost>(KEY_COMMUNITY_POSTS).mapNotNull { post ->
            // Gson leaves absent reference fields null when reading older records.
            val id = post.id.orEmpty()
            if (id.isBlank()) return@mapNotNull null
            val comments: List<Comment?>? = post.comments
            CommunityPost(
                id = id,
                tag = post.tag.orEmpty(),
                tagColor = post.tagColor.orEmpty(),
                timeText = post.timeText.orEmpty(),
                title = post.title.orEmpty(),
                author = post.author.orEmpty(),
                content = post.content.orEmpty(),
                imageUri = post.imageUri,
                views = post.views,
                likes = post.likes,
                comments = comments.orEmpty().filterNotNull()
            )
        }

    fun upsertCommunityPost(post: CommunityPost) {
        val current = getCommunityPosts().toMutableList()
        val idx = current.indexOfFirst { it.id == post.id }
        if (idx >= 0) current[idx] = post else current.add(0, post)
        writeList(KEY_COMMUNITY_POSTS, current)
    }

    fun addComment(postId: String, comment: Comment) {
        val current = getCommunityPosts().toMutableList()
        val idx = current.indexOfFirst { it.id == postId }
        if (idx < 0) return
        val old = current[idx]
        current[idx] = old.copy(comments = old.comments + comment)
        writeList(KEY_COMMUNITY_POSTS, current)
    }

    fun bumpViews(postId: String) {
        val current = getCommunityPosts().toMutableList()
        val idx = current.indexOfFirst { it.id == postId }
        if (idx < 0) return
        val p = current[idx]
        current[idx] = p.copy(views = (p.views + 1).coerceAtMost(999_999))
        writeList(KEY_COMMUNITY_POSTS, current)
    }

    fun toggleLike(postId: String, delta: Int) {
        val current = getCommunityPosts().toMutableList()
        val idx = current.indexOfFirst { it.id == postId }
        if (idx < 0) return
        val p = current[idx]
        current[idx] = p.copy(likes = (p.likes + delta).coerceAtLeast(0))
        writeList(KEY_COMMUNITY_POSTS, current)
    }

    fun getDevices(): List<MyDevice> = readList(KEY_DEVICES)

    fun upsertDevice(device: MyDevice) {
        val current = getDevices().toMutableList()
        val idx = current.indexOfFirst { it.name == device.name }
        if (idx < 0) {
            current.add(0, device)
        } else {
            val existing = current[idx]
            current[idx] = if (device.manualUri.isNullOrBlank()) {
                device.copy(
                    imageUri = device.imageUri ?: existing.imageUri,
                    hasOfflineManual = existing.hasOfflineManual,
                    manualUri = existing.manualUri,
                    manualFileName = existing.manualFileName
                )
            } else {
                device.copy(imageUri = device.imageUri ?: existing.imageUri)
            }
        }
        writeList(KEY_DEVICES, current)
    }

    fun getInbox(): List<InboxMessage> = readList(KEY_INBOX)

    fun setInbox(messages: List<InboxMessage>) {
        writeList(KEY_INBOX, messages)
    }

    fun getRecentMedia(): List<RecentMedia> = readList(KEY_RECENT_MEDIA)

    fun addRecentMedia(uri: String, timeText: String = "刚刚", max: Int = 12, replacesUri: String? = null) {
        val normalized = uri.trim()
        if (normalized.isBlank()) return
        val existing = getRecentMedia()
        val deduped = existing.filterNot { it.uri.equals(normalized, ignoreCase = true) || it.uri == replacesUri }
        val now = listOf(RecentMedia(uri = normalized, timeText = timeText)) + deduped
        writeList(KEY_RECENT_MEDIA, now.take(max))
    }

    fun saveDeviceKnowledge(knowledge: StructuredManualKnowledge, manualId: String? = null) {
        val name = knowledge.deviceName.trim()
        if (name.isBlank()) return
        val current = readList<SavedDeviceKnowledge>(KEY_DEVICE_KNOWLEDGE).toMutableList()
        val entry = SavedDeviceKnowledge(deviceName = name, manualId = manualId, knowledge = knowledge)
        val idx = current.indexOfFirst { it.deviceName.equals(name, ignoreCase = true) }
        if (idx >= 0) current[idx] = entry else current.add(0, entry)
        writeList(KEY_DEVICE_KNOWLEDGE, current.take(40))
    }

    fun getDeviceKnowledge(deviceName: String): SavedDeviceKnowledge? {
        val target = deviceName.trim()
        if (target.isBlank()) return null
        return readList<SavedDeviceKnowledge>(KEY_DEVICE_KNOWLEDGE)
            .firstOrNull { it.deviceName.equals(target, ignoreCase = true) }
    }

    fun getLatestDeviceKnowledge(): SavedDeviceKnowledge? {
        return readList<SavedDeviceKnowledge>(KEY_DEVICE_KNOWLEDGE).firstOrNull()
    }

    companion object {
        private const val KEY_HISTORY = "history.v1"
        private const val KEY_COMMUNITY_POSTS = "community.posts.v1"
        private const val KEY_DEVICES = "devices.v1"
        private const val KEY_INBOX = "inbox.v1"
        private const val KEY_RECENT_MEDIA = "recent.media.v1"
        private const val KEY_DEVICE_KNOWLEDGE = "device.knowledge.v1"
    }
}

