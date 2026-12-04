package com.zero.profile001

import com.zero.profile001.ui.theme.LingqiColors

/** 手册主模块：管理手册导入、知识状态与各子面板路由。 */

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
import android.speech.tts.TextToSpeech
import android.util.Base64
import java.util.Locale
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
import com.zero.profile001.data.archiveOfflineManual

@Composable
fun ManualScreen(
    onBack: () -> Unit,
    startInResultMode: Boolean = false,
    openLoadedManual: Boolean = false,
    onOpenScan: () -> Unit,
    onImportDetectedDevice: (String, Uri?, String?) -> Boolean
) {
    // 说明书主界面：多源导入、结构化分析、功能问答统一在此编排。
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(startInResultMode, activity) {
        val prev = activity?.requestedOrientation
        if (activity != null) {
            activity.requestedOrientation = if (startInResultMode) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose {
            if (activity != null && prev != null) {
                activity.requestedOrientation = prev
            }
        }
    }
    val scope = rememberCoroutineScope()
    val techRouteService = remember {
        TechRouteService(httpClient = manualApiClient)
    }
    val hasCameraPermissionNow = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
    var analyzeStatus by remember { mutableStateOf("等待导入") }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var functions by remember { mutableStateOf<List<String>>(emptyList()) }
    var functionDetails by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var detectedDeviceName by remember { mutableStateOf("未知设备") }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var activeFunction by remember { mutableStateOf<String?>(null) }
    var detailEntry by remember { mutableStateOf<String?>(null) }
    var showResult by remember { mutableStateOf(startInResultMode) }
    var showRealtimeLoading by remember { mutableStateOf(false) }
    var realtimeCameraGranted by remember { mutableStateOf(hasCameraPermissionNow) }
    var voiceInputText by remember { mutableStateOf("点击麦克风语音提问") }
    var pendingVoiceQuestion by remember { mutableStateOf<String?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(context) {
        var localTts: TextToSpeech? = null
        localTts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = localTts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
        ttsEngine = localTts
        onDispose {
            localTts.stop()
            localTts.shutdown()
            ttsEngine = null
        }
    }

    LaunchedEffect(openLoadedManual, TechRouteKnowledgeStore.latestKnowledge) {
        if (openLoadedManual) {
            val loaded = TechRouteKnowledgeStore.latestKnowledge ?: store.getLatestDeviceKnowledge()?.also {
                TechRouteKnowledgeStore.latestKnowledge = it.knowledge
                TechRouteKnowledgeStore.latestManualId = it.manualId
            }?.knowledge
            if (loaded != null) {
                detectedDeviceName = loaded.deviceName
                functions = loaded.controls.map { "${it.module} · ${it.control}" }.distinct().take(6)
                functionDetails = loaded.controls.associate { ctrl ->
                    "${ctrl.module} · ${ctrl.control}" to (ctrl.steps + listOf(ctrl.description).filter { it.isNotBlank() })
                }
                if (functions.isNotEmpty()) {
                    analyzeStatus = "已加载说明书：${loaded.deviceName}（${functions.size} 个功能）"
                    showResult = true
                }
            }
        }
    }

    
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            realtimeCameraGranted = isGranted
            if (!isGranted) {
                analyzeStatus = "相机权限被拒绝，请在设置中开启相机权限"
            }
        }
    )
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (!granted) {
                Toast.makeText(context, "未授予麦克风权限", Toast.LENGTH_SHORT).show()
            }
        }
    )
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            val data = result.data
            val texts = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = texts?.firstOrNull().orEmpty().trim()
            if (spoken.isNotBlank()) {
                voiceInputText = spoken
                pendingVoiceQuestion = spoken
            }
        }
    )
    LaunchedEffect(startInResultMode) {
        if (startInResultMode && !realtimeCameraGranted) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    
    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                selectedUris = selectedUris + uri
                store.addRecentMedia(uri.toString())
                val t = context.contentResolver.getType(uri) ?: ""
                if (t.startsWith("video/")) {
                    analyzeStatus = "已添加视频。"
                }
            }
        }
    )

    val fileProviderAuthority = "${context.packageName}.fileprovider"
    fun newCacheCaptureUri(ext: String): Uri {
        val dir = File(context.cacheDir, "manual_captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.$ext")
        runCatching { file.createNewFile() }
        return FileProvider.getUriForFile(context, fileProviderAuthority, file)
    }

    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { ok: Boolean ->
            val uri = pendingPhotoUri
            if (ok && uri != null) {
                selectedUris = selectedUris + uri
                store.addRecentMedia(uri.toString())
                analyzeStatus = "已拍照并加入待分析"
            } else {
                analyzeStatus = "已取消拍照"
            }
            pendingPhotoUri = null
        }
    )

    var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo(),
        onResult = { ok: Boolean ->
            val uri = pendingVideoUri
            if (ok && uri != null) {
                selectedUris = selectedUris + uri
                store.addRecentMedia(uri.toString())
                analyzeStatus = "已录制视频。"
            } else {
                analyzeStatus = "已取消录像"
            }
            pendingVideoUri = null
        }
    )

    
    var importMethod by remember { mutableStateOf("camera") } 
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LingqiColors.Background)
            .padding(horizontal = 16.dp, vertical = if (startInResultMode) 0.dp else 14.dp)
    ) {
        if (!startInResultMode) {
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = Color(0xFF616161))
                    }
                    Column {
                        Text(
                            text = "说明书解析",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LingqiColors.Ink
                        )
                        Text(
                            text = "智能解析产品功能与使用方法",
                            fontSize = 12.sp,
                            color = LingqiColors.Muted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        
        if (!showResult) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ManualImportPanel(
                    modifier = Modifier.fillMaxWidth(),
                    importMethod = importMethod,
                    onSelectCamera = { importMethod = "camera" },
                    onSelectFile = { importMethod = "file" },
                    selectedCount = selectedUris.size,
                    analyzeStatus = analyzeStatus,
                    onOpenScan = onOpenScan,
                    onShootPhoto = {
                    when {
                        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED -> {
                            runCatching {
                                val uri = newCacheCaptureUri("jpg")
                                pendingPhotoUri = uri
                                takePictureLauncher.launch(uri)
                            }.onFailure { e ->
                                analyzeStatus = "无法打开系统相机：${e.message ?: e.toString()}"
                            }
                        }
                        else -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onShootVideo = {
                    when {
                        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED -> {
                            runCatching {
                                val uri = newCacheCaptureUri("mp4")
                                pendingVideoUri = uri
                                captureVideoLauncher.launch(uri)
                            }.onFailure { e ->
                                analyzeStatus = "无法打开系统录像：${e.message ?: e.toString()}"
                            }
                        }
                        else -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onUploadFile = { singleFileLauncher.launch(arrayOf("image/*", "application/pdf", "video/*")) },
                onClearSelection = { selectedUris = emptyList(); analyzeStatus = "等待导入" },
                onStartAnalyze = {
                    val uris = selectedUris
                    if (uris.isEmpty()) {
                        analyzeStatus = "请先选择说明书（图片/PDF/视频 或拍照、录像）"
                        return@ManualImportPanel
                    }
                    scope.launch {
                        analyzeStatus = "正在解析（共 ${uris.size} 份素材）…"
                        val primaryUri = uris.first()
                        val knowledge = try {
                            withContext(Dispatchers.IO) {
                                techRouteService.buildStructuredKnowledgeFromManual(context, uris)
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            analyzeStatus = "解析失败：${failure.message ?: "请检查后端设置"}"
                            return@launch
                        }
                        if (knowledge == null) {
                            analyzeStatus = "解析失败：接口未返回有效说明书内容（请检查后端设置）"
                            return@launch
                        }
                        TechRouteKnowledgeStore.latestKnowledge = knowledge
                        functions = knowledge.controls.map { "${it.module} · ${it.control}" }.distinct().take(6)
                        functionDetails = knowledge.controls.associate { ctrl ->
                            "${ctrl.module} · ${ctrl.control}" to (ctrl.steps + listOf(ctrl.description).filter { it.isNotBlank() })
                        }
                        detectedDeviceName = knowledge.deviceName
                        val (offlineUri, attachmentName) = withContext(Dispatchers.IO) {
                            val name = runCatching { queryDisplayName(context, primaryUri) }.getOrDefault("说明书附件")
                            runCatching { archiveOfflineManual(context, primaryUri, name) }.getOrNull() to name
                        }
                        if (offlineUri != null) {
                            store.addRecentMedia(offlineUri.toString(), replacesUri = primaryUri.toString())
                        }
                        onImportDetectedDevice(knowledge.deviceName, offlineUri, attachmentName.takeIf { offlineUri != null })
                        store.prependHistory(
                            LocalAppStore.HistoryRecord(
                                title = "说明书解析：${knowledge.deviceName}",
                                timeText = "刚刚",
                                summary = "已识别 ${functions.size} 个功能卡片并加入设备库"
                            )
                        )
                        val attachmentNotice = if (offlineUri == null) "，原附件离线保存失败" else ""
                        if (functions.isEmpty()) {
                            analyzeStatus = "解析完成，但未识别到功能卡片$attachmentNotice"
                            showResult = false
                        } else {
                            analyzeStatus = "解析完成：已识别 ${functions.size} 个产品功能$attachmentNotice"
                            showResult = true
                        }
                    }
                }
                )
            }
        } else {
            val sendAiMessage: (String) -> Unit = { question ->
                if (question.isNotBlank()) {
                    scope.launch {
                        val pendingReply = ChatMessage(false, "正在检索说明书并生成回答…")
                        chatMessages = chatMessages + ChatMessage(true, question) + pendingReply
                        val answer = withContext(Dispatchers.IO) {
                            techRouteService.ragAnswer(
                                question = question,
                                manualId = TechRouteKnowledgeStore.latestManualId
                            ) ?: askManualAiByApi(
                                question = question,
                                currentFunctions = functions,
                                deviceName = detectedDeviceName
                            )
                        }
                        val finalAnswer = answer ?: "AI 服务暂时不可用，请检查“我的 → 设置”中的后端地址。"
                        chatMessages = chatMessages.replacePendingReply(pendingReply, finalAnswer)
                        if (ttsReady) {
                            ttsEngine?.speak(
                                finalAnswer.take(180),
                                TextToSpeech.QUEUE_FLUSH,
                                null,
                                "manual_qa_${System.currentTimeMillis()}"
                            )
                        }
                    }
                }
            }

            LaunchedEffect(pendingVoiceQuestion) {
                val spoken = pendingVoiceQuestion
                if (!spoken.isNullOrBlank()) {
                    pendingVoiceQuestion = null
                    detailEntry = "AI问答"
                    sendAiMessage(spoken)
                }
            }

            if (detailEntry != null) {
                ManualRealtimeDetailScreen(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    entry = detailEntry ?: "AI问答",
                    functions = functions,
                    messages = chatMessages,
                    onBack = { detailEntry = null },
                    onFunctionClick = { title -> activeFunction = title },
                    onSendMessage = sendAiMessage
                )
            } else {
                ManualPortraitShowcase(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    onBack = onBack,
                    detectedDeviceName = detectedDeviceName,
                    previewUri = selectedUris.firstOrNull(),
                    useLiveCamera = startInResultMode,
                    liveCameraGranted = realtimeCameraGranted,
                    onRequestCameraPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                    functions = functions,
                    messages = chatMessages,
                    onFunctionClick = { title -> activeFunction = title },
                    onSendMessage = sendAiMessage,
                    showLoading = showRealtimeLoading,
                    onDismissLoading = { showRealtimeLoading = false },
                    onEnterLoadingScreen = { showRealtimeLoading = true },
                    onOpenDetail = { entry -> detailEntry = entry },
                    voiceInputText = voiceInputText,
                    onMicClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "请开始说话")
                            }
                            speechLauncher.launch(intent)
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onRecordClick = {
                        runCatching {
                            val uri = newCacheCaptureUri("mp4")
                            pendingVideoUri = uri
                            captureVideoLauncher.launch(uri)
                        }.onFailure { e ->
                            Toast.makeText(context, "无法打开系统录像：${e.message ?: e.toString()}", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }

    
    val selectedTitle = activeFunction
    if (selectedTitle != null) {
        val details = functionDetails[selectedTitle].orEmpty()
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { activeFunction = null },
            confirmButton = {
                Button(onClick = { activeFunction = null }) {
                    Text("关闭")
                }
            },
            title = { Text(selectedTitle, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (details.isEmpty()) {
                        Text("暂无详细功能说明")
                    } else {
                        details.forEach { line ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text("• ", color = LingqiColors.Primary)
                                Text(line, color = LingqiColors.Ink, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        )
    }
}
