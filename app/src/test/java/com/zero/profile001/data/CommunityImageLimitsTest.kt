package com.zero.profile001.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class CommunityImageLimitsTest {
    @Test fun oversizedAttachmentStopsBeforeWritingBeyondLimit() {
        val output = ByteArrayOutputStream()
        assertThrows(IllegalArgumentException::class.java) {
            copyBoundedImage(ByteArrayInputStream(ByteArray(20000)), output, 10000)
        }
        assertTrue(output.size() <= 10000)
    }
    @Test fun exactLimitIsCopiedAndEmptyAttachmentRejected() {
        val output = ByteArrayOutputStream()
        val input = ByteArray(10000) { (it % 255).toByte() }
        copyBoundedImage(ByteArrayInputStream(input), output, 10000)
        assertArrayEquals(input, output.toByteArray())
        assertThrows(IllegalArgumentException::class.java) { copyBoundedImage(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream()) }
    }
}
