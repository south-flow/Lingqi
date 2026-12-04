package com.zero.profile001

import com.zero.profile001.ui.theme.LingqiColors

import com.zero.profile001.feature.modeling3d.retainFramesForSupplement

/** 3D建模模块：负责环绕采集、帧缓存上传与建模结果展示。 */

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
import android.graphics.Movie
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import java.util.Locale
import android.util.Base64
import android.util.Log
import android.view.View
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
import androidx.compose.animation.core.FastOutSlowInEasing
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
import kotlinx.coroutines.CancellationException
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

private enum class CapturePhase {
    Idle,
    AimingAnchor,
    Orbiting,
    AnchorLocked,
    Generating,
    Done
}

private data class ThreeDModelingRequest(
    val knowledge: StructuredManualKnowledge?,
    val frameDataUrls: List<String>,
    val captureMode: String
)

@Composable
fun ThreeDScanScreen(onBack: () -> Unit, archiveId: String? = null) {
    // 3D流程：导入说明书 -> 建锚 -> 环绕采集 -> 调用后端建模。
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    val scope = rememberCoroutineScope()
    val techRouteService = remember {
        TechRouteService(httpClient = manualApiClient)
    }
    var showModelingWorkspace by remember { mutableStateOf(false) }
    var latestModelingResult by remember { mutableStateOf<ThreeDModelingResult?>(null) }
    var modelingLoading by remember { mutableStateOf(false) }
    var modelingError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val previousOrientation = activity?.requestedOrientation
        
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            activity?.requestedOrientation =
                previousOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    var phase by remember { mutableStateOf(CapturePhase.Idle) }
    var orbitProgress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("未开始") }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var lastModelingRequest by remember { mutableStateOf<ThreeDModelingRequest?>(null) }
    val capturedFrameDataUrls = remember { mutableStateListOf<String>() }
    var captureMode by remember { mutableStateOf("orbit") }
    var supplementCapture by remember { mutableStateOf(false) }
    var cameraStarted by remember { mutableStateOf(false) }
    var snapshotProvider by remember { mutableStateOf<(() -> Bitmap?)?>(null) }

    var modelingKnowledge by remember(archiveId) { mutableStateOf(if (archiveId == null) TechRouteKnowledgeStore.latestKnowledge else null) }
    LaunchedEffect(archiveId) {
        if (archiveId != null) {
            val archive = withContext(Dispatchers.IO) { ModelArchives.load(context, archiveId) }
            showModelingWorkspace = true
            if (archive != null) {
                latestModelingResult = archive.result
                captureMode = archive.captureMode ?: "orbit"
                modelingKnowledge = archive.knowledge
                capturedFrameDataUrls.clear()
                capturedFrameDataUrls.addAll(archive.frames)
                phase = CapturePhase.Done
            } else {
                modelingError = "模型文件不存在或已损坏，请重新拍摄。"
            }
        }
    }

    fun currentModelingRequest() = ThreeDModelingRequest(
        knowledge = modelingKnowledge,
        frameDataUrls = capturedFrameDataUrls.toList(),
        captureMode = captureMode
    )

    fun submitModelingRequest(request: ThreeDModelingRequest?) {
        if (modelingLoading) return
        if (request == null || request.frameDataUrls.isEmpty()) {
            modelingError = "没有采集到可用画面，请返回相机重新环绕采集"
            statusText = modelingError.orEmpty()
            return
        }
        lastModelingRequest = request
        phase = CapturePhase.Generating
        showModelingWorkspace = true
        modelingLoading = true
        modelingError = null
        latestModelingResult = null
        scope.launch {
            var failureDetail: String? = null
            val result = try {
                withContext(Dispatchers.IO) {
                    techRouteService.runThreeDModelingPipeline(request.knowledge, request.frameDataUrls, request.captureMode) { message ->
                        scope.launch(Dispatchers.Main) { statusText = message }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                failureDetail = failure.message
                null
            } finally {
                modelingLoading = false
            }
            latestModelingResult = result
            if (result == null) {
                modelingError = (failureDetail ?: "建模失败，请检查后端服务后重试。") + " 已保留本次拍摄画面。"
                statusText = modelingError.orEmpty()
                phase = CapturePhase.AnchorLocked
            } else {
                val title = if (result.isTemplatePreview) "已生成 3D 模板预览" else "3D 模型完成"
                statusText = "$title · ${result.gaussianCountText} · ${result.anchorCount} 个锚点"
                phase = CapturePhase.Done
                val savedArchive = withContext(Dispatchers.IO) {
                    runCatching { ModelArchives.save(context, result, request.frameDataUrls, request.captureMode, request.knowledge) }.getOrNull()
                }
                store.prependHistory(
                    LocalAppStore.HistoryRecord(
                        title = title,
                        timeText = "刚刚",
                        summary = "${result.gaussianCountText}，${result.anchorCount} 个锚点" + if (savedArchive == null) "（模型保存失败）" else "",
                        modelArchive = savedArchive
                    )
                )
            }
        }
    }

    if (showModelingWorkspace) {
        ModelingInterfaceScreen(
            onBack = { showModelingWorkspace = false },
            onBackHome = onBack,
            isLoading = modelingLoading,
            progressText = statusText,
            result = latestModelingResult,
            errorText = modelingError,
            onRetry = { submitModelingRequest(lastModelingRequest ?: currentModelingRequest()) },
            canSupplement = capturedFrameDataUrls.isNotEmpty(),
            onCapture = { supplement ->
                supplementCapture = supplement
                cameraStarted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                showModelingWorkspace = false
                phase = CapturePhase.AimingAnchor
            }
        )
        return
    }


    val manualPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = resolveFileName(context, uri)
            selectedFileName = name?.let { "说明书已导入：$it" } ?: "说明书已导入"
            store.addRecentMedia(uri.toString())
            scope.launch {
                statusText = "正在解析说明书…"
                val knowledge = try {
                    withContext(Dispatchers.IO) {
                        techRouteService.buildStructuredKnowledgeFromManual(context, uri)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    statusText = "说明书解析失败：${failure.message ?: "请检查后端设置"}"
                    return@launch
                }
                if (knowledge != null) {
                    TechRouteKnowledgeStore.latestKnowledge = knowledge
                    modelingKnowledge = knowledge
                    statusText = "结构化知识完成：${knowledge.controls.size} 个控件"
                    store.prependHistory(
                        LocalAppStore.HistoryRecord(
                            title = "说明书解析：${knowledge.deviceName}",
                            timeText = "刚刚",
                            summary = "结构化控件 ${knowledge.controls.size} 个，并建立检索索引"
                        )
                    )
                } else {
                    statusText = "说明书解析失败，请重试"
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraStarted = true
            phase = CapturePhase.AimingAnchor
        } else {
            statusText = "摄像头权限被拒绝"
            phase = CapturePhase.Idle
        }
    }

    LaunchedEffect(phase) {
        when (phase) {
            CapturePhase.Idle -> {
                orbitProgress = 0f
                statusText = "未开始"
                capturedFrameDataUrls.clear()
            }
            CapturePhase.AimingAnchor -> {
                orbitProgress = 0f
                statusText = if (supplementCapture && captureMode == "turntable") "补拍：手机和转台位置不变，缓慢转动物体，避免手遮挡；点击开始采集" else if (supplementCapture) "补拍：物体和摆放保持不变，从已拍视角缓慢移向缺失侧，保持重叠；点击开始采集" else "首帧请将整个物体放在中央一半宽、六成高的区域内，勿贴边"
            }
            CapturePhase.Orbiting -> {
                statusText = if (supplementCapture) "正在补拍：重点拍缺失侧和顶部，完整入镜，与旧视角保持重叠" else if (captureMode == "turntable") "手机固定，缓慢转动物体一周；完整入镜，避免手遮挡目标" else "缓慢绕物体一周并改变拍摄高度，始终保持整个物体入镜"
                orbitProgress = 0f
                val durationMs = 40_000
                val tickMs = 80
                val steps = (durationMs / tickMs).coerceAtLeast(1)
                for (i in 0..steps) {
                    if (phase != CapturePhase.Orbiting) return@LaunchedEffect
                    orbitProgress = (i.toFloat() / steps.toFloat()).coerceIn(0f, 1f)
                    delay(tickMs.toLong())
                }
                if (phase == CapturePhase.Orbiting) {
                    phase = CapturePhase.AnchorLocked
                }
            }
            CapturePhase.AnchorLocked -> {
                statusText = if (supplementCapture) "补拍完成，将合并原照片重新建模" else "照片采集完成；实际视角覆盖将由后端检查"
                orbitProgress = 1f
            }
            CapturePhase.Generating -> {
                statusText = "生成 3D 模型中…"
            }
            CapturePhase.Done -> {
                statusText = "生成完成"
            }
        }
    }

    LaunchedEffect(phase, snapshotProvider) {
        if (phase != CapturePhase.Orbiting) return@LaunchedEffect
        while (phase == CapturePhase.Orbiting) {
            snapshotProvider?.invoke()?.let { frame ->
                val dataUrl = bitmapToJpegDataUrl(frame)
                if (dataUrl.isNotBlank() && capturedFrameDataUrls.size < 180) {
                    // Preserve the guided first frame: it defines the target region.
                    capturedFrameDataUrls += dataUrl
                }
            }
            delay(300)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LingqiColors.Background)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            com.zero.profile001.ui.util.PageBackHeader(onBack, if (supplementCapture) "补拍缺失视角" else "3D 拍摄")
            if (phase == CapturePhase.Idle || phase == CapturePhase.AimingAnchor) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(enabled = !supplementCapture, onClick = { captureMode = "orbit" }) {
                        Text(if (captureMode == "orbit") "✓ 手机绕拍" else "手机绕拍")
                    }
                    TextButton(enabled = !supplementCapture, onClick = { captureMode = "turntable" }) {
                        Text(if (captureMode == "turntable") "✓ 转台拍摄" else "转台拍摄")
                    }
                }
                Text(if (supplementCapture) "补拍沿用原拍摄模式；更换场景请重新拍摄。" else if (captureMode == "turntable") "固定手机，转动物体；目标完整放进框内，建模时先去背景。" else "物体保持不动，拿手机缓慢环绕。", fontSize = 12.sp)
            }
            Box(
                modifier = Modifier
                    .weight(6.8f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                CameraArea(
                    statusText = statusText,
                    phase = phase,
                    orbitProgress = orbitProgress,
                    cameraStarted = cameraStarted,
                    onStartOrbit = {
                        if (phase == CapturePhase.AimingAnchor) {
                            val retained = if (supplementCapture) retainFramesForSupplement(capturedFrameDataUrls) else emptyList()
                            capturedFrameDataUrls.clear()
                            capturedFrameDataUrls.addAll(retained)
                            lastModelingRequest = null
                            latestModelingResult = null
                            modelingError = null
                            phase = CapturePhase.Orbiting
                        }
                    },
                    onEnterModeling = { showModelingWorkspace = true }
                    ,
                    onSnapshotProviderReady = { provider -> snapshotProvider = provider }
                )
            }

            Box(
                modifier = Modifier
                    .weight(3.2f)
                    .fillMaxWidth()
            ) {
                SidePanel(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    onStartScan = {
                        if (phase != CapturePhase.Orbiting && phase != CapturePhase.Generating) {
                            if (phase != CapturePhase.AimingAnchor) supplementCapture = false
                            val hasPermission =
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                            if (hasPermission) {
                                cameraStarted = true
                                phase = CapturePhase.AimingAnchor
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    },
                    onGenerateModel = {
                        if (phase == CapturePhase.AnchorLocked) {
                            submitModelingRequest(currentModelingRequest())
                        }
                    },
                    onImportManual = { manualPickerLauncher.launch("*/*") },
                    uploadMessage = selectedFileName,
                    phase = phase,
                    onEnterModeling = { showModelingWorkspace = true }
                )
            }
        }

    }
}

@Composable
private fun ModelingInterfaceScreen(
    onBack: () -> Unit,
    onBackHome: () -> Unit,
    isLoading: Boolean,
    progressText: String,
    result: ThreeDModelingResult?,
    errorText: String?,
    onRetry: () -> Unit,
    canSupplement: Boolean = false,
    onCapture: (Boolean) -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pointCloudOnly = result?.meshAsset?.let { it.faces.isEmpty() && it.pointCloud.isNotEmpty() } == true
    var renderMode by remember(result?.reconstructionId, pointCloudOnly) {
        mutableStateOf(if (pointCloudOnly) RenderMode3D.PointCloud else RenderMode3D.Solid)
    }
    var selectedAnchorIndex by remember(result) { mutableIntStateOf(0) }
    var currentStepIndex by remember(result) { mutableIntStateOf(0) }
    var showMetaInfo by remember(result?.reconstructionId) {
        mutableStateOf(result?.meshAsset?.archetype == "colmap_dense_mesh")
    }
    var learningMode by remember { mutableStateOf(true) }

    val yawAnim = remember { Animatable(24f) }
    val pitchAnim = remember { Animatable(18f) }
    val zoomAnim = remember { Animatable(1.05f) }

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.CHINA
                ttsReady = true
            }
        }
        instance
    }
    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    val anchors = result?.interactiveAnchors.orEmpty()
    val safeAnchorIndex = if (anchors.isEmpty()) -1 else selectedAnchorIndex.coerceIn(0, anchors.lastIndex)
    val activeAnchor = anchors.getOrNull(safeAnchorIndex)

    fun flyToAnchor(idx: Int) {
        val target = anchors.getOrNull(idx) ?: return
        selectedAnchorIndex = idx
        currentStepIndex = 0
        scope.launch {
            launch {
                yawAnim.animateTo(
                    target.nbv.yaw.toFloat(),
                    animationSpec = tween(520, easing = FastOutSlowInEasing)
                )
            }
            launch {
                pitchAnim.animateTo(
                    target.nbv.pitch.toFloat().coerceIn(-35f, 55f),
                    animationSpec = tween(520, easing = FastOutSlowInEasing)
                )
            }
            launch {
                zoomAnim.animateTo(
                    1.22f,
                    animationSpec = tween(520, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("返回", color = Color.White, fontSize = 13.sp)
                    }
                    Button(
                        onClick = onBackHome,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("主页", color = Color.White, fontSize = 13.sp)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = result?.deviceName ?: "3D 智能说明书",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (result != null) {
                        Text(
                            text = if (result.isTemplatePreview) {
                                "模板预览 · ${result.gaussianCountText} · ${result.anchorCount} 个示意位置"
                            } else {
                                "${result.gaussianCountText} · ${result.anchorCount} 个 3D 锚点"
                            },
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
                TextButton(onClick = { showMetaInfo = !showMetaInfo }) {
                    Text(
                        text = if (showMetaInfo) "收起参数" else "模型参数",
                        color = Color(0xFF93C5FD),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (!isLoading && (result != null || errorText != null)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onCapture(true) }, enabled = canSupplement, modifier = Modifier.weight(1f)) {
                        Text("补拍缺失视角")
                    }
                    TextButton(onClick = { onCapture(false) }) { Text("重新拍摄") }
                }
                Text("补拍会保留原照片；物体移动、翻面或更换后请选择重新拍摄。", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                Spacer(modifier = Modifier.height(8.dp))
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = Color(0xFF86EFAC))
                            Text(
                                text = progressText,
                                fontSize = 15.sp,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
                result != null -> {
                    // 渲染模式切换与视角工具栏
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RenderMode3D.entries.filter { !pointCloudOnly || it == RenderMode3D.PointCloud }.forEach { mode ->
                                val active = mode == renderMode
                                Surface(
                                    onClick = { renderMode = mode },
                                    color = if (active) Color(0xFF0284C7) else Color(0xFF1E293B),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (active) Color(0xFF38BDF8) else Color(0xFF334155))
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = {
                                    scope.launch {
                                        launch { yawAnim.animateTo(24f, tween(400)) }
                                        launch { pitchAnim.animateTo(18f, tween(400)) }
                                        launch { zoomAnim.animateTo(1.05f, tween(400)) }
                                    }
                                },
                                color = Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, Color(0xFF334155))
                            ) {
                                Text(
                                    text = "复位视角",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                onClick = { learningMode = !learningMode },
                                color = if (learningMode) Color(0xFF15803D) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (learningMode) Color(0xFF4ADE80) else Color(0xFF334155))
                            ) {
                                Text(
                                    text = if (learningMode) "学习模式:开" else "学习模式:关",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (showMetaInfo) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(result.pointSummaryText, color = Color(0xFFBBF7D0), fontSize = 12.sp)
                                Text("模型产物：${result.modelUrl ?: "离线资产"}", color = Color(0xFF93C5FD), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 主 3D 交互画布
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0B1120))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    ) {
                        Interactive3DModelCanvas(
                            meshAsset = result.meshAsset,
                            anchors = anchors,
                            selectedAnchorIndex = safeAnchorIndex,
                            renderMode = renderMode,
                            yawDeg = yawAnim.value,
                            pitchDeg = pitchAnim.value,
                            zoom = zoomAnim.value,
                            onOrbitDelta = { dyaw, dpitch ->
                                scope.launch {
                                    yawAnim.snapTo(yawAnim.value + dyaw)
                                    pitchAnim.snapTo((pitchAnim.value + dpitch).coerceIn(-45f, 65f))
                                }
                            },
                            onZoomFactor = { factor ->
                                scope.launch {
                                    zoomAnim.snapTo((zoomAnim.value * factor).coerceIn(0.6f, 2.5f))
                                }
                            },
                            onSelectAnchor = { idx -> flyToAnchor(idx) },
                            modifier = Modifier.fillMaxSize()
                        )

                        // 左上角视角状态提示
                        Surface(
                            color = Color(0xAA0F172A),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "Yaw ${yawAnim.value.roundToInt()}° · Pitch ${pitchAnim.value.roundToInt()}° · ${String.format(Locale.US, "%.1fx", zoomAnim.value)}",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        // 右上角手势引导提示
                        Surface(
                            color = Color(0xAA0F172A),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "单指旋转 · 双指缩放 · 点击锚点运镜",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 控件快速选择条（点击飞向最佳视角）
                    if (anchors.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(anchors) { idx, anchor ->
                                val selected = idx == safeAnchorIndex
                                Surface(
                                    onClick = { flyToAnchor(idx) },
                                    color = if (selected) Color(0xFF166534) else Color(0xFF1E293B),
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) Color(0xFF4ADE80) else Color(0xFF334155)
                                    )
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${anchor.controlName}",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 底部学习模式 / 控件详解面板
                    if (learningMode && activeAnchor != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val steps = activeAnchor.steps.ifEmpty {
                            listOf(activeAnchor.description.ifBlank { "点击并操作「${activeAnchor.controlName}」完成对应功能。" })
                        }
                        val stepIdx = currentStepIndex.coerceIn(0, steps.lastIndex)
                        val stepText = steps[stepIdx]

                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFF334155)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${activeAnchor.module} · ${activeAnchor.controlName}",
                                            color = Color(0xFF4ADE80),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${if (activeAnchor.source == "template_preview") "模板推荐视角" else "推荐视角"} Yaw ${activeAnchor.nbv.yaw.roundToInt()}° / Pitch ${activeAnchor.nbv.pitch.roundToInt()}° · 来源: ${when (activeAnchor.source) { "triangulated" -> "实拍多视角三角化"; "template_preview" -> "模板示意位置（非实物测量）"; else -> "3D空间锚点" }}",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = { flyToAnchor(safeAnchorIndex) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("最佳视角", color = Color.White, fontSize = 11.sp)
                                        }
                                        Button(
                                            onClick = {
                                                if (ttsReady) {
                                                    tts.speak(
                                                        "${activeAnchor.controlName}，第${stepIdx + 1}步：$stepText",
                                                        TextToSpeech.QUEUE_FLUSH,
                                                        null,
                                                        "3d_step_$stepIdx"
                                                    )
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("语音播报", color = Color.White, fontSize = 11.sp)
                                        }
                                    }
                                }

                                if (activeAnchor.spatialDescription.isNotBlank()) {
                                    Text(
                                        text = "空间位置：${activeAnchor.spatialDescription}",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = "步骤 ${stepIdx + 1}/${steps.size}：$stepText",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            onClick = { if (stepIdx > 0) currentStepIndex = stepIdx - 1 },
                                            enabled = stepIdx > 0
                                        ) {
                                            Text("上一步", fontSize = 12.sp)
                                        }
                                        TextButton(
                                            onClick = {
                                                if (stepIdx < steps.lastIndex) {
                                                    currentStepIndex = stepIdx + 1
                                                } else if (safeAnchorIndex < anchors.lastIndex) {
                                                    flyToAnchor(safeAnchorIndex + 1)
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = if (stepIdx < steps.lastIndex) "下一步" else if (safeAnchorIndex < anchors.lastIndex) "下一控件" else "已完成",
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    TextButton(onClick = onRetry) {
                                        Text("重新建模", color = Color(0xFF93C5FD), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(16.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = errorText ?: "暂无建模结果，请先返回上一页执行生成",
                                fontSize = 15.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onRetry,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("重试生成", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraArea(
    statusText: String,
    phase: CapturePhase,
    orbitProgress: Float,
    cameraStarted: Boolean,
    onStartOrbit: () -> Unit,
    onEnterModeling: () -> Unit,
    onSnapshotProviderReady: ((() -> Bitmap?) -> Unit)? = null
) {
    var frozenFrame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var latestLiveFrame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var snapshotProvider by remember { mutableStateOf<(() -> Bitmap?)?>(null) }
    val freezeCamera = phase == CapturePhase.Generating

    LaunchedEffect(cameraStarted, freezeCamera, snapshotProvider) {
        while (cameraStarted && !freezeCamera) {
            val frame = snapshotProvider?.invoke()
            if (frame != null) {
                latestLiveFrame = frame.asImageBitmap()
            }
            delay(120)
        }
    }

    LaunchedEffect(freezeCamera, snapshotProvider, cameraStarted) {
        if (freezeCamera && cameraStarted && frozenFrame == null) {
            frozenFrame = snapshotProvider?.invoke()?.asImageBitmap() ?: latestLiveFrame
        }
        if (!freezeCamera) {
            frozenFrame = null
        }
    }
    LaunchedEffect(snapshotProvider) {
        snapshotProvider?.let { onSnapshotProviderReady?.invoke(it) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RectangleShape)
    ) {
        if (cameraStarted) {
            if (freezeCamera) {
                if (frozenFrame != null) {
                    Image(
                        bitmap = frozenFrame!!,
                        contentDescription = "冻结画面",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF1F2937))
                    )
                }
            } else {
                ModelingCameraPreview(
                    modifier = Modifier
                        .fillMaxSize(),
                    onSnapshotProviderReady = { provider -> snapshotProvider = provider }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFD1FAE5),
                                Color(0xFFECFDF5),
                                Color(0xFFE5E7EB)
                            )
                        )
                    )
            )
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x3316A34A),
                            Color.Transparent
                        )
                    )
                )
        )

        Box(
            modifier = Modifier
                .padding(24.dp)
                .matchParentSize()
        ) {
            CornerBracket(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(40.dp),
                alignTop = true,
                alignLeft = true
            )
            CornerBracket(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(40.dp),
                alignTop = true,
                alignLeft = false
            )
            CornerBracket(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(40.dp),
                alignTop = false,
                alignLeft = true
            )
            CornerBracket(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(40.dp),
                alignTop = false,
                alignLeft = false
            )
        }

        if (phase == CapturePhase.AimingAnchor && latestLiveFrame != null) {
            val captured = latestLiveFrame!!
            Canvas(Modifier.matchParentSize()) {
                val scale = minOf(size.width / captured.width, size.height / captured.height)
                val frameW = captured.width * scale
                val frameH = captured.height * scale
                val left = (size.width - frameW) / 2f
                val top = (size.height - frameH) / 2f
                drawRect(Color(0xFF86EFAC),
                    topLeft = Offset(left + frameW * .25f, top + frameH * .20f),
                    size = androidx.compose.ui.geometry.Size(frameW * .50f, frameH * .60f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
            }
        }

        StatusPill(
            text = statusText,
            phase = phase,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 24.dp, top = 40.dp)
        )

        CaptureGuideOverlay(
            phase = phase,
            orbitProgress = orbitProgress,
            onStartOrbit = onStartOrbit,
            modifier = Modifier
                .align(Alignment.Center)
        )

        if (phase == CapturePhase.Generating) {
            GeneratingOverlay(modifier = Modifier.matchParentSize())
        }
    }
}

@Composable
private fun CornerBracket(
    modifier: Modifier,
    alignTop: Boolean,
    alignLeft: Boolean
) {
    alignTop
    alignLeft
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Transparent)
    )
}

@Composable
internal fun ModelingCameraPreview(
    modifier: Modifier = Modifier,
    onSnapshotProviderReady: (((() -> Bitmap?) -> Unit))? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@Runnable
            bindCameraUseCases(context, lifecycleOwner, cameraProvider, previewView)
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching {
                val provider = cameraProviderFuture.get()
                provider.unbindAll()
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { previewView }
    )
    LaunchedEffect(previewView) {
        onSnapshotProviderReady?.invoke { captureStreamingCameraFrame(previewView) }
    }
}

private fun bindCameraUseCases(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    cameraProvider: ProcessCameraProvider,
    previewView: PreviewView
) {
    context
    val preview = CameraPreviewUseCase.Builder().build().also {
        it.setSurfaceProvider(previewView.surfaceProvider)
    }
    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

    try {
        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(
            lifecycleOwner,
            cameraSelector,
            preview
        )
    } catch (_: Exception) {
    }
}

@Composable
private fun StatusPill(
    text: String,
    phase: CapturePhase,
    modifier: Modifier = Modifier
) {
    val (bg, fg, dot) = when (phase) {
        CapturePhase.Orbiting -> Triple(Color(0xFFFFEDD5), Color(0xFF9A3412), Color(0xFFF97316))
        CapturePhase.AnchorLocked -> Triple(Color(0xFFECFDF5), Color(0xFF065F46), Color(0xFF22C55E))
        CapturePhase.Generating -> Triple(Color(0xFFEFF6FF), Color(0xFF1D4ED8), Color(0xFF3B82F6))
        CapturePhase.Done -> Triple(Color(0xFFF0FDF4), Color(0xFF065F46), Color(0xFF22C55E))
        CapturePhase.Idle -> Triple(Color(0xFFF3F4F6), Color(0xFF374151), Color(0xFF9CA3AF))
        CapturePhase.AimingAnchor -> Triple(Color(0xFFF3F4F6), Color(0xFF374151), Color(0xFF22C55E))
    }

    val infinite = rememberInfiniteTransition(label = "status")
    val pulse = if (phase == CapturePhase.Orbiting) {
        infinite.animateFloat(
            initialValue = 0.75f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        ).value
    } else 1f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg.copy(alpha = 0.92f))
            .border(1.dp, dot.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                        alpha = pulse
                    }
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Text(
                text = text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

@Composable
private fun CaptureGuideOverlay(
    phase: CapturePhase,
    orbitProgress: Float,
    onStartOrbit: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (phase == CapturePhase.Done) return
    if (phase == CapturePhase.Generating) return

    val infinite = rememberInfiniteTransition(label = "guide")
    val pulse = infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    ).value

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        AnchorReticle(
            modifier = Modifier
                .size(78.dp)
                .graphicsLayer {
                    val s = if (phase == CapturePhase.AimingAnchor) pulse else 1f
                    scaleX = s
                    scaleY = s
                    alpha = 0.95f
                }
        )
        if (phase == CapturePhase.Orbiting) {
            OrbitProgressRing(
                progress = orbitProgress,
                modifier = Modifier.size(120.dp)
            )
        }
        if (phase == CapturePhase.AimingAnchor) {
            Button(
                onClick = onStartOrbit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF22C55E),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .height(38.dp)
            ) {
                Text(text = "开始采集", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun AnchorReticle(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val rOuter = size.minDimension / 2f
        val rInner = rOuter * 0.58f

        drawCircle(
            color = Color.White.copy(alpha = 0.16f),
            radius = rOuter
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = rInner
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.92f),
            radius = rOuter * 0.075f,
            center = center
        )

        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = rOuter * 0.08f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val gap = rOuter * 0.35f
        val arm = rOuter * 0.45f
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = androidx.compose.ui.geometry.Offset(center.x - gap - arm, center.y),
            end = androidx.compose.ui.geometry.Offset(center.x - gap, center.y),
            strokeWidth = stroke.width,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = androidx.compose.ui.geometry.Offset(center.x + gap, center.y),
            end = androidx.compose.ui.geometry.Offset(center.x + gap + arm, center.y),
            strokeWidth = stroke.width,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = androidx.compose.ui.geometry.Offset(center.x, center.y - gap - arm),
            end = androidx.compose.ui.geometry.Offset(center.x, center.y - gap),
            strokeWidth = stroke.width,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = androidx.compose.ui.geometry.Offset(center.x, center.y + gap),
            end = androidx.compose.ui.geometry.Offset(center.x, center.y + gap + arm),
            strokeWidth = stroke.width,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
private fun OrbitProgressRing(
    progress: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.09f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val pad = stroke.width / 2f + 2f
        val diameter = size.minDimension - pad * 2
        val topLeft = androidx.compose.ui.geometry.Offset(pad, pad)
        val arcSize = androidx.compose.ui.geometry.Size(diameter, diameter)

        drawArc(
            color = Color.White.copy(alpha = 0.20f),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )

        val sweep = (progress.coerceIn(0f, 1f) * 360f)
        drawArc(
            color = Color(0xFF22C55E).copy(alpha = 0.95f),
            startAngle = -90f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
    }
}

@Composable
private fun GeneratingOverlay(
    modifier: Modifier = Modifier
) {
    val gifResId = R.raw.free_wrench_animation_4096x4096
    var blockCameraPreview by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(5_000)
        blockCameraPreview = true
    }

    Box(
        modifier = modifier.background(
            if (blockCameraPreview) Color.Black else Color.Black.copy(alpha = 0.20f)
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Spacer(modifier = Modifier.weight(1f))

            if (gifResId != 0) {
                AndroidView(
                    modifier = Modifier.size(240.dp),
                    factory = { ctx ->
                        RawGifMovieView(ctx).apply { setGifRawRes(gifResId) }
                    }
                )
            } else {
                val infinite = rememberInfiniteTransition(label = "gen_fallback")
                val shimmer = infinite.animateFloat(
                    initialValue = 0.30f,
                    targetValue = 0.75f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 900, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "shimmer"
                ).value
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = shimmer))
                )
            }

            Text(
                text = "正在重建模型并拆分控件...",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "请稍候，完成后将进入模型查看",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.82f)
            )

            Spacer(modifier = Modifier.weight(1.2f))
        }
    }
}

@Composable
private fun RealtimeFullCameraScreen(
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit
) {
    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) {
            onRequestCameraPermission()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasCameraPermission) {
            RealtimeCameraPreview(modifier = Modifier.fillMaxSize())
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "实时模式需要相机权限",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 14.sp
                )
            }
        }

        RealtimeWrenchLoadingOverlay(
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun RealtimeWrenchLoadingOverlay(
    modifier: Modifier = Modifier
) {
    val gifResId = R.raw.free_wrench_animation_4096x4096

    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 60.dp)
        ) {
            Spacer(modifier = Modifier.weight(1f))
            AndroidView(
                modifier = Modifier.size(220.dp),
                factory = { ctx ->
                    RawGifMovieView(ctx).apply { setGifRawRes(gifResId) }
                }
            )
            Text(
                text = "加载中...",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun BlackDimMaskOverlay(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color.White)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    )
}

private class RawGifMovieView(context: Context) : View(context) {
    private var movie: Movie? = null
    private var startMs: Long = 0L

    fun setGifRawRes(resId: Int) {
        movie = runCatching {
            context.resources.openRawResource(resId).use { input ->
                Movie.decodeStream(input)
            }
        }.getOrNull()
        startMs = 0L
        invalidate()
    }

    override fun onDraw(canvas: AndroidCanvas) {
        super.onDraw(canvas)
        val m = movie ?: return

        val viewW = width.toFloat().coerceAtLeast(1f)
        val viewH = height.toFloat().coerceAtLeast(1f)
        val mw = (m.width().takeIf { it > 0 } ?: 1).toFloat()
        val mh = (m.height().takeIf { it > 0 } ?: 1).toFloat()

        val scale = minOf(viewW / mw, viewH / mh)
        val dx = (viewW - mw * scale) / 2f
        val dy = (viewH - mh * scale) / 2f

        val now = SystemClock.uptimeMillis()
        if (startMs == 0L) startMs = now
        val duration = (m.duration().takeIf { it > 0 } ?: 1000)
        val rel = ((now - startMs) % duration).toInt()
        m.setTime(rel)

        canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)
        m.draw(canvas, 0f, 0f)
        canvas.restore()

        invalidate()
    }
}

@Composable
private fun SidePanel(
    modifier: Modifier = Modifier,
    onStartScan: () -> Unit,
    onGenerateModel: () -> Unit,
    onImportManual: () -> Unit,
    uploadMessage: String?,
    phase: CapturePhase,
    onEnterModeling: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .padding(top = 8.dp, bottom = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "导入选项",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF064E3B)
                    )
                    Text(
                        text = "选定拍摄模式并完成采集后即可建模。导入说明书可补充操作讲解。",
                        fontSize = 13.sp,
                        color = Color(0xB7064E3B),
                        lineHeight = 18.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFEFFDF5))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "3D",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF065F46)
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onStartScan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(20.dp)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFC8E6C9),
                        contentColor = Color(0xFF1B5E20)
                    )
                ) {
                    Text(
                        text = when (phase) {
                            CapturePhase.AimingAnchor -> "对准中…"
                            CapturePhase.Orbiting -> "环绕中…"
                            CapturePhase.Generating -> "生成中…"
                            CapturePhase.AnchorLocked -> "重新采集"
                            else -> "开始采集"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = onImportManual,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(20.dp)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFC8E6C9),
                        contentColor = Color(0xFF1B5E20)
                    )
                ) {
                    Text(
                        text = "导入说明书",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (phase == CapturePhase.AnchorLocked) {
                    Button(
                        onClick = onGenerateModel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(20.dp)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFC8E6C9),
                            contentColor = Color(0xFF1B5E20)
                        )
                    ) {
                        Text(
                            text = "生成 3D 模型",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (phase == CapturePhase.Done) {
                    Button(
                        onClick = onEnterModeling,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(20.dp)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF16A34A),
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = "进入 3D 建模工作区",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp)),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF0FDF4),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "提示",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF065F46)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        HintBullet(text = "保持设备居中，移动速度均匀。")
                        HintBullet(text = "每个面停留 2～3 秒，保证识别稳定。")
                        HintBullet(text = "录入完成后进入 3D 模式。")
                    }
                }
            }
        }

        if (uploadMessage != null) {
            Box(
                modifier = Modifier
                    .padding(top = 16.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0x1910B981))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = uploadMessage,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF065F46)
                )
            }
        }
    }
}

@Composable
private fun HintBullet(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(Color(0xFF16A34A))
        )
        Text(
            text = text,
            fontSize = 13.sp,
            color = Color(0xB7064E3B)
        )
    }
}

private fun resolveFileName(context: Context, uri: Uri): String? {
    var cursor: Cursor? = null
    return try {
        cursor = context.contentResolver.query(uri, null, null, null, null)
        if (cursor != null && cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) cursor.getString(index) else null
        } else null
    } finally {
        cursor?.close()
    }
}

private fun bitmapToJpegDataUrl(bitmap: Bitmap): String {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    return "data:image/jpeg;base64,$b64"
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

