package com.zero.profile001.data

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LocalAppStoreTest {
    @Test
    fun multipleImagesSurviveReopenCommentsAndViewUpdates() {
        val data = mutableMapOf<String, String>()
        val store = LocalAppStore(preferences(data))
        val images = listOf("file:///private/a.jpg", "file:///private/b.jpg")
        val post = LocalAppStore.CommunityPost("images", "分享", "#137C66", "刚刚", "设备照片", "我", "", imageUri = images.first(), imageUris = images)
        store.publishCommunityPost(post)
        val reopened = LocalAppStore(preferences(data))
        reopened.addComment(post.id, LocalAppStore.Comment("我", "补充说明", "刚刚"))
        reopened.bumpViews(post.id)
        val loaded = reopened.getCommunityPosts().single()
        assertEquals(images, loaded.imageUris)
        assertEquals(1, loaded.views)
        assertEquals("补充说明", loaded.comments.single().content)
    }

    @Test
    fun oldSingleImageAndMissingOrNullImageListsRemainReadable() {
        val raw = """[{"id":"a","imageUri":"content://old/image"},{"id":"b","imageUris":null},{"id":"c","imageUris":[null,"","file:///a.jpg","file:///a.jpg"]}]"""
        val posts = LocalAppStore(preferences(mutableMapOf("community.posts.v1" to raw))).getCommunityPosts()
        assertEquals(listOf("content://old/image"), posts[0].imageUris)
        assertEquals(emptyList<String>(), posts[1].imageUris)
        assertEquals(listOf("file:///a.jpg"), posts[2].imageUris)
    }

    @Test
    fun emptyPostAndTooManyPicturesCannotBePublished() {
        val store = LocalAppStore(preferences(mutableMapOf()))
        val empty = LocalAppStore.CommunityPost("empty", "分享", "", "", "标题", "我", "")
        assertThrows(IllegalArgumentException::class.java) { store.publishCommunityPost(empty) }
        assertThrows(IllegalArgumentException::class.java) { store.publishCommunityPost(empty.copy(imageUris = (1..10).map { "file:///$it.jpg" })) }
    }
    @Test
    fun readsLegacyCommunityPostsWithoutComments() {
        val raw = """
            [
              null,
              {"id":"old","title":"旧帖"},
              {"id":"current","title":"新帖","comments":[null,{"author":"用户","content":"评论","timeText":"刚刚"}]}
            ]
        """.trimIndent()
        val posts = LocalAppStore(preferences(mutableMapOf("community.posts.v1" to raw))).getCommunityPosts()

        assertEquals(listOf("旧帖", "新帖"), posts.map { it.title })
        assertEquals(emptyList<LocalAppStore.Comment>(), posts.first().comments)
        assertEquals("评论", posts.last().comments.single().content)
    }

    @Test
    fun rescanningDeviceKeepsItsAttachmentAndReimportCanReplaceIt() {
        val store = LocalAppStore(preferences(mutableMapOf()))
        val scanned = LocalAppStore.MyDevice("热水器", "家电", "X1")
        val imported = scanned.copy(
            hasOfflineManual = true,
            manualUri = "content://app.fileprovider/offline_manuals/manual.pdf",
            manualFileName = "热水器.pdf"
        )
        store.upsertDevice(imported)
        store.upsertDevice(scanned)
        assertEquals(imported, store.getDevices().single())

        val replacement = imported.copy(manualUri = "content://app.fileprovider/offline_manuals/new.pdf")
        store.upsertDevice(replacement)
        assertEquals(replacement, store.getDevices().single())
    }

    private fun preferences(values: MutableMap<String, String>): SharedPreferences {
        val editor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java)
        ) { proxy, method, args ->
            when (method.name) {
                "putString" -> proxy.also { values[args[0] as String] = args[1] as String }
                "apply" -> null
                "commit" -> true
                else -> error("Unexpected editor method ${method.name}")
            }
        } as SharedPreferences.Editor
        return Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getString" -> values[args[0] as String] ?: args[1]
                "edit" -> editor
                else -> error("Unexpected preferences method ${method.name}")
            }
        } as SharedPreferences
    }
}
