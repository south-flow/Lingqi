package com.zero.profile001

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.test.platform.app.InstrumentationRegistry
import com.zero.profile001.tech.StructuredManualKnowledge
import com.zero.profile001.tech.TechRouteService
import com.zero.profile001.ui.theme.Profile001Theme
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Fetch an actual server reconstruction and exercise the production Android renderer. */
class DenseModelDeviceTest {
    @Test(timeout = 120_000) fun realSurfaceLoadsAndRenders() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val id = InstrumentationRegistry.getArguments().getString("reconstructionId")
        org.junit.Assume.assumeTrue("Requires a completed real reconstruction", !id.isNullOrBlank())
        val client = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
        val result = client.newCall(Request.Builder().url("http://127.0.0.1:8000/v2/reconstruction/jobs/$id").build()).execute().use {
            assertTrue("Reconstruction HTTP ${it.code}", it.isSuccessful)
            JSONObject(it.body!!.string()).getJSONObject("data").getJSONObject("result")
        }
        val parsed = TechRouteService(client).buildModelingResult(
            StructuredManualKnowledge("实拍盒子", emptyList()), result, emptyList(), result.getJSONObject("mesh_data"))
        assertFalse("Real mesh must not be classified as a template", parsed.isTemplatePreview)
        if (result.optJSONObject("quality")?.optBoolean("planar_interpolation") == true) {
            assertTrue(parsed.meshAsset!!.faces.size >= 4)
            assertEquals(parsed.meshAsset.faces.size, parsed.meshAsset.textures!!.size)
            assertTrue(parsed.pointSummaryText.contains("平面内部插值"))
        } else {
            assertTrue(parsed.meshAsset!!.faces.size > 100)
            assertTrue(parsed.pointSummaryText.contains("实测表面"))
        }
        val context = instrumentation.targetContext
        // Optional full-capture fixture makes the verified result available in
        // normal app history, including the original images for supplementation.
        InstrumentationRegistry.getArguments().getString("archiveFramesFile")?.let { name ->
            require(name == File(name).name)
            val frames=File(context.getExternalFilesDir(null),name).bufferedReader().use {
                com.google.gson.Gson().fromJson(it,Array<String>::class.java).toList()
            }
            val archiveId=ModelArchives.save(context,parsed,frames,"turntable")
            com.zero.profile001.data.LocalAppStore(context).prependHistory(
                com.zero.profile001.data.LocalAppStore.HistoryRecord("清晰度优化：转台盒子","刚刚","实际模型与完整原照片",archiveId))
        }
        val app = context.applicationContext as Application
        val activityRef = AtomicReference<MainActivity?>()
        val launched = CountDownLatch(1)
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { if (a is MainActivity) { activityRef.set(a); launched.countDown() } }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        }
        app.registerActivityLifecycleCallbacks(callbacks)
        try {
            instrumentation.sendStatus(2, Bundle().apply { putString("phase", "opening_real_surface") })
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            assertTrue("Activity did not resume", launched.await(25, TimeUnit.SECONDS))
            val activity = activityRef.get()!!
            for ((index, mode) in listOf(RenderMode3D.Solid, RenderMode3D.PointCloud).withIndex()) {
                instrumentation.runOnMainSync { activity.setContent { Profile001Theme {
                    Interactive3DModelCanvas(parsed.meshAsset, emptyList(), 0, mode, 90f, 22f, 1.4f,
                        { _, _ -> }, {}, {}, Modifier.fillMaxSize())
                } } }
                Thread.sleep(2500)
                val copied = CountDownLatch(1)
                val pixels = AtomicReference<Bitmap?>()
                val outcome = AtomicReference<Int>()
                instrumentation.runOnMainSync {
                    val bitmap = Bitmap.createBitmap(activity.window.decorView.width, activity.window.decorView.height, Bitmap.Config.ARGB_8888)
                    pixels.set(bitmap)
                    PixelCopy.request(activity.window, bitmap, { outcome.set(it); copied.countDown() }, Handler(Looper.getMainLooper()))
                }
                assertTrue("Renderer screenshot timed out", copied.await(10, TimeUnit.SECONDS))
                assertEquals(PixelCopy.SUCCESS, outcome.get())
                val bitmap = pixels.get()!!
                val colors = mutableSetOf<Int>()
                for (y in bitmap.height/4 until bitmap.height*3/4 step 8)
                    for (x in bitmap.width/4 until bitmap.width*3/4 step 8) colors.add(bitmap.getPixel(x,y))
                assertTrue("Rendered frame is empty", colors.size > 20)
                File(context.getExternalFilesDir(null), "surface-device-$index.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
                bitmap.recycle()
            }
            File(context.getExternalFilesDir(null), "surface-device-result.json").writeText(JSONObject()
                .put("task_id", id).put("faces", parsed.meshAsset!!.faces.size)
                .put("vertices", parsed.meshAsset!!.pointCloud.size).put("template", false)
                .put("modes_verified", "solid,point_cloud").toString(2))
        } finally {
            app.unregisterActivityLifecycleCallbacks(callbacks)
            activityRef.get()?.let { instrumentation.runOnMainSync { it.finish() } }
        }
    }
}
