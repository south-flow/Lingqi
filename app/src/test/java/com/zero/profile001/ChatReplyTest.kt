package com.zero.profile001

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatReplyTest {
    @Test
    fun answersReplaceTheirOwnPlaceholdersWhenTheyReturnOutOfOrder() {
        val firstPending = ChatMessage(false, "等待回复")
        val secondPending = ChatMessage(false, "等待回复")
        val messages = listOf(
            ChatMessage(true, "第一问"),
            firstPending,
            ChatMessage(true, "第二问"),
            secondPending,
            ChatMessage(false, "实时引导已启动")
        )

        val answered = messages
            .replacePendingReply(secondPending, "第二答")
            .replacePendingReply(firstPending, "第一答")

        assertEquals(
            listOf("第一问", "第一答", "第二问", "第二答", "实时引导已启动"),
            answered.map { it.content }
        )
    }
}
