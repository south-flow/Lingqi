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

/** Runs on the connected phone against adb reverse tcp:8000 tcp:8000. */
class DeviceAcceptanceTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    // Some vendor ROMs block Compose's accessibility-based activity startup.
    // Opt in before the Compose rule starts; the independent backend/camera tests remain usable.
    private val optIn = org.junit.rules.TestRule { base, _ ->
        object : org.junit.runners.model.Statement() {
            override fun evaluate() {
                org.junit.Assume.assumeTrue("Compose navigation requires explicit composeUi=1",
                    InstrumentationRegistry.getArguments().getString("composeUi") == "1")
                base.evaluate()
            }
        }
    }
    @get:Rule val rules: org.junit.rules.TestRule = org.junit.rules.RuleChain
        .outerRule(optIn).around(org.junit.rules.Timeout.seconds(150)).around(compose)
    private val client = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()

    @org.junit.Before fun reportBodyStart() {
        InstrumentationRegistry.getInstrumentation().sendStatus(2,
            android.os.Bundle().apply { putString("phase", "activity_ready") })
    }

    private fun request(path: String, payload: JSONObject? = null): JSONObject {
        val builder = Request.Builder().url("http://127.0.0.1:8000$path")
        if (payload != null) builder.post(payload.toString().toRequestBody("application/json".toMediaType()))
        return client.newCall(builder.build()).execute().use {
            assertTrue("$path HTTP ${it.code}", it.isSuccessful)
            JSONObject(it.body!!.string()).also { result -> assertTrue(result.getBoolean("success")) }.getJSONObject("data")
        }
    }

    private fun preview(view: View): PreviewView? {
        if (view is PreviewView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) preview(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun requireCameraPermission() {
        assertEquals("请先在应用正常的权限弹窗中允许使用相机，再执行真机相机测试。",
            android.content.pm.PackageManager.PERMISSION_GRANTED,
            compose.activity.checkSelfPermission(Manifest.permission.CAMERA))
    }

    @Test fun homeManualNavigationAndActualCameraPreview() {
        requireCameraPermission()
        compose.onNodeWithText("说明书解析与导入").performClick()
        compose.onNodeWithText("说明书解析").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("立即体验").performClick()
        var cameraFrame: Bitmap? = null
        compose.waitUntil(timeoutMillis = 25_000) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                cameraFrame = preview(compose.activity.window.decorView)?.let { captureStreamingCameraFrame(it) }
            }
            cameraFrame != null && cameraFrame!!.width > 0
        }
        assertNotNull("Actual CameraX frame must be available", cameraFrame)
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val output = File(compose.activity.getExternalFilesDir(null), "acceptance-camera.png")
        output.outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        screenshot.recycle()
        cameraFrame?.recycle()
    }

    @Test fun realCameraFrameRunsPointPromptedSam2() {
        org.junit.Assume.assumeTrue("Requires a backend with real SAM2 weights",
            InstrumentationRegistry.getArguments().getString("realVision") == "1")
        requireCameraPermission()
        compose.onNodeWithText("立即体验").performClick()
        var bitmap: Bitmap? = null
        compose.waitUntil(timeoutMillis = 25_000) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                bitmap = preview(compose.activity.window.decorView)?.let { captureStreamingCameraFrame(it) }
            }
            bitmap != null
        }
        val bytes = ByteArrayOutputStream().also { bitmap!!.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        bitmap?.recycle()
        val started = request("/v1/tracking/sam2/start", JSONObject().put("pipeline", "sam2")
            .put("device_name", "真机相机分割验收").put("control", "画面中心点指定区域"))
        val latch = CountDownLatch(1)
        var result: JSONObject? = null
        var failure: Throwable? = null
        val start = System.currentTimeMillis()
        val ws = client.newWebSocket(Request.Builder().url("ws://127.0.0.1:8000/ws/tracking/${started.getString("session_id")}").build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "relocalize").put("hint_norm_x", 0.5).put("hint_norm_y", 0.5).toString())
                webSocket.send(JSONObject().put("type", "frame").put("frame_id", 1)
                    .put("image_b64", Base64.encodeToString(bytes, Base64.NO_WRAP)).toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                val obj = JSONObject(text)
                if (obj.optString("type") == "tracking_result") { result = obj; latch.countDown() }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { failure = t; latch.countDown() }
        })
        try {
            assertTrue("Real SAM2 response timed out", latch.await(120, TimeUnit.SECONDS))
            assertNull(failure)
            val response = result!!
            File(compose.activity.getExternalFilesDir(null), "acceptance-inference.json").writeText(
                response.put("phone_round_trip_ms", System.currentTimeMillis() - start).toString(2))
            assertEquals("", response.optString("error_code"))
            assertEquals("user_tap", response.getString("grounding_source"))
            assertTrue(response.getDouble("confidence") > 0.0)
            assertTrue(response.getJSONArray("polygon_norm").length() >= 3)
        } finally { ws.close(1000, "real vision acceptance complete") }
    }
}
