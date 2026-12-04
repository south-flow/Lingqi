package com.zero.profile001

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.zero.profile001.data.LocalAppStore
import com.zero.profile001.feature.social.HistoryScreen
import com.zero.profile001.tech.*
import com.zero.profile001.ui.theme.Profile001Theme
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class HistorySupplementDeviceTest {

    @Test fun saveAndRestoreRealMeshWithCaptureMode() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val mesh = JSONObject(File(context.getExternalFilesDir(null), "history-fixture-mesh.json").readText())
        val photo = File(context.getExternalFilesDir(null), "history-fixture.jpg").readBytes()
        val frame = "data:image/jpeg;base64," + android.util.Base64.encodeToString(photo, android.util.Base64.NO_WRAP)
        val result = TechRouteService(OkHttpClient()).buildModelingResult(
            StructuredManualKnowledge("验收：实拍盒子", emptyList()),
            JSONObject().put("geometry_source", "colmap_dense_mesh").put("reconstruction_id", "history-acceptance"), emptyList(), mesh)
        val id = ModelArchives.save(context, result, listOf(frame), "turntable")
        val restored = ModelArchives.load(context, id)!!
        assertEquals(result.meshAsset!!.faces.size, restored.result.meshAsset!!.faces.size)
        assertTrue(restored.result.meshAsset!!.faces.size > 100)
        assertEquals(frame, restored.frames.single())
        assertEquals("turntable", restored.captureMode)
        LocalAppStore(context).prependHistory(LocalAppStore.HistoryRecord("验收：转台实拍盒子", "验收记录", "实际模型与转台拍摄模式恢复测试", id))
        Thread.sleep(2000) // Allow SharedPreferences.apply to reach disk before instrumentation exits.
    }
}
