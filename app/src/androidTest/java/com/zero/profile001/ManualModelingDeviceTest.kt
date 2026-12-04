package com.zero.profile001

import android.graphics.Bitmap
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.zero.profile001.tech.TechRouteService
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

/** Actual Android file preprocessing and production service calls over USB. */
class ManualModelingDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val service = TechRouteService(OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build())
    private fun uri(file: File) = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)

    @Test fun textPdfImportsThroughProductionAdapter() = runBlocking {
        PDFBoxResourceLoader.init(context)
        val file = File(context.cacheDir, "acceptance-text-manual.pdf")
        PDDocument().use { doc ->
            val page = PDPage(); doc.addPage(page)
            PDPageContentStream(doc, page).use { stream ->
                stream.beginText(); stream.setFont(PDType1Font.HELVETICA, 14f)
                stream.newLineAtOffset(40f, 700f)
                stream.showText("Press POWER to start the device. Unplug the device before cleaning.")
                stream.endText()
            }
            doc.save(file)
        }
        try {
            val result = service.buildStructuredKnowledgeFromManual(context, uri(file))
            assertNotNull("PDF import returned no knowledge", result)
            assertTrue(result!!.controls.any { it.steps.any { step -> step.contains("POWER") } })
        } finally { file.delete() }
    }

    @Test fun imageImportReportsMissingVisualModel() = runBlocking {
        val file = File(context.cacheDir, "acceptance-image-manual.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        try {
            try {
                service.buildStructuredKnowledgeFromManual(context, uri(file))
                fail("Expected a missing visual model error in this test environment")
            } catch (expected: IllegalStateException) {
                assertTrue(expected.message.orEmpty(), expected.message.orEmpty().contains("视觉模型"))
            }
        } finally { file.delete() }
    }

    @Test fun reconstructionReportsInsufficientPhotos() = runBlocking {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        bitmap.recycle()
        val frame = "data:image/png;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        try {
            service.runThreeDModelingPipeline(null, listOf(frame))
            fail("A single photograph must not become a real 3D model")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty(), expected.message.orEmpty().contains("4 张"))
        }
    }
}
