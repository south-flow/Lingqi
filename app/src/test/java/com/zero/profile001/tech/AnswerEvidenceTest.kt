package com.zero.profile001.tech

import com.google.gson.Gson
import com.zero.profile001.ModelArchives
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AnswerEvidenceTest {
    @Test fun localWorkflowNeverDisplaysNullAsCloudExecution() {
        val text = TechRouteService(OkHttpClient()).formatRagAnswer(JSONObject("""
            {"answer":"原文","provider":"local_agents","execution_id":null,"local_run_id":"local-test"}
        """))!!
        assertTrue(text.contains("本地角色编排"))
        assertTrue(text.contains("本地运行编号：local-test"))
        assertFalse(text.contains("云端执行编号"))
    }
    @Test fun cloudEvidenceShowsExcerptAndExecutionWithoutInventedPageZero() {
        val text = TechRouteService(OkHttpClient()).formatRagAnswer(JSONObject("""
            {"answer":"按下定时键","provider":"agentarts","execution_id":"test-exec",
             "evidence":[{"text":"定时键调整预约时间","page_no":0}]}
        """))!!
        assertTrue(text.contains("定时键调整预约时间"))
        assertTrue(text.contains("test-exec"))
        assertTrue(text.contains("页码未知"))
        assertFalse(text.contains("第 0 页"))
    }

    @Test fun localFallbackIsVisible() {
        val text = TechRouteService(OkHttpClient()).formatRagAnswer(JSONObject("""
            {"answer":"原文","provider":"local_retrieval","fallback_reason":"model_unavailable",
             "citations":[{"text":"原文","page_no":3}]}
        """))!!
        assertTrue(text.contains("第 3 页"))
        assertTrue(text.contains("大模型暂不可用"))
        assertFalse(text.contains("云端执行编号"))
    }

    @Test fun archivedKnowledgeRemainsAssociatedWithItsOwnDevice() {
        val archive = ModelArchives.Archive(
            ThreeDModelingResult("1",0,null,null,"test"), emptyList(), "turntable",
            StructuredManualKnowledge("盒子A", emptyList()))
        val gson=Gson()
        val restored=gson.fromJson(gson.toJson(archive),ModelArchives.Archive::class.java)
        assertEquals("盒子A",restored.knowledge!!.deviceName)
        val old=gson.fromJson("""{"frames":[],"captureMode":"orbit"}""", ModelArchives.Archive::class.java)
        assertNull(old.knowledge)
    }
}
