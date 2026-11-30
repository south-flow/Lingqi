package com.zero.profile001.data

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalAppStoreTest {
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
