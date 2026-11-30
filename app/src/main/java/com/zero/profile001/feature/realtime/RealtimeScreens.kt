package com.zero.profile001

/** 实时指导模块：整合 Molmo2 + SAM2 跟踪链路与实时交互问答。 */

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
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.TorchState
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.lifecycle.Observer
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
import com.zero.profile001.data.LocalAppStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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

@Composable
fun RealtimeModeScreen(
    onBack: () -> Unit
) {
    // 实时模式负责串联：任务理解 -> 控件定位 -> 跟踪状态回传。
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val store = remember(context) { LocalAppStore(context) }
    fun nowText(): String = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date())
    val techRouteService = remember {
        TechRouteService(httpClient = manualApiClient)
    }

    DisposableEffect(activity) {
        val prev = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        onDispose {
            activity?.requestedOrientation =
                prev ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val hasCameraPermissionNow = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
    var liveCameraGranted by remember { mutableStateOf(hasCameraPermissionNow) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            liveCameraGranted = isGranted
        }
    )

    var voiceInputText by remember { mutableStateOf("") }
    var showRealtimeLoading by remember { mutableStateOf(false) }
    var detectedDeviceName by remember { mutableStateOf("未知设备") }
    var functions by remember { mutableStateOf<List<String>>(emptyList()) }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var trackingStatus by remember { mutableStateOf("实时链路就绪，点击右侧红色按钮开始引导") }
    var trackingRunning by remember { mutableStateOf(false) }
    var currentTrackingControl by remember { mutableStateOf<String?>(null) }
    var selectedControl by remember { mutableStateOf<StructuredControl?>(null) }
    var currentStepIndex by remember { mutableStateOf(0) }
    var activeTrackingFrame by remember { mutableStateOf<TrackingFrameResult?>(null) }
    var manualKnowledge by remember { mutableStateOf<StructuredManualKnowledge?>(null) }
    var frameProvider by remember { mutableStateOf<(() -> Bitmap?)?>(null) }
    var regionNormBbox by remember { mutableStateOf<List<Float>?>(null) }
    var realtimeSession by remember { mutableStateOf<RealtimeTrackingSession?>(null) }
    var pendingVoiceQuestion by remember { mutableStateOf<String?>(null) }
    var detailEntry by remember { mutableStateOf<String?>(null) }
    var activeFunction by remember { mutableStateOf<String?>(null) }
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

    LaunchedEffect(Unit) {
        if (!liveCameraGranted) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
        val cached = TechRouteKnowledgeStore.latestKnowledge ?: store.getLatestDeviceKnowledge()?.also {
            TechRouteKnowledgeStore.latestKnowledge = it.knowledge
            TechRouteKnowledgeStore.latestManualId = it.manualId
        }?.knowledge ?: withContext(Dispatchers.IO) {
            // 兜底尝试从后端加载预设设备（九阳电饭煲），避免冷启动无控件可引导
            techRouteService.lookupManualByBarcode(context, "6922266400018")
        }
        if (cached != null) {
            manualKnowledge = cached
            detectedDeviceName = cached.deviceName
            selectedControl = cached.controls.firstOrNull()
            currentStepIndex = 0
            functions = cached.controls.map { "${it.module} · ${it.control}" }.distinct().take(6)
            trackingStatus = "已加载《${cached.deviceName}》，点击右侧“开始引导”启用AR追踪"
        } else {
            trackingStatus = "未检测到说明书，请先导入PDF或扫码匹配设备"
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            realtimeSession?.stop()
            realtimeSession = null
        }
    }

    val sendAiMessage: (String) -> Unit = { question ->
        if (question.isNotBlank()) {
            scope.launch {
                val pendingReply = ChatMessage(false, "正在结合说明书与实时上下文回答…")
                chatMessages = chatMessages + ChatMessage(true, question) + pendingReply
                val contextSummary = buildRealtimeContextSummary(
                    trackingStatus = trackingStatus,
                    currentControl = currentTrackingControl,
                    knowledge = manualKnowledge
                )
                val snapshot = frameProvider?.invoke()
                val manualId = TechRouteKnowledgeStore.latestManualId
                val answer = withContext(Dispatchers.IO) {
                    val regionAnswer = if (snapshot != null && !manualId.isNullOrBlank()) {
                        val norm = regionNormBbox
                        val x1 = (norm?.getOrNull(0) ?: 0f).coerceIn(0f, 1f)
                        val y1 = (norm?.getOrNull(1) ?: 0f).coerceIn(0f, 1f)
                        val x2 = (norm?.getOrNull(2) ?: 1f).coerceIn(0f, 1f)
                        val y2 = (norm?.getOrNull(3) ?: 1f).coerceIn(0f, 1f)
                        val left = (snapshot.width * minOf(x1, x2)).toInt()
                        val top = (snapshot.height * minOf(y1, y2)).toInt()
                        val right = (snapshot.width * maxOf(x1, x2)).toInt()
                        val bottom = (snapshot.height * maxOf(y1, y2)).toInt()
                        val bbox = JSONArray().apply {
                            put(left)
                            put(top)
                            put(maxOf(left + 1, right))
                            put(maxOf(top + 1, bottom))
                        }
                        val ragContext = techRouteService.ragAnswer(
                            question = question,
                            manualId = manualId
                        )
                        askManualAiByRegionApi(
                            question = "$question\n\n实时上下文：$contextSummary",
                            manualId = manualId,
                            snapshot = snapshot,
                            bbox = bbox,
                            ragContext = ragContext
                        )
                    } else techRouteService.ragAnswer(question, manualId)
                    regionAnswer ?: askManualAiByApi(
                        question = "$question\n\n实时上下文：$contextSummary",
                        currentFunctions = functions,
                        deviceName = detectedDeviceName
                    )
                } ?: "当前无法连接问答服务，请检查“我的 → 设置”中的后端配置。"
                chatMessages = chatMessages.replacePendingReply(pendingReply, answer)
                if (ttsReady) {
                    ttsEngine?.speak(
                        answer.take(180),
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "realtime_qa_${System.currentTimeMillis()}"
                    )
                }
            }
        }
    }

    LaunchedEffect(pendingVoiceQuestion) {
        val spoken = pendingVoiceQuestion
        if (!spoken.isNullOrBlank()) {
            pendingVoiceQuestion = null
            sendAiMessage(spoken)
        }
    }

    val speakStep: (String) -> Unit = { text ->
        if (ttsReady && text.isNotBlank()) {
            ttsEngine?.speak(
                text.take(180),
                TextToSpeech.QUEUE_FLUSH,
                null,
                "realtime_step_${System.currentTimeMillis()}"
            )
        }
    }

    val startOrSwitchTracking: (StructuredControl) -> Unit = { targetControl ->
        val knowledge = manualKnowledge
        if (knowledge == null) {
            Toast.makeText(context, "请先在3D模式或扫码导入说明书", Toast.LENGTH_SHORT).show()
        } else {
            selectedControl = targetControl
            currentStepIndex = 0
            currentTrackingControl = targetControl.control
            if (trackingRunning && realtimeSession != null) {
                realtimeSession?.switchTargetControl(targetControl)
                trackingStatus = "已切换引导目标：${targetControl.control}"
                speakStep(targetControl.steps.firstOrNull() ?: "请操作${targetControl.control}")
            } else {
                scope.launch {
                    trackingRunning = true
                    showRealtimeLoading = true
                    activeTrackingFrame = null
                    trackingStatus = "混合定位中：${targetControl.control}…"
                    val result = withContext(Dispatchers.IO) {
                        techRouteService.startRealtimeGuide(
                            knowledge = knowledge,
                            targetControl = targetControl
                        )
                    }
                    showRealtimeLoading = false
                    if (!trackingRunning) return@launch
                    if (result != null) {
                        val session = RealtimeTrackingSession(
                            okHttpClient = manualApiClient,
                            scope = scope,
                            onStatus = { status -> trackingStatus = status },
                            onFrameResult = { frame ->
                                activeTrackingFrame = frame.takeIf { it.errorCode.isBlank() && it.confidence > 0.0 && it.areaRatio > 0.0 }
                                val activeCtrlName = selectedControl?.control ?: targetControl.control
                                trackingStatus = if (activeTrackingFrame == null) "未找到有效目标，请点击实际控件重新定位"
                                    else if (frame.groundingSource == "spatial_salience") "候选区域（尚未确认控件身份），请点击实际控件"
                                    else "SAM2.1追踪：${activeCtrlName} · 置信度${"%.2f".format(frame.confidence)} (${frame.groundingSource})"
                            }
                        )
                        realtimeSession?.stop()
                        realtimeSession = session
                        session.connect(result.sessionId)
                        if (result.initialPointX != null && result.initialPointY != null) {
                            session.initializeMaskWithPointPerturbation(result.initialPointX, result.initialPointY)
                        }
                        session.startFrameStreaming { frameProvider?.invoke() }
                        trackingStatus = "SAM2.1追踪：${targetControl.control}（${result.fpsText}）"
                        speakStep(targetControl.steps.firstOrNull() ?: "开始引导${targetControl.control}")
                        chatMessages = chatMessages + ChatMessage(
                            false,
                            "实时引导已启动：${targetControl.control}，定位置信度 ${"%.2f".format(result.confidence)}，${result.fpsText}。"
                        )
                        store.prependHistory(
                            LocalAppStore.HistoryRecord(
                                title = "实时引导：${targetControl.control}",
                                timeText = "刚刚",
                                summary = "SAM2.1 实时追踪（${result.fpsText}），定位来源 ${result.confidence.let { "%.2f".format(it) }}"
                            )
                        )
                    } else {
                        trackingRunning = false
                        trackingStatus = "实时链路启动失败，请检查后端服务"
                        Toast.makeText(context, "启动失败：SAM2/定位服务不可用", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            realtimeSession?.stop()
            realtimeSession = null
        }
    }

    if (detailEntry != null) {
        ManualRealtimeDetailScreen(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White),
            entry = detailEntry!!,
            functions = functions.ifEmpty { listOf("等待加载设备控件") },
            messages = chatMessages,
            onBack = { detailEntry = null },
            onFunctionClick = { func ->
                detailEntry = null
                val matched = manualKnowledge?.controls?.firstOrNull {
                    "${it.module} · ${it.control}" == func || it.control == func
                }
                if (matched != null) {
                    startOrSwitchTracking(matched)
                } else {
                    activeFunction = func
                }
            },
            onSendMessage = sendAiMessage
        )
        return
    }

    ManualPortraitShowcase(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F5))
            .padding(0.dp),
        onBack = onBack,
        detectedDeviceName = detectedDeviceName,
        previewUri = null,
        useLiveCamera = true,
        liveCameraGranted = liveCameraGranted,
        onRequestCameraPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
        functions = (listOf("实时状态：$trackingStatus") + functions).take(8),
        messages = chatMessages,
        onFunctionClick = { func ->
            val matched = manualKnowledge?.controls?.firstOrNull {
                "${it.module} · ${it.control}" == func || it.control == func
            }
            if (matched != null) {
                startOrSwitchTracking(matched)
            } else {
                activeFunction = func
            }
        },
        onSendMessage = sendAiMessage,
        showLoading = showRealtimeLoading,
        onDismissLoading = { showRealtimeLoading = false },
        onEnterLoadingScreen = { showRealtimeLoading = true },
        onOpenDetail = { entry -> detailEntry = entry },
        voiceInputText = voiceInputText,
        onSnapshotProviderReady = { provider -> frameProvider = provider },
        onDoodleBoundingBoxChanged = { regionNormBbox = it },
        trackingRunning = trackingRunning,
        currentTrackingControl = selectedControl,
        trackingFrame = activeTrackingFrame,
        trackingStatusText = trackingStatus,
        controlsList = manualKnowledge?.controls.orEmpty(),
        currentStepIndex = currentStepIndex,
        onSelectControlForTracking = { ctrl -> startOrSwitchTracking(ctrl) },
        onStepChange = { idx ->
            currentStepIndex = idx
            val stepText = selectedControl?.steps?.getOrNull(idx)
            if (!stepText.isNullOrBlank()) {
                speakStep(stepText)
            }
        },
        onTapCameraRelocalize = { normX, normY ->
            if (trackingRunning && realtimeSession != null) {
                realtimeSession?.requestRelocalizeNormalized("user_tap", normX, normY)
                trackingStatus = "已按点击位置重定位 (${"%.2f".format(normX)}, ${"%.2f".format(normY)})"
            } else {
                val target = selectedControl ?: manualKnowledge?.controls?.firstOrNull()
                if (target != null) {
                    startOrSwitchTracking(target)
                }
            }
        },
        onSpeakStep = speakStep,
        onMicClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "请开始说话")
                }
                speechLauncher.launch(intent)
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onRecordClick = {
            if (trackingRunning) {
                trackingRunning = false
                realtimeSession?.stop()
                realtimeSession = null
                currentTrackingControl = null
                activeTrackingFrame = null
                trackingStatus = "实时跟踪已停止"
                Toast.makeText(context, "已停止实时跟踪", Toast.LENGTH_SHORT).show()
                return@ManualPortraitShowcase
            }
            val knowledge = manualKnowledge
            val targetControl = selectedControl ?: knowledge?.controls?.firstOrNull()
            if (knowledge == null || targetControl == null) {
                Toast.makeText(context, "请先在3D模式或扫码导入说明书", Toast.LENGTH_SHORT).show()
                return@ManualPortraitShowcase
            }
            startOrSwitchTracking(targetControl)
        }
    )

    if (activeFunction != null) {
        AlertDialog(
            onDismissRequest = { activeFunction = null },
            confirmButton = {
                TextButton(onClick = { activeFunction = null }) {
                    Text("确定")
                }
            },
            title = { Text("实时状态 / 功能说明") },
            text = { Text(activeFunction.orEmpty()) }
        )
    }
}

@Composable
fun ScanScreen(
    onBackToManual: () -> Unit,
    onManualMatched: (StructuredManualKnowledge) -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    val scanScope = rememberCoroutineScope()
    val scanTechService = remember { TechRouteService(httpClient = manualApiClient) }
    var matchingManual by remember { mutableStateOf(false) }

    var hasCameraPermission by remember { mutableStateOf(false) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            Toast.makeText(context, "未授予相机权限，无法扫码", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            hasCameraPermission = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var scanCamera by remember { mutableStateOf<Camera?>(null) }
    var flashlightOn by remember { mutableStateOf(false) }
    DisposableEffect(scanCamera, lifecycleOwner) {
        val torchState = scanCamera?.cameraInfo?.torchState
        val observer = Observer<Int> { flashlightOn = it == TorchState.ON }
        flashlightOn = torchState?.value == TorchState.ON
        torchState?.observe(lifecycleOwner, observer)
        onDispose { torchState?.removeObserver(observer) }
    }
    var resultVisible by remember { mutableStateOf(false) }
    var resultText by remember { mutableStateOf("") }
    // 本地扫码历史，用于复用/复制/打开最近结果。
    val scanHistory = remember { mutableStateListOf<String>() }
    var showHistory by remember { mutableStateOf(false) }

    val albumLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        store.addRecentMedia(uri.toString())
        runCatching {
            val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bmp == null) {
                Toast.makeText(context, "读取图片失败", Toast.LENGTH_SHORT).show()
                return@runCatching
            }
            val scanner = createScanBarcodeScanner()
            val task = try {
                scanner.process(InputImage.fromBitmap(bmp, 0))
            } catch (error: Exception) {
                scanner.close()
                bmp.recycle()
                throw error
            }
            task
                .addOnSuccessListener { barcodes ->
                    val raw = barcodes.firstOrNull()?.rawValue
                    if (!raw.isNullOrBlank()) {
                        resultText = raw
                        resultVisible = true
                        scanHistory.add(0, raw)
                        while (scanHistory.size > 20) scanHistory.removeAt(scanHistory.lastIndex)
                    } else {
                        Toast.makeText(context, "未识别到二维码/条形码", Toast.LENGTH_SHORT).show()
                    }
                }
                .addOnFailureListener { e ->
                    Toast.makeText(context, "解析失败：${e.message ?: "unknown"}", Toast.LENGTH_SHORT).show()
                }
                .addOnCompleteListener {
                    scanner.close()
                    bmp.recycle()
                }
        }.onFailure {
            Toast.makeText(context, "读取图片失败", Toast.LENGTH_SHORT).show()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "scan-line")
    val scanOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan-offset"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F5))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackToManual) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "返回说明书解析",
                    tint = Color(0xFF616161)
                )
            }
            Text(
                text = "扫码",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF424242),
                modifier = Modifier
                    .weight(1f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.width(48.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val frameSize = 260.dp
            Box(
                modifier = Modifier
                    .size(frameSize)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFFE0E0E0)),
                contentAlignment = Alignment.Center
            ) {
                if (!hasCameraPermission) {
                    
                    Image(
                        painter = painterResource(id = R.drawable._cf3717d15ec3c3fce775278ae9723aef),
                        contentDescription = "扫码预览",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    QrScannerView(
                        modifier = Modifier.fillMaxSize(),
                        onCameraReady = { scanCamera = it },
                        onCameraError = {
                            Toast.makeText(context, "无法打开扫码相机，请检查权限或重试", Toast.LENGTH_SHORT).show()
                        },
                        onScanResult = { text ->
                            if (!resultVisible && text.isNotBlank()) {
                                resultText = text
                                resultVisible = true
                                scanHistory.add(0, text)
                                while (scanHistory.size > 20) scanHistory.removeAt(scanHistory.lastIndex)
                            }
                        }
                    )
                }

                
                val cornerSize = 32.dp
                val cornerStroke = 3.dp
                Box(
                    modifier = Modifier
                        .size(cornerSize)
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .border(
                            width = cornerStroke,
                            color = Color(0xFF4CAF50),
                            shape = RoundedCornerShape(0.dp)
                        )
                )
                Box(
                    modifier = Modifier
                        .size(cornerSize)
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .border(
                            width = cornerStroke,
                            color = Color(0xFF4CAF50),
                            shape = RoundedCornerShape(0.dp)
                        )
                )
                Box(
                    modifier = Modifier
                        .size(cornerSize)
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .border(
                            width = cornerStroke,
                            color = Color(0xFF4CAF50),
                            shape = RoundedCornerShape(0.dp)
                        )
                )
                Box(
                    modifier = Modifier
                        .size(cornerSize)
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .border(
                            width = cornerStroke,
                            color = Color(0xFF4CAF50),
                            shape = RoundedCornerShape(0.dp)
                        )
                )

                
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0xFF4CAF50).copy(alpha = 0.9f))
                        .align(Alignment.TopCenter)
                        .padding(top = max(0.dp, (frameSize * scanOffset) - 3.dp))
                )

                
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp, start = 24.dp, end = 24.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "将二维码 / 条形码对准取景框",
                        fontSize = 12.sp,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScanActionButton(
                    icon = Icons.Default.FlashOn,
                    label = "闪光灯",
                    active = flashlightOn,
                    onClick = {
                        val camera = scanCamera
                        when {
                            camera == null -> Toast.makeText(context, "扫码相机尚未就绪", Toast.LENGTH_SHORT).show()
                            !camera.cameraInfo.hasFlashUnit() -> Toast.makeText(context, "当前相机没有闪光灯", Toast.LENGTH_SHORT).show()
                            else -> {
                                val change = camera.cameraControl.enableTorch(!flashlightOn)
                                change.addListener({
                                    if (scanCamera === camera && runCatching { change.get() }.isFailure) {
                                        Toast.makeText(context, "无法切换闪光灯，请重试", Toast.LENGTH_SHORT).show()
                                    }
                                }, ContextCompat.getMainExecutor(context))
                            }
                        }
                    }
                )
                ScanActionButton(
                    icon = Icons.Default.Description,
                    label = "相册",
                    onClick = {
                        // 从相册选择图片并进行本地二维码/条形码识别。
                        albumLauncher.launch("image/*")
                    }
                )
                ScanActionButton(
                    icon = Icons.Default.History,
                    label = "历史",
                    onClick = {
                        showHistory = true
                    }
                )
            }

            
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "将二维码 / 条形码对准取景框完成扫码",
                            fontSize = 13.sp,
                            color = Color(0xFF424242)
                        )
                    }
                    Text(
                        text = "帮助",
                        fontSize = 13.sp,
                        color = Color(0xFF4CAF50)
                    )
                }
            }

            
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "扫描说明",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF424242)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScanInfoItem(
                        title = "产品二维码",
                        desc = "扫描产品二维码获取详细信息"
                    )
                    ScanInfoItem(
                        title = "说明书二维码",
                        desc = "扫描说明书二维码获取解析内容"
                    )
                    ScanInfoItem(
                        title = "社区分享二维码",
                        desc = "扫描社区分享二维码加入讨论"
                    )
                }
            }
        }

        
        if (resultVisible) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "扫码结果",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF424242)
                    )
                    IconButton(onClick = { resultVisible = false }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "关闭结果",
                            tint = Color(0xFF9E9E9E)
                        )
                    }
                }

                Text(
                    text = resultText,
                    fontSize = 13.sp,
                    color = Color(0xFF424242),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Button(
                    onClick = {
                        if (matchingManual) return@Button
                        matchingManual = true
                        scanScope.launch {
                            val matched = withContext(Dispatchers.IO) {
                                scanTechService.lookupManualByBarcode(context, resultText)
                            }
                            matchingManual = false
                            if (matched != null) {
                                store.prependHistory(
                                    LocalAppStore.HistoryRecord(
                                        title = "扫码匹配说明书：${matched.deviceName}",
                                        timeText = "刚刚",
                                        summary = "条码 $resultText 已绑定 ${matched.controls.size} 个控件说明"
                                    )
                                )
                                Toast.makeText(context, "已加载设备说明书：${matched.deviceName}", Toast.LENGTH_SHORT).show()
                                resultVisible = false
                                onManualMatched(matched)
                            } else {
                                Toast.makeText(context, "无法连接后端匹配说明书，请检查网络配置", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !matchingManual,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2E7D32),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = if (matchingManual) "正在匹配说明书…" else "匹配并加载设备说明书", fontSize = 14.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            try {
                                val uri = Uri.parse(resultText)
                                val intent = Intent(Intent.ACTION_VIEW, uri)
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4CAF50),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(text = "打开链接", fontSize = 14.sp)
                    }
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            val clip = ClipData.newPlainText("scan_result", resultText)
                            clipboard?.setPrimaryClip(clip)
                            Toast.makeText(context, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF424242)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(text = "复制", fontSize = 14.sp)
                    }
                }
            }
        }
        if (showHistory) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showHistory = false },
                title = { Text("扫码历史") },
                text = {
                    if (scanHistory.isEmpty()) {
                        Text("暂无记录")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(scanHistory) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF5F5F5))
                                        .clickable {
                                            resultText = item
                                            resultVisible = true
                                            showHistory = false
                                        }
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = item,
                                        fontSize = 12.sp,
                                        color = Color(0xFF374151),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHistory = false }) { Text("关闭") }
                }
            )
        }
    }
}

@Composable
private fun ScanActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(Color.White, CircleShape)
                .shadow(elevation = 4.dp, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color(0xFF4CAF50) else Color(0xFF757575),
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color(0xFF616161)
        )
    }
}

@Composable
private fun QrScannerView(
    modifier: Modifier = Modifier,
    onCameraReady: (Camera?) -> Unit,
    onCameraError: () -> Unit,
    onScanResult: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val notifyCameraReady by rememberUpdatedState(onCameraReady)
    val notifyCameraError by rememberUpdatedState(onCameraError)
    val notifyScanResult by rememberUpdatedState(onScanResult)

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)

    DisposableEffect(context, lifecycleOwner, previewView) {
        val executor = ContextCompat.getMainExecutor(context)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val preview = CameraPreviewUseCase.Builder().build().apply {
            setSurfaceProvider(previewView.surfaceProvider)
        }
        val imageAnalysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        val scanner = createScanBarcodeScanner()
        var provider: ProcessCameraProvider? = null
        var camera: Camera? = null
        var disposed = false

        imageAnalysis.setAnalyzer(executor) { imageProxy ->
            if (disposed) {
                imageProxy.close()
                return@setAnalyzer
            }
            val image = imageProxy.image
            if (image == null) {
                imageProxy.close()
                return@setAnalyzer
            }
            val task = runCatching {
                scanner.process(InputImage.fromMediaImage(image, imageProxy.imageInfo.rotationDegrees))
            }.getOrElse {
                imageProxy.close()
                return@setAnalyzer
            }
            task.addOnCompleteListener(executor) { completed ->
                try {
                    if (!disposed && completed.isSuccessful) {
                        val raw = completed.result.firstOrNull()?.rawValue
                        if (!raw.isNullOrBlank()) notifyScanResult(raw)
                    }
                } finally {
                    imageProxy.close()
                }
            }
        }
        cameraProviderFuture.addListener({
            if (!disposed) {
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    provider = cameraProvider
                    cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
                }.onSuccess {
                    camera = it
                    notifyCameraReady(it)
                }.onFailure { notifyCameraError() }
            }
        }, executor)

        onDispose {
            disposed = true
            imageAnalysis.clearAnalyzer()
            camera?.cameraControl?.enableTorch(false)
            provider?.unbind(preview, imageAnalysis)
            scanner.close()
            notifyCameraReady(null)
        }
    }
}

private fun createScanBarcodeScanner() = BarcodeScanning.getClient(
    BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
            Barcode.FORMAT_QR_CODE,
            Barcode.FORMAT_AZTEC,
            Barcode.FORMAT_DATA_MATRIX,
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_39,
            Barcode.FORMAT_CODE_93,
            Barcode.FORMAT_CODE_128
        )
        .build()
)

@Composable
private fun ScanInfoItem(title: String, desc: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(Color(0xFF4CAF50).copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.QrCodeScanner,
                contentDescription = null,
                tint = Color(0xFF4CAF50),
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF424242)
            )
            Text(
                text = desc,
                fontSize = 11.sp,
                color = Color(0xFF757575)
            )
        }
    }
}

@Composable
fun HomeScreen(
    onEnterManual: () -> Unit,
    onEnterRealtime: () -> Unit,
    onEnter3D: () -> Unit,
    onEnterCommunity: () -> Unit,
    onEnterProfile: () -> Unit,
    onEnterHistory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFE8F5E9),
                        Color(0xFFFFFFFF)
                    )
                )
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFE8F5E9), RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "欢迎使用智能说明书助手",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF388E3C)
            )
        }

        
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            
            verticalArrangement = Arrangement.spacedBy(25.dp)
        ) {
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color(0xFF4CAF50), Color(0xFF81C784))
                        ),
                        RoundedCornerShape(20.dp)
                    )
                    .clickable { onEnterRealtime() }
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "实时模式",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "通过摄像头实时识别产品，\n获取智能说明书解析",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.9f),
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Button(
                            onClick = onEnterRealtime,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF4CAF50)
                            ),
                            shape = RoundedCornerShape(50.dp),
                            elevation = ButtonDefaults.buttonElevation(4.dp),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .width(112.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "立即体验",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    
                    Box(
                        modifier = Modifier
                        .size(104.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable._cf3717d15ec3c3fce775278ae9723aef),
                            contentDescription = "实时模式",
                            modifier = Modifier
                            .size(86.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }

            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(196.dp)
                        .shadow(4.dp, RoundedCornerShape(18.dp))
                        .background(Color.White, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .clickable { onEnter3D() },
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF4CAF50).copy(alpha = 0.10f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_3d_cube),
                            contentDescription = null,
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = "3D 建模讲解",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF111827)
                    )
                    Text(
                        text = "多角度采集生成三维模型，点击查看讲解。",
                        fontSize = 11.sp,
                        color = Color(0xFF6B7280),
                        lineHeight = 14.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(196.dp)
                        .shadow(4.dp, RoundedCornerShape(18.dp))
                        .background(Color.White, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .clickable { onEnterManual() },
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF4CAF50).copy(alpha = 0.10f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_file_alt),
                            contentDescription = null,
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = "说明书解析与导入",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF111827)
                    )
                    Text(
                        text = "拍照/导入说明书或包装，自动解析并保存。",
                        fontSize = 11.sp,
                        color = Color(0xFF6B7280),
                        lineHeight = 14.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color(0xFF4CAF50), Color(0xFF81C784))
                            ),
                            RoundedCornerShape(20.dp)
                        )
                        .padding(16.dp)
                        .clickable { onEnterHistory() }
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "历史记录",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "查看扫码与解析历史记录，\n追溯过往识别内容",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                lineHeight = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Button(
                                onClick = { onEnterHistory() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF4CAF50)
                                ),
                                shape = RoundedCornerShape(50.dp),
                                elevation = ButtonDefaults.buttonElevation(4.dp),
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .width(112.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "查看记录",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .background(Color.White.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = "历史记录",
                                modifier = Modifier.size(48.dp),
                                tint = Color.White
                            )
                        }
                    }
                }

                
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "最近解析",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF424242)
                        )
                        Text(
                            text = "点击上方卡片查看全部",
                            fontSize = 11.sp,
                            color = Color(0xFF9E9E9E)
                        )
                    }
                    val context = LocalContext.current
                    val store = remember(context) { LocalAppStore(context) }
                    val recent = remember { store.getHistory().take(8) }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (recent.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFF3F4F6))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "暂无解析记录",
                                        fontSize = 12.sp,
                                        color = Color(0xFF6B7280)
                                    )
                                }
                            }
                        } else {
                            items(recent) { r ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFE8F5E9))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "${r.title} · ${r.timeText}",
                                        fontSize = 12.sp,
                                        color = Color(0xFF388E3C),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

        }
    }
}

