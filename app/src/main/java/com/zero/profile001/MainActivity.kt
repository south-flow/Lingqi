package com.zero.profile001

import com.zero.profile001.ui.theme.LingqiColors

/** 应用主入口：负责全局导航、统一 API 调用封装与跨模块状态衔接。 */

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Movie
import android.graphics.SurfaceTexture
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.util.Base64
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import android.graphics.Canvas as AndroidCanvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview as CameraPreviewUseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Scaffold
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.max
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.LifecycleOwner
import com.zero.profile001.ui.theme.Profile001Theme
import com.zero.profile001.feature.social.CommunityPost
import com.zero.profile001.feature.social.CommunityPostDetailScreen
import com.zero.profile001.feature.social.CommunityScreen
import com.zero.profile001.feature.social.HistoryScreen
import com.zero.profile001.feature.social.LoginScreen
import com.zero.profile001.feature.social.MyDevice
import com.zero.profile001.feature.social.MyDevicesScreen
import com.zero.profile001.feature.social.ProfileScreen
import com.zero.profile001.feature.social.createImportedDevice
import com.zero.profile001.tech.RealtimeTrackingSession
import com.zero.profile001.tech.RealtimeGuideStartResult
import com.zero.profile001.tech.StructuredControl
import com.zero.profile001.tech.StructuredManualKnowledge
import com.zero.profile001.tech.TechRouteConfig
import com.zero.profile001.tech.AccountSession
import com.zero.profile001.tech.AccountApi
import com.zero.profile001.tech.TechRouteKnowledgeStore
import com.zero.profile001.tech.TechRouteService
import com.zero.profile001.tech.ThreeDModelingResult
import com.zero.profile001.tech.TrackingFrameResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import com.zero.profile001.data.LocalAppStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TechRouteConfig.init(this)
        enableEdgeToEdge()
        setContent {
            Profile001Theme {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF022C22)) {
                    
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun ThreeDImportRoot() {
    
    AppRoot()
}

enum class AppScreen {
    Home,
    Scan,
    ThreeDScan,
    Manual,
    Realtime,
    Community,
    CommunityDetail,
    Messages,
    Profile,
    Login,
    MyDevices,
    History
}

private val AppScreenSaver = listSaver<AppScreen, Int>(
    save = { listOf(it.ordinal) },
    restore = { AppScreen.entries[it[0]] }
)


@Composable
fun AppRoot() {
    val context = LocalContext.current
    val store = remember(context, AccountSession.current?.id) { LocalAppStore(context) }
    val sessionScope = rememberCoroutineScope()
    var currentScreen by rememberSaveable(stateSaver = AppScreenSaver) {
        mutableStateOf(AppScreen.Login)
    }
    var selectedCommunityPost by remember { mutableStateOf<CommunityPost?>(null) }
    var scanBackTarget by rememberSaveable(stateSaver = AppScreenSaver) {
        mutableStateOf(AppScreen.Manual)
    }
    var myDevices by remember(store) { mutableStateOf(store.getDevices()) }
    val isLoggedIn = AccountSession.isActive
    var openLoadedManual by remember { mutableStateOf(false) }

    // Gate the entire navigation tree, including restored routes, until entry completes.
    if (!isLoggedIn || currentScreen == AppScreen.Login) {
        Scaffold(containerColor = LingqiColors.Background) { padding ->
            Box(Modifier.padding(padding)) {
                LoginScreen(
                    onBack = {
                        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                            .filterIsInstance<Activity>().firstOrNull()?.finish()
                    },
                    onLoginSuccess = {
                        currentScreen = AppScreen.Home
                    }
                )
            }
        }
        return
    }

    LaunchedEffect(AccountSession.current) {
        AccountSession.current?.let {
            delay(((it.expiresAt - System.currentTimeMillis() / 1000) * 1000).coerceAtLeast(0))
            AccountSession.clear()
        }
    }

    LaunchedEffect(store) {
        if (TechRouteKnowledgeStore.latestKnowledge == null) {
            store.getLatestDeviceKnowledge()?.let {
                TechRouteKnowledgeStore.latestKnowledge = it.knowledge
                TechRouteKnowledgeStore.latestManualId = it.manualId
            }
        }
    }

    fun upsertDeviceNameIfNeeded(deviceName: String, manualUri: String? = null, manualFileName: String? = null): Boolean {
        val normalizedName = deviceName.trim()
        if (normalizedName.isBlank()) return false
        val device = createImportedDevice(
            name = normalizedName,
            manualUri = manualUri,
            manualFileName = manualFileName
        )
        store.upsertDevice(device)
        myDevices = store.getDevices()
        return true
    }

    Scaffold(
        containerColor = LingqiColors.Soft,
        bottomBar = {
            if (currentScreen != AppScreen.Realtime) {
                BottomNavigationBar(
                    currentScreen = currentScreen,
                    onNavigate = { currentScreen = it }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentScreen) {
                AppScreen.Home -> HomeScreen(
                    onEnterManual = {
                        openLoadedManual = false
                        currentScreen = AppScreen.Manual
                    },
                    onEnterRealtime = {
                        scanBackTarget = AppScreen.Home
                        currentScreen = AppScreen.Realtime
                    },
                    onEnter3D = {
                        scanBackTarget = AppScreen.Home
                        currentScreen = AppScreen.ThreeDScan
                    },
                    onEnterCommunity = { currentScreen = AppScreen.Community },
                    onEnterProfile = { currentScreen = AppScreen.Profile },
                    onEnterHistory = { currentScreen = AppScreen.History }
                )

                AppScreen.Scan -> ScanScreen(
                    onBackToManual = { currentScreen = scanBackTarget },
                    onManualMatched = { knowledge ->
                        upsertDeviceNameIfNeeded(knowledge.deviceName)
                        openLoadedManual = true
                        currentScreen = AppScreen.Manual
                    }
                )

                AppScreen.ThreeDScan -> ThreeDScanScreen(
                    onBack = { currentScreen = scanBackTarget }
                )

                AppScreen.Manual -> ManualScreen(
                    onBack = { currentScreen = AppScreen.Home },
                    startInResultMode = false,
                    openLoadedManual = openLoadedManual,
                    onOpenScan = {
                        scanBackTarget = AppScreen.Manual
                        currentScreen = AppScreen.Scan
                    },
                    onImportDetectedDevice = { deviceName, manualUri, manualFileName ->
                        upsertDeviceNameIfNeeded(deviceName, manualUri?.toString(), manualFileName)
                    }
                )
                AppScreen.Realtime -> RealtimeModeScreen(
                    onBack = { currentScreen = AppScreen.Home }
                )

                AppScreen.Community -> CommunityScreen(
                    onBack = { currentScreen = AppScreen.Home },
                    isLoggedIn = isLoggedIn,
                    onLoginRequired = { currentScreen = AppScreen.Login },
                    onPostClick = { post ->
                        selectedCommunityPost = post
                        currentScreen = AppScreen.CommunityDetail
                    }
                )

                AppScreen.CommunityDetail -> {
                    val post = selectedCommunityPost
                    if (post != null) {
                        CommunityPostDetailScreen(
                            post = post,
                            onBack = {
                                currentScreen = AppScreen.Community
                            }
                        )
                    } else {
                        CommunityScreen(
                            onBack = { currentScreen = AppScreen.Home },
                            isLoggedIn = isLoggedIn,
                            onLoginRequired = { currentScreen = AppScreen.Login },
                            onPostClick = { clicked ->
                                selectedCommunityPost = clicked
                                currentScreen = AppScreen.CommunityDetail
                            }
                        )
                    }
                }

                AppScreen.Messages -> MessagesScreen(
                    onBack = { currentScreen = AppScreen.Home },
                    isLoggedIn = isLoggedIn,
                    onLoginRequired = { currentScreen = AppScreen.Login }
                )

                AppScreen.Profile -> ProfileScreen(
                    onExitSession = {
                        val account = AccountSession.current
                        AccountSession.clear()
                        if (account != null) sessionScope.launch {
                            withContext(Dispatchers.IO) { runCatching { AccountApi.logout(account) } }
                        }
                        currentScreen = AppScreen.Login
                        selectedCommunityPost = null
                    },
                    onBack = { currentScreen = AppScreen.Home },
                    onMyDevicesClick = { currentScreen = AppScreen.MyDevices },
                    onHistoryClick = { currentScreen = AppScreen.History },
                    myDeviceCount = myDevices.size,
                    isLoggedIn = isLoggedIn,
                    onLoginRequired = { currentScreen = AppScreen.Login }
                )

                AppScreen.Login -> LoginScreen(
                    onBack = { currentScreen = AppScreen.Home },
                    onLoginSuccess = {
                        currentScreen = AppScreen.Home
                    }
                )

                AppScreen.MyDevices -> MyDevicesScreen(
                    onBack = { currentScreen = AppScreen.Profile },
                    devices = myDevices,
                    onOpenManualKnowledge = { device ->
                        store.getDeviceKnowledge(device.name)?.let {
                            TechRouteKnowledgeStore.latestKnowledge = it.knowledge
                            TechRouteKnowledgeStore.latestManualId = it.manualId
                            openLoadedManual = true
                            currentScreen = AppScreen.Manual
                        }
                    }
                )

                AppScreen.History -> HistoryScreen(
                    onBack = { currentScreen = AppScreen.Home },
                    isLoggedIn = isLoggedIn,
                    onLoginRequired = { currentScreen = AppScreen.Login }
                )
            }
        }
    }
}

val manualApiClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()
}

// 恢复手册解析链路的模型与 key 配置，便于按环境切换。
private const val MANUAL_CHAT_COMPLETIONS_PATH = "/v1/andesvl/chat/completions"
private const val MANUAL_REGION_QA_PATH = "/v2/qa/region"
private const val MANUAL_AI_MODEL = "andesvl-2.0-pro"
private const val MAX_PDF_TEXT_CHARS = 12000
private val MANUAL_API_KEY: String
    get() = TechRouteConfig.getCustomApiKey()
@Volatile
var manualApiLastError: String? = null

private fun buildManualApiUrl(path: String): String {
    return TechRouteConfig.HTTP_BASE_URL.trimEnd('/') + path
}

private fun unwrapApiSuccessData(obj: JSONObject): JSONObject? {
    if (!obj.has("success")) return obj
    if (!obj.optBoolean("success", false)) {
        val err = obj.optJSONObject("error")
        val msg = err?.optString("message").orEmpty()
        val code = err?.optString("code").orEmpty()
        manualApiLastError = listOf(code, msg).filter { it.isNotBlank() }.joinToString(" - ").ifBlank {
            "接口返回 success=false"
        }
        return null
    }
    val data = obj.opt("data")
    return if (data is JSONObject) data else null
}

private fun extractJsonObject(raw: String): String? {
    val text = raw.trim()
    if (text.isBlank()) return null
    if (text.startsWith("{") && text.endsWith("}")) return text
    val fencedStart = text.indexOf("```")
    if (fencedStart >= 0) {
        val contentStart = text.indexOf('\n', fencedStart).takeIf { it >= 0 }?.plus(1) ?: -1
        val fencedEnd = text.indexOf("```", startIndex = contentStart.coerceAtLeast(0))
        if (contentStart > 0 && fencedEnd > contentStart) {
            val fencedBody = text.substring(contentStart, fencedEnd).trim()
            if (fencedBody.startsWith("{") && fencedBody.endsWith("}")) return fencedBody
        }
    }
    val firstBrace = text.indexOf('{')
    val lastBrace = text.lastIndexOf('}')
    if (firstBrace >= 0 && lastBrace > firstBrace) {
        return text.substring(firstBrace, lastBrace + 1)
    }
    return null
}

private fun bitmapToBase64Png(bitmap: Bitmap): String {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

private fun readUriAsDataUrl(context: android.content.Context, uri: Uri, mimeType: String): String? {
    return runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use(InputStream::readBytes) ?: return null
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        "data:$mimeType;base64,$base64"
    }.getOrNull()
}

private fun extractPdfText(context: android.content.Context, uri: Uri, maxChars: Int = MAX_PDF_TEXT_CHARS): String? {
    return runCatching {
        PDFBoxResourceLoader.init(context.applicationContext)
        context.contentResolver.openInputStream(uri)?.use { input ->
            PDDocument.load(input).use { document ->
                val text = PDFTextStripper().getText(document)
                    .replace("\u0000", "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (text.isBlank()) return null
                text.take(maxChars)
            }
        }
    }.onFailure { e ->
        Log.e("ManualAPI", "pdf extract failed", e)
    }.getOrNull()
}

private fun callApiFastChatCompletion(messages: JSONArray): String? {
    manualApiLastError = null
    return runCatching {
        val payload = JSONObject().apply {
            put("model", MANUAL_AI_MODEL)
            put("temperature", 0.2)
            put("messages", messages)
        }
        val request = Request.Builder()
            .url(buildManualApiUrl(MANUAL_CHAT_COMPLETIONS_PATH))
            .addHeader("Content-Type", "application/json")
            .apply {
                if (MANUAL_API_KEY.isNotBlank()) {
                    addHeader("Authorization", "Bearer $MANUAL_API_KEY")
                }
            }
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
            .build()
        manualApiClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errorBody = resp.body?.string().orEmpty()
                val errorMsg = runCatching {
                    JSONObject(errorBody).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                manualApiLastError = "HTTP ${resp.code}" + if (errorMsg.isNotBlank()) " - $errorMsg" else ""
                Log.e("ManualAPI", "apiFast failed: ${manualApiLastError ?: resp.code}")
                return null
            }
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) {
                manualApiLastError = "接口返回空内容"
                return null
            }
            val obj = unwrapApiSuccessData(JSONObject(raw)) ?: return null
            val choices = obj.optJSONArray("choices") ?: run {
                manualApiLastError = "响应缺少 choices"
                return null
            }
            val first = choices.optJSONObject(0) ?: run {
                manualApiLastError = "响应 choices 为空"
                return null
            }
            val message = first.optJSONObject("message") ?: run {
                manualApiLastError = "响应缺少 message"
                return null
            }
            when (val content = message.opt("content")) {
                is String -> content
                is JSONArray -> {
                    val joined = buildString {
                        for (i in 0 until content.length()) {
                            val block = content.optJSONObject(i) ?: continue
                            val text = block.optString("text")
                            if (text.isNotBlank()) append(text).append('\n')
                        }
                    }.trim()
                    joined.ifBlank {
                        manualApiLastError = "模型返回空文本"
                        null
                    }
                }
                else -> {
                    manualApiLastError = "返回 content 格式不支持"
                    null
                }
            }
        }
    }.onFailure { e ->
        manualApiLastError = e.message ?: e.javaClass.simpleName
        Log.e("ManualAPI", "chat completion failed", e)
    }.getOrNull()
}

fun queryDisplayName(context: android.content.Context, uri: Uri): String {
    var cursor: Cursor? = null
    return try {
        cursor = context.contentResolver.query(uri, null, null, null, null)
        if (cursor != null && cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) cursor.getString(index) else "manual_file_${System.currentTimeMillis()}"
        } else {
            "manual_file_${System.currentTimeMillis()}"
        }
    } catch (_: Exception) {
        "manual_file_${System.currentTimeMillis()}"
    } finally {
        cursor?.close()
    }
}

private fun guessMimeType(context: android.content.Context, uri: Uri): String {
    return context.contentResolver.getType(uri)
        ?: when {
            queryDisplayName(context, uri).lowercase().endsWith(".pdf") -> "application/pdf"
            queryDisplayName(context, uri).lowercase().endsWith(".png") -> "image/png"
            else -> "application/octet-stream"
        }
}

data class ManualApiAnalyzeResult(
    val deviceName: String,
    val functions: List<String>,
    val functionDetails: Map<String, List<String>>
)

suspend fun analyzeManualByApi(
    context: android.content.Context,
    uris: List<Uri>
): ManualApiAnalyzeResult? {
    val userContent = JSONArray().apply {
        put(
            JSONObject().apply {
                put("type", "text")
                put(
                    "text",
                    "请逐页解析说明书并只返回 JSON。格式必须是：{\"device_name\":\"设备名\",\"controls\":[{\"module\":\"功能模块\",\"control\":\"控件名称\",\"steps\":[\"步骤1\",\"步骤2\"],\"description\":\"功能描述\",\"spatial_description\":\"空间语义描述\",\"anchor_ref\":\"anchor_1\"}]}。最多返回 20 个控件。"
                )
            }
        )
    }

    uris.forEach { uri ->
        val mime = guessMimeType(context, uri)
        val displayName = queryDisplayName(context, uri)
        if (mime.startsWith("image/")) {
            val dataUrl = readUriAsDataUrl(context, uri, mime)
            if (dataUrl != null) {
                userContent.put(
                    JSONObject().apply {
                        put("type", "image_url")
                        put(
                            "image_url",
                            JSONObject().apply {
                                put("url", dataUrl)
                            }
                        )
                    }
                )
            }
        } else {
            if (mime == "application/pdf" || displayName.lowercase().endsWith(".pdf")) {
                val pdfText = extractPdfText(context, uri)
                if (!pdfText.isNullOrBlank()) {
                    userContent.put(
                        JSONObject().apply {
                            put("type", "text")
                            put(
                                "text",
                                "以下是 PDF《$displayName》提取文本（已截断）：\n$pdfText"
                            )
                        }
                    )
                } else {
                    userContent.put(
                        JSONObject().apply {
                            put("type", "text")
                            put("text", "PDF《$displayName》本地提取文本失败，请根据其它可读内容尽量总结。")
                        }
                    )
                }
            } else {
                userContent.put(
                    JSONObject().apply {
                        put("type", "text")
                        put("text", "附加文件：$displayName（$mime）。如无法直接读取该格式，请根据可读内容尽量总结。")
                    }
                )
            }
        }
    }

    val messages = JSONArray().apply {
        put(
            JSONObject().apply {
                put("role", "system")
                put("content", "你是产品说明书解析助手。必须输出可解析 JSON，不要输出多余说明。")
            }
        )
        put(
            JSONObject().apply {
                put("role", "user")
                put("content", userContent)
            }
        )
    }
    val raw = callApiFastChatCompletion(messages) ?: return null
    return runCatching { parseAnalyzeResponse(raw) }
        .onFailure { e -> manualApiLastError = "解析 JSON 失败：${e.message ?: e.javaClass.simpleName}" }
        .getOrNull()
}

private fun parseAnalyzeResponse(raw: String): ManualApiAnalyzeResult? {
    if (raw.isBlank()) return null
    val jsonText = extractJsonObject(raw) ?: return null
    val obj = JSONObject(jsonText)
    val deviceName = obj.optString("device_name")
        .ifBlank { obj.optString("device") }
        .ifBlank { obj.optString("product_name") }
        .ifBlank { "未知设备" }
    val cards: JSONArray = obj.optJSONArray("controls")
        ?: obj.optJSONArray("functions")
        ?: obj.optJSONArray("cards")
        ?: JSONArray()
    val titles = mutableListOf<String>()
    val details = linkedMapOf<String, List<String>>()
    for (i in 0 until cards.length()) {
        val item = cards.opt(i)
        when (item) {
            is JSONObject -> {
                val module = item.optString("module")
                val control = item.optString("control")
                val title = "${module.ifBlank { "通用模块" }} · ${
                    control.ifBlank {
                        item.optString("title")
                            .ifBlank { item.optString("name") }
                            .ifBlank { item.optString("function") }
                    }
                }".trim()
                if (title.isBlank()) continue
                titles += title
                val detailArray = item.optJSONArray("details")
                    ?: item.optJSONArray("steps")
                    ?: JSONArray()
                val lines = mutableListOf<String>()
                for (j in 0 until detailArray.length()) {
                    val v = detailArray.optString(j)
                    if (v.isNotBlank()) lines += v
                }
                item.optString("description").takeIf { it.isNotBlank() }?.let { lines += "说明：$it" }
                item.optString("spatial_description").takeIf { it.isNotBlank() }?.let { lines += "空间：$it" }
                item.optString("anchor_ref").takeIf { it.isNotBlank() }?.let { lines += "锚点：$it" }
                details[title] = lines
            }
            is String -> {
                if (item.isNotBlank()) {
                    titles += item
                    details[item] = emptyList()
                }
            }
        }
    }
    val finalTitles = if (titles.size > 5) selectImportantFunctions(titles, maxCount = 5) else titles
    val finalDetails = finalTitles.associateWith { details[it].orEmpty() }
    return ManualApiAnalyzeResult(deviceName, finalTitles, finalDetails)
}

suspend fun askManualAiByApi(
    question: String,
    currentFunctions: List<String>,
    deviceName: String
): String? {
    val functionsText = if (currentFunctions.isEmpty()) "暂无已识别功能" else currentFunctions.joinToString("、")
    val messages = JSONArray().apply {
        put(
            JSONObject().apply {
                put("role", "system")
                put("content", "你是产品使用说明助手，请用中文给出简洁、可执行的回答。")
            }
        )
        put(
            JSONObject().apply {
                put("role", "user")
                put(
                    "content",
                    "设备名：$deviceName\n已识别功能：$functionsText\n用户问题：$question\n请基于这些信息回答；若信息不足，请明确说明缺失点。"
                )
            }
        )
    }
    return callApiFastChatCompletion(messages)
}

suspend fun askManualAiByRegionApi(
    question: String,
    manualId: String,
    snapshot: Bitmap,
    bbox: org.json.JSONArray,
    ragContext: String?
): String? {
    manualApiLastError = null
    return runCatching {
        val payload = JSONObject().apply {
            put("manual_id", manualId)
            put("question", question)
            val cropped = cropBitmapByBbox(snapshot, bbox)
            put("region_image_b64", bitmapToBase64Png(cropped))
            put("image_b64", bitmapToBase64Png(snapshot))
            put("bbox", bbox)
            if (!ragContext.isNullOrBlank()) put("rag_context", ragContext)
            put("mllm", "andesvl")
            put("top_k", 5)
        }
        val request = Request.Builder()
            .url(buildManualApiUrl(MANUAL_REGION_QA_PATH))
            .addHeader("Content-Type", "application/json")
            .apply {
                if (MANUAL_API_KEY.isNotBlank()) {
                    addHeader("Authorization", "Bearer $MANUAL_API_KEY")
                }
            }
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
            .build()
        manualApiClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                manualApiLastError = "HTTP ${resp.code}"
                return null
            }
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) return null
            val obj = unwrapApiSuccessData(JSONObject(raw)) ?: return null
            val answer = obj.optString("answer")
            if (answer.isNotBlank()) answer else null
        }
    }.onFailure { e ->
        manualApiLastError = e.message ?: e.javaClass.simpleName
        Log.e("ManualAPI", "region qa failed", e)
    }.getOrNull()
}

private fun cropBitmapByBbox(snapshot: Bitmap, bbox: JSONArray): Bitmap {
    val left = bbox.optInt(0).coerceIn(0, snapshot.width - 1)
    val top = bbox.optInt(1).coerceIn(0, snapshot.height - 1)
    val right = bbox.optInt(2).coerceIn(left + 1, snapshot.width)
    val bottom = bbox.optInt(3).coerceIn(top + 1, snapshot.height)
    val w = (right - left).coerceAtLeast(1)
    val h = (bottom - top).coerceAtLeast(1)
    return Bitmap.createBitmap(snapshot, left, top, w, h)
}

fun buildRealtimeContextSummary(
    trackingStatus: String,
    currentControl: String?,
    knowledge: StructuredManualKnowledge?
): String {
    val controlText = currentControl ?: "未指定控件"
    val moduleHints = knowledge?.controls?.take(3)?.joinToString("；") {
        "${it.module}/${it.control}/${it.spatialDescription}"
    } ?: "暂无结构化控件信息"
    return "状态=$trackingStatus；当前控件=$controlText；先验=$moduleHints"
}

@Composable
fun BottomNavigationBar(currentScreen: AppScreen, onNavigate: (AppScreen) -> Unit) {
    val selected = when (currentScreen) {
        AppScreen.Community, AppScreen.CommunityDetail -> AppScreen.Community
        AppScreen.Messages -> AppScreen.Messages
        AppScreen.Profile, AppScreen.Login, AppScreen.MyDevices -> AppScreen.Profile
        else -> AppScreen.Home
    }
    androidx.compose.material3.NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
        listOf(
            Triple(AppScreen.Home, Icons.Default.Home, "首页"),
            Triple(AppScreen.Community, Icons.Default.People, "社区"),
            Triple(AppScreen.Messages, Icons.Default.Notifications, "消息"),
            Triple(AppScreen.Profile, Icons.Default.Person, "我的")
        ).forEach { (destination, icon, label) ->
            NavigationBarItem(
                selected = selected == destination, onClick = { onNavigate(destination) },
                icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(23.dp)) },
                label = { Text(label, fontSize = 12.sp, fontWeight = if (selected == destination) FontWeight.SemiBold else FontWeight.Normal) },
                colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                    selectedIconColor = com.zero.profile001.ui.theme.LingqiColors.Primary,
                    selectedTextColor = com.zero.profile001.ui.theme.LingqiColors.Primary,
                    indicatorColor = com.zero.profile001.ui.theme.LingqiColors.Soft,
                    unselectedIconColor = com.zero.profile001.ui.theme.LingqiColors.Muted,
                    unselectedTextColor = com.zero.profile001.ui.theme.LingqiColors.Muted
                )
            )
        }
    }
}

@Composable
fun ChatMessageBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 260.dp)
                .background(
                    color = if (message.fromUser) LingqiColors.Primary else LingqiColors.Background,
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (message.fromUser) 20.dp else 4.dp,
                        bottomEnd = if (message.fromUser) 4.dp else 20.dp
                    )
                )
                .padding(12.dp)
        ) {
            Text(
                text = message.content,
                fontSize = 14.sp,
                color = if (message.fromUser) Color.White else Color(0xFF1F1F1F),
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
fun MessagesScreen(
    isLoggedIn: Boolean = false,
    onLoginRequired: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    fun nowText(): String {
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        return fmt.format(Date())
    }

    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var canLoadMore by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf(store.getInbox()) }
    var showNewMessage by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(LingqiColors.Background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            com.zero.profile001.ui.util.PageBackHeader(onBack)
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(20.dp))
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(LingqiColors.Primary, LingqiColors.Deep)
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            if (!isLoggedIn) onLoginRequired() else showNewMessage = true
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .background(Color.White.copy(alpha = 0.18f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "新建消息",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "消息",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    IconButton(
                        onClick = {
                            if (refreshing) return@IconButton
                            refreshing = true
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .background(Color.White.copy(alpha = 0.18f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "刷新",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            
            if (refreshing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = LingqiColors.Primary,
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "刷新中…",
                        fontSize = 12.sp,
                        color = Color(0xFF6B7280)
                    )
                }
            }

            LaunchedEffect(refreshing) {
                if (!refreshing) return@LaunchedEffect
                kotlinx.coroutines.delay(450)
                items = store.getInbox()
                refreshing = false
                canLoadMore = false
            }

            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { msg ->
                    MessageCard(message = msg)
                }

                item {
                    if (loadingMore) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = LingqiColors.Primary,
                                strokeWidth = 2.dp
                            )
                        }
                    } else if (canLoadMore) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Button(
                                onClick = {
                                    loadingMore = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = LingqiColors.Primary
                                ),
                                shape = RoundedCornerShape(999.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                            ) {
                                Text(text = "加载更多", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            LaunchedEffect(loadingMore) {
                if (!loadingMore) return@LaunchedEffect
                kotlinx.coroutines.delay(300)
                loadingMore = false
                canLoadMore = false
            }
        }

        if (!isLoggedIn) {
            BlackDimMaskOverlay(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(40f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(60f),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = onLoginRequired,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LingqiColors.Primary,
                        contentColor = Color.White
                    )
                ) {
                    Text(text = "请先登录", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showNewMessage) {
        NewMessageDialog(
            onDismiss = { showNewMessage = false },
            onSend = { title, content ->
                val msg = LocalAppStore.InboxMessage(
                    id = System.currentTimeMillis(),
                    role = "user",
                    title = title,
                    content = content,
                    timeText = nowText(),
                    unread = false
                )
                store.setInbox(listOf(msg) + store.getInbox())
                items = store.getInbox()
                showNewMessage = false
            }
        )
    }
}

@Composable
private fun MessageCard(message: InboxMessage) {
    val type = message.role
    val name = message.title
    val content = message.content
    val time = message.timeText
    val unread = message.unread

    val (icon, accent) = when (type) {
        "system" -> Icons.Default.Security to LingqiColors.Deep
        "service" -> Icons.Default.Help to Color(0xFF2E7D32)
        "group" -> Icons.Default.People to LingqiColors.Primary
        "expert" -> Icons.Default.Person to LingqiColors.Primary
        "activity" -> Icons.Default.Star to LingqiColors.Primary
        "user" -> Icons.Default.Person to LingqiColors.Primary
        else -> Icons.Default.Notifications to LingqiColors.Primary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(16.dp))
            .background(Color.White, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(accent.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = LingqiColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = time,
                        fontSize = 11.sp,
                        color = LingqiColors.Muted
                    )
                }
                Text(
                    text = content,
                    fontSize = 12.sp,
                    color = LingqiColors.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
            }
        }

        if (unread) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(8.dp)
                    .background(LingqiColors.Primary, CircleShape)
            )
        }
    }
}

private typealias InboxMessage = LocalAppStore.InboxMessage

@Composable
private fun NewMessageDialog(
    onDismiss: () -> Unit,
    onSend: (title: String, content: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建消息", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("内容") }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(title.trim(), content.trim()) }, enabled = title.isNotBlank() && content.isNotBlank()) {
                Text("发送")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Preview(showBackground = true, widthDp = 1280, heightDp = 720)
@Composable
fun ManualScreenPreview() {
    Profile001Theme {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF3F4F6)) {
            ManualScreen(
                onBack = {},
                onOpenScan = {},
                onImportDetectedDevice = { _, _, _ -> false }
            )
        }
    }
}
