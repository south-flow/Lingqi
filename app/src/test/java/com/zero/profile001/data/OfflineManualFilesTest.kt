package com.zero.profile001.data

import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineManualFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun storesReadableBytesAndReusesIdenticalImports() {
        val directory = temp.newFolder()
        val data = "%PDF-1.7 test attachment".toByteArray()
        val saved = writeOfflineAttachment(directory, data.inputStream(), "pdf")

        assertEquals("pdf", saved.extension)
        assertArrayEquals(data, saved.readBytes())
        assertEquals(saved, writeOfflineAttachment(directory, data.inputStream(), "pdf"))
        assertEquals(listOf(saved), directory.listFiles()?.toList())
    }

    @Test
    fun failedCopyLeavesNoVisibleAttachment() {
        val directory = temp.newFolder()
        val interrupted = object : InputStream() {
            override fun read(): Int = throw IOException("read failed")
        }
        assertThrows(IOException::class.java) {
            writeOfflineAttachment(directory, interrupted, "pdf")
        }
        assertEquals(0, directory.listFiles()?.size)
    }
}
