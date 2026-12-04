package com.zero.profile001

import android.graphics.*
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.zero.profile001.tech.*
import kotlinx.coroutines.runBlocking
import okhttp3.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class LiveAppFlowTest {
    @Test fun imageManualAndQuestion() = runBlocking {
        val ins = InstrumentationRegistry.getInstrumentation()
        val context = ins.targetContext
        val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).build()
        val wifi = "http://172.27.157.26:8001"
        val reachable = runCatching { client.newCall(Request.Builder().url("$wifi/health").build()).execute().use { it.isSuccessful } }.getOrDefault(false)
        val base = if (reachable) wifi else "http://127.0.0.1:8001"
        ins.sendStatus(2, android.os.Bundle().apply { putString("network", if (reachable) "WIFI_PASS" else "WIFI_FAILED_USB_FALLBACK") })
        TechRouteConfig.setCustomBaseUrl(context, base)
        val image = Bitmap.createBitmap(1000, 500, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image); canvas.drawColor(Color.WHITE)
        val paint = Paint().apply { color = Color.BLACK; textSize = 36f; isAntiAlias = true }
        listOf("TEST DEVICE MANUAL", "Press POWER to start the device.", "Press TIMER to set the timer.", "Unplug before cleaning.").forEachIndexed { i, line -> canvas.drawText(line, 40f, 80f + i * 90f, paint) }
        val file = File(context.cacheDir, "live-manual.png")
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }; image.recycle()
        try {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val service = TechRouteService(client)
            val knowledge = service.buildStructuredKnowledgeFromManual(context, uri)
            assertNotNull("Image manual not parsed", knowledge)
            assertTrue("No controls extracted", knowledge!!.controls.isNotEmpty())
            val answer = service.ragAnswer("How do I start the device?", TechRouteKnowledgeStore.latestManualId)
            assertFalse("No answer", answer.isNullOrBlank())
            assertTrue("Missing power instruction: $answer", answer!!.contains("POWER", true) || answer.contains("电源"))
            ins.sendStatus(2, android.os.Bundle().apply { putString("manual", "IMAGE_IMPORT_AND_QA_PASS") })
        } finally { file.delete() }
    }
}
