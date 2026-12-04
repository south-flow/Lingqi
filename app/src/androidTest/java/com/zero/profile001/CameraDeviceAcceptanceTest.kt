package com.zero.profile001

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.camera.view.PreviewView
import androidx.test.platform.app.InstrumentationRegistry
import com.zero.profile001.ui.theme.Profile001Theme
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Real production camera component, without accessibility/UI-automation services. */
class CameraDeviceAcceptanceTest {
    private fun preview(view: View): PreviewView? {
        if (view is PreviewView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) preview(view.getChildAt(i))?.let { return it }
        return null
    }

    @Test(timeout = 150_000) fun actualCameraComponentAndSam2RoundTrip() {
        org.junit.Assume.assumeTrue("Requires real SAM2 weights", InstrumentationRegistry.getArguments().getString("realVision") == "1")
        cameraRoundTrip(false)
    }

    @Test(timeout = 60_000) fun threeDCameraComponentCapturesNonBlackFrame() {
        org.junit.Assume.assumeTrue("Requires phone pointed at a lit device", InstrumentationRegistry.getArguments().getString("modelingCamera") == "1")
        cameraRoundTrip(true)
    }

    private fun cameraRoundTrip(modeling: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertEquals("请先在手机正常权限框中允许相机", PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.CAMERA))
        fun phase(value: String) = instrumentation.sendStatus(2, Bundle().apply { putString("phase", value) })
        val activityRef = AtomicReference<MainActivity?>()
        val launched = CountDownLatch(1)
        val app = context.applicationContext as Application
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (activity is MainActivity) { activityRef.set(activity); launched.countDown() }
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        }
        app.registerActivityLifecycleCallbacks(callbacks)
        try {
            phase("launching_activity")
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            assertTrue("Activity did not resume", launched.await(20, TimeUnit.SECONDS))
            val activity = activityRef.get()!!
            phase("opening_production_camera_component")
            instrumentation.runOnMainSync {
                activity.setContent { Profile001Theme {
                    if (modeling) ModelingCameraPreview(modifier = Modifier.fillMaxSize()) else RealtimeModeScreen(onBack = {})
                } }
            }
            val frame = AtomicReference<Bitmap?>()
            val deadline = System.currentTimeMillis() + 25_000
            while (frame.get() == null && System.currentTimeMillis() < deadline) {
                instrumentation.runOnMainSync { frame.set(preview(activity.window.decorView)?.let { captureStreamingCameraFrame(it) }) }
                if (frame.get() == null) Thread.sleep(100)
            }
            val bitmap = frame.get()
            assertNotNull("No streaming, non-black camera frame; point the phone at a lit device", bitmap)
            val output = activity.getExternalFilesDir(null)!!
            File(output, "acceptance-camera-frame.jpg").outputStream().use { bitmap!!.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            val encoded = ByteArrayOutputStream().also { bitmap!!.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
            bitmap!!.recycle()
            phase("camera_frame_captured")
            if (modeling) return
            val client = OkHttpClient.Builder().readTimeout(120, TimeUnit.SECONDS).build()
            val payload = JSONObject().put("pipeline", "sam2").put("device_name", "真机相机组件验收").put("control", "画面中心点指定区域")
            val started = client.newCall(Request.Builder().url("http://127.0.0.1:8000/v1/tracking/sam2/start")
                .post(payload.toString().toRequestBody("application/json".toMediaType())).build()).execute().use {
                assertTrue("Start tracking HTTP ${it.code}", it.isSuccessful)
                JSONObject(it.body!!.string()).getJSONObject("data")
            }
            val done = CountDownLatch(1)
            val result = AtomicReference<JSONObject?>()
            val failure = AtomicReference<Throwable?>()
            val start = System.currentTimeMillis()
            val ws = client.newWebSocket(Request.Builder().url("ws://127.0.0.1:8000/ws/tracking/${started.getString("session_id")}").build(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send(JSONObject().put("type", "relocalize").put("hint_norm_x", 0.5).put("hint_norm_y", 0.5).toString())
                    webSocket.send(JSONObject().put("type", "frame").put("frame_id", 1).put("image_b64", Base64.encodeToString(encoded, Base64.NO_WRAP)).toString())
                }
                override fun onMessage(webSocket: WebSocket, text: String) {
                    val obj = JSONObject(text)
                    if (obj.optString("type") == "tracking_result") { result.set(obj); done.countDown() }
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { failure.set(t); done.countDown() }
            })
            try {
                assertTrue("SAM2 timed out", done.await(100, TimeUnit.SECONDS))
                assertNull(failure.get())
                val response = result.get()!!
                File(output, "acceptance-inference.json").writeText(response.put("phone_round_trip_ms", System.currentTimeMillis() - start).toString(2))
                assertEquals("", response.optString("error_code"))
                assertEquals("user_tap", response.getString("grounding_source"))
                assertTrue(response.getDouble("confidence") > 0.0)
                assertTrue(response.getJSONArray("polygon_norm").length() >= 3)
                phase("real_sam2_round_trip_passed")
            } finally { ws.close(1000, "acceptance complete") }
        } finally {
            app.unregisterActivityLifecycleCallbacks(callbacks)
            activityRef.get()?.let { activity -> instrumentation.runOnMainSync { activity.finish() } }
        }
    }
}
