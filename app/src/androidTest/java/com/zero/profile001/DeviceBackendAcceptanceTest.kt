package com.zero.profile001

import android.Manifest
import android.graphics.Bitmap
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.zero.profile001.tech.TechRouteService
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Network contract tests deliberately do not depend on the UI automation engine. */
class DeviceBackendAcceptanceTest {
    private val client = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
    private fun request(path: String, payload: JSONObject? = null): JSONObject {
        val builder = Request.Builder().url("http://127.0.0.1:8000$path")
        if (payload != null) builder.post(payload.toString().toRequestBody("application/json".toMediaType()))
        return client.newCall(builder.build()).execute().use {
            assertTrue("$path HTTP ${it.code}", it.isSuccessful)
            JSONObject(it.body!!.string()).also { result -> assertTrue(result.getBoolean("success")) }.getJSONObject("data")
        }
    }

    @Test fun phoneImportsManualAndAnswersWithEvidence() = runBlocking {
        assertEquals("ok", request("/healthy").getString("status"))
        val created = request("/v2/manual/ingest", JSONObject().put("display_name", "真机验收测试设备")
            .put("pdf_text", "按下定时键调整预约时间。清洁前请断开电源。")
            .put("use_llm", false))
        var finished = false
        for (i in 0 until 60) {
            val task = request("/v2/tasks/${created.getString("task_id")}")
            assertNotEquals(task.optString("error"), "failed", task.getString("status"))
            if (task.getString("status") == "succeeded") { finished = true; break }
            Thread.sleep(500)
        }
        assertTrue("manual ingest timed out", finished)
        val id = created.getString("manual_id")
        val result = request("/v2/manual/rag/query", JSONObject().put("manual_id", id).put("query", "如何调整预约时间"))
        assertTrue(result.getString("answer").contains("定时"))
        assertTrue(result.getJSONArray("citations").length() > 0)
        // Exercise the production Android adapter as well as the raw API contract.
        val answer = TechRouteService(client).ragAnswer("如何调整预约时间", id)
        assertTrue(answer.orEmpty().contains("回答来源：本地说明书检索"))
    }

    @Test fun phoneWebSocketReceivesErrorWithoutDisconnecting() {
        val started = request("/v1/tracking/sam2/start", JSONObject().put("pipeline", "sam2")
            .put("device_name", "真机协议验收").put("control", "测试按钮"))
        val latch = CountDownLatch(1)
        var response: JSONObject? = null
        var failure: Throwable? = null
        val ws = client.newWebSocket(Request.Builder().url("ws://127.0.0.1:8000/ws/tracking/${started.getString("session_id")}").build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "frame").put("frame_id", 1).put("image_b64", "not-an-image").toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                val obj = JSONObject(text)
                if (obj.optString("type") == "tracking_result") { response = obj; latch.countDown() }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { failure = t; latch.countDown() }
        })
        try {
            assertTrue("WebSocket result timed out", latch.await(30, TimeUnit.SECONDS))
            assertNull(failure)
            assertEquals("frame_processing_failed", response?.getString("error_code"))
            assertEquals(0.0, response!!.getDouble("confidence"), 0.0)
        } finally { ws.close(1000, "acceptance complete") }
    }

}
