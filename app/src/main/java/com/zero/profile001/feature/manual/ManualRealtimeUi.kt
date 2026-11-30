package com.zero.profile001

/** 手册实时展示子模块：负责实时页面布局、涂鸦圈选与交互入口编排。 */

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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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

@Composable
fun ManualPortraitShowcase(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    detectedDeviceName: String,
    previewUri: Uri?,
    useLiveCamera: Boolean,
    liveCameraGranted: Boolean,
    onRequestCameraPermission: () -> Unit,
    functions: List<String>,
    messages: List<ChatMessage>,
    onFunctionClick: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    showLoading: Boolean,
    onDismissLoading: () -> Unit,
    onEnterLoadingScreen: () -> Unit,
    onOpenDetail: (String) -> Unit,
    voiceInputText: String,
    onSnapshotProviderReady: (((() -> Bitmap?) -> Unit))? = null,
    onDoodleBoundingBoxChanged: ((List<Float>?) -> Unit)? = null,
    onMicClick: () -> Unit,
    onRecordClick: () -> Unit,
    trackingRunning: Boolean = false,
    currentTrackingControl: StructuredControl? = null,
    trackingFrame: TrackingFrameResult? = null,
    trackingStatusText: String = "",
    controlsList: List<StructuredControl> = emptyList(),
    currentStepIndex: Int = 0,
    onSelectControlForTracking: ((StructuredControl) -> Unit)? = null,
    onStepChange: ((Int) -> Unit)? = null,
    onTapCameraRelocalize: ((Float, Float) -> Unit)? = null,
    onSpeakStep: ((String) -> Unit)? = null
) {
    BackHandler(enabled = useLiveCamera) {
        onBack()
    }

    val messagePreview = messages.lastOrNull { !it.fromUser }?.content
        ?: trackingStatusText.ifBlank { "未识别任何设备" }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var realtimePaused by remember { mutableStateOf(false) }
    var frozenFrame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var latestLiveFrame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var snapshotProvider by remember { mutableStateOf<(() -> Bitmap?)?>(null) }
    var doodleEnabled by remember { mutableStateOf(false) }
    val doodleLines = remember { mutableStateListOf<List<Offset>>() }
    var activeDoodleLine by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var sidePanelExpanded by remember { mutableStateOf(false) }
    val showLoadingOverlay = showLoading
    val pulseTransition = rememberInfiniteTransition(label = "sam2-reticle")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sam2-pulse"
    )
    LaunchedEffect(snapshotProvider) {
        val provider = snapshotProvider ?: return@LaunchedEffect
        onSnapshotProviderReady?.invoke(provider)
    }

    LaunchedEffect(useLiveCamera, liveCameraGranted, showLoadingOverlay, snapshotProvider) {
        while (useLiveCamera && liveCameraGranted && !showLoadingOverlay) {
            val frame = snapshotProvider?.invoke()
            if (frame != null) {
                latestLiveFrame = frame.asImageBitmap()
            }
            delay(120)
        }
    }

    LaunchedEffect(showLoadingOverlay, liveCameraGranted, snapshotProvider) {
        if (showLoadingOverlay && useLiveCamera && liveCameraGranted) {
            val snap = snapshotProvider?.invoke()?.asImageBitmap()
            frozenFrame = snap ?: latestLiveFrame
            realtimePaused = frozenFrame != null
        } else {
            realtimePaused = false
            frozenFrame = null
        }
    }

    LaunchedEffect(doodleLines, activeDoodleLine, canvasSize, doodleEnabled) {
        if (!doodleEnabled || canvasSize.width <= 1 || canvasSize.height <= 1) {
            onDoodleBoundingBoxChanged?.invoke(null)
            return@LaunchedEffect
        }
        val allLines = if (activeDoodleLine.isEmpty()) doodleLines else doodleLines + listOf(activeDoodleLine)
        val allPoints = allLines.flatten()
        if (allPoints.isEmpty()) {
            onDoodleBoundingBoxChanged?.invoke(null)
            return@LaunchedEffect
        }
        val minX = allPoints.minOf { it.x }.coerceIn(0f, canvasSize.width.toFloat())
        val maxX = allPoints.maxOf { it.x }.coerceIn(0f, canvasSize.width.toFloat())
        val minY = allPoints.minOf { it.y }.coerceIn(0f, canvasSize.height.toFloat())
        val maxY = allPoints.maxOf { it.y }.coerceIn(0f, canvasSize.height.toFloat())
        if ((maxX - minX) < 6f || (maxY - minY) < 6f) {
            onDoodleBoundingBoxChanged?.invoke(null)
            return@LaunchedEffect
        }
        onDoodleBoundingBoxChanged?.invoke(
            listOf(
                minX / canvasSize.width,
                minY / canvasSize.height,
                maxX / canvasSize.width,
                maxY / canvasSize.height
            )
        )
    }

    Column(modifier = modifier) {
        Card(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFEDF0EE))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFE5E7E7))
                    .onSizeChanged { canvasSize = it }
            ) {
                if (useLiveCamera) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .zIndex(120f)
                            .align(Alignment.TopStart)
                            .padding(start = 6.dp, top = 6.dp)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "返回",
                            tint = Color.White
                        )
                    }
                }

                if (useLiveCamera) {
                    if (liveCameraGranted) {
                        if (showLoadingOverlay && frozenFrame != null) {
                            Image(
                                bitmap = frozenFrame!!,
                                contentDescription = "暂停画面",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            RealtimeCameraPreview(
                                modifier = Modifier.fillMaxSize(),
                                onSnapshotProviderReady = { provider -> snapshotProvider = provider }
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "实时模式需要相机权限",
                                color = Color(0xFF374151),
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onRequestCameraPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF16A34A),
                                    contentColor = Color.White
                                )
                            ) {
                                Text("授权相机")
                            }
                        }
                    }
                } else {
                    val bitmap = rememberUriImageBitmap(uri = previewUri)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "识别画面",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        DeviceFallbackPreview(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                // 顶部状态胶囊 + 控件快速切换栏
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(
                            start = if (useLiveCamera) 50.dp else 8.dp,
                            top = 8.dp,
                            end = 8.dp
                        )
                        .zIndex(22f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.56f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        trackingRunning && (trackingFrame?.confidence ?: 0.0) > 0.1 -> Color(0xFF4ADE80)
                                        trackingRunning -> Color(0xFFFACC15)
                                        controlsList.isNotEmpty() -> Color(0xFF38BDF8)
                                        else -> Color(0xFF9CA3AF)
                                    }
                                )
                        )
                        val badgeText = when {
                            trackingRunning && currentTrackingControl != null ->
                                "$detectedDeviceName · ${currentTrackingControl.control}"
                            trackingStatusText.isNotBlank() ->
                                "$detectedDeviceName · $trackingStatusText"
                            else -> detectedDeviceName
                        }
                        Text(
                            text = badgeText,
                            fontSize = 11.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (controlsList.isNotEmpty() && onSelectControlForTracking != null) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(controlsList) { ctrl ->
                                val selected = currentTrackingControl?.control == ctrl.control
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (selected) Color(0xFF16A34A) else Color.Black.copy(alpha = 0.48f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) Color(0xFF86EFAC) else Color.White.copy(alpha = 0.28f),
                                            shape = RoundedCornerShape(999.dp)
                                        )
                                        .clickable { onSelectControlForTracking(ctrl) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = ctrl.control,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // SAM 2.1 实时分割掩码 + 脉冲靶心 + 屏幕引导线叠加层
                if (!doodleEnabled) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(7f)
                            .pointerInput(trackingRunning, onTapCameraRelocalize) {
                                detectTapGestures { offset ->
                                    if (size.width > 1 && size.height > 1) {
                                        onTapCameraRelocalize?.invoke(
                                            (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                                            (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                        )
                                    }
                                }
                            }
                    ) {
                        val frame = trackingFrame
                        if (trackingRunning && frame != null) {
                            val cx = frame.centerNormX.coerceIn(0f, 1f) * size.width
                            val cy = frame.centerNormY.coerceIn(0f, 1f) * size.height

                            // 1) SAM 2.1 分割掩码轮廓填充与描边
                            if (frame.polygonNorm.size >= 3) {
                                val path = Path().apply {
                                    val p0 = frame.polygonNorm.first()
                                    moveTo(p0.first * size.width, p0.second * size.height)
                                    for (idx in 1 until frame.polygonNorm.size) {
                                        val pt = frame.polygonNorm[idx]
                                        lineTo(pt.first * size.width, pt.second * size.height)
                                    }
                                    close()
                                }
                                drawPath(path = path, color = Color(0x4022C55E))
                                drawPath(
                                    path = path,
                                    color = Color(0xFF4ADE80),
                                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                                )
                            }

                            // 2) 目标外接框四角 L 形高光角标
                            if (frame.bboxNorm.size == 4) {
                                val x1 = frame.bboxNorm[0] * size.width
                                val y1 = frame.bboxNorm[1] * size.height
                                val x2 = frame.bboxNorm[2] * size.width
                                val y2 = frame.bboxNorm[3] * size.height
                                val cornerLen = minOf(22.dp.toPx(), maxOf(8.dp.toPx(), (x2 - x1) * 0.28f))
                                val bracketColor = Color(0xFF86EFAC)
                                val bw = 4f
                                // Top-left
                                drawLine(bracketColor, Offset(x1, y1), Offset(x1 + cornerLen, y1), bw)
                                drawLine(bracketColor, Offset(x1, y1), Offset(x1, y1 + cornerLen), bw)
                                // Top-right
                                drawLine(bracketColor, Offset(x2 - cornerLen, y1), Offset(x2, y1), bw)
                                drawLine(bracketColor, Offset(x2, y1), Offset(x2, y1 + cornerLen), bw)
                                // Bottom-left
                                drawLine(bracketColor, Offset(x1, y2 - cornerLen), Offset(x1, y2), bw)
                                drawLine(bracketColor, Offset(x1, y2), Offset(x1 + cornerLen, y2), bw)
                                // Bottom-right
                                drawLine(bracketColor, Offset(x2 - cornerLen, y2), Offset(x2, y2), bw)
                                drawLine(bracketColor, Offset(x2, y2 - cornerLen), Offset(x2, y2), bw)
                            }

                            // 3) 屏幕引导线：从底部步骤引导卡顶部指向目标中心
                            val guideStart = Offset(size.width * 0.5f, (size.height - 96.dp.toPx()).coerceAtLeast(cy))
                            val guideMid = Offset((guideStart.x + cx) * 0.5f, guideStart.y)
                            drawLine(
                                color = Color(0xCC22C55E),
                                start = guideStart,
                                end = guideMid,
                                strokeWidth = 3f,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xEE4ADE80),
                                start = guideMid,
                                end = Offset(cx, cy),
                                strokeWidth = 3.5f,
                                cap = StrokeCap.Round
                            )

                            // 4) 呼吸脉冲靶心与实心锚点
                            drawCircle(
                                color = Color(0x664ADE80),
                                radius = 22.dp.toPx() * pulseScale,
                                center = Offset(cx, cy),
                                style = Stroke(width = 3f)
                            )
                            drawCircle(
                                color = Color(0xFF22C55E),
                                radius = 10.dp.toPx(),
                                center = Offset(cx, cy),
                                style = Stroke(width = 3f)
                            )
                            drawCircle(
                                color = Color(0xFF16A34A),
                                radius = 4.5.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 2.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                        }
                    }

                    // 浮动控件名称 + 置信度标签
                    val frame = trackingFrame
                    if (trackingRunning && frame != null && currentTrackingControl != null && canvasSize.width > 1 && canvasSize.height > 1) {
                        val density = context.resources.displayMetrics.density
                        val rawXPx = (frame.centerNormX * canvasSize.width - 55f * density)
                            .coerceIn(8f * density, (canvasSize.width - 130f * density).coerceAtLeast(8f * density))
                        val rawYPx = (frame.centerNormY * canvasSize.height - 46f * density)
                            .coerceIn(48f * density, (canvasSize.height - 140f * density).coerceAtLeast(48f * density))
                        Box(
                            modifier = Modifier
                                .offset(
                                    x = (rawXPx / density).dp,
                                    y = (rawYPx / density).dp
                                )
                                .zIndex(15f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xDD14532D))
                                .border(1.dp, Color(0xFF4ADE80), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${currentTrackingControl.control} ${(frame.confidence * 100).roundToInt()}%",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                if (doodleEnabled) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(8f)
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activeDoodleLine = listOf(offset)
                                    },
                                    onDrag = { change, _ ->
                                        activeDoodleLine = activeDoodleLine + change.position
                                    },
                                    onDragEnd = {
                                        if (activeDoodleLine.size > 1) {
                                            doodleLines.add(activeDoodleLine)
                                        }
                                        activeDoodleLine = emptyList()
                                    }
                                )
                            }
                    ) {
                        val allLines = if (activeDoodleLine.isEmpty()) doodleLines else doodleLines + listOf(activeDoodleLine)
                        allLines.forEach { line ->
                            for (i in 1 until line.size) {
                                drawLine(
                                    color = Color(0xFF22C55E),
                                    start = line[i - 1],
                                    end = line[i],
                                    strokeWidth = 6f
                                )
                            }
                        }
                    }
                }

                ManualAiSidePanel(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .width(if (sidePanelExpanded) 210.dp else 64.dp)
                        .zIndex(30f),
                    expanded = sidePanelExpanded,
                    onToggleExpand = { sidePanelExpanded = !sidePanelExpanded },
                    messagePreview = messagePreview,
                    onEnterLoadingScreen = onEnterLoadingScreen,
                    onOpenDetail = onOpenDetail
                )

                if (showLoadingOverlay) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(80f)
                    ) {
                        RealtimeWrenchLoadingOverlay(modifier = Modifier.fillMaxSize())
                        TextButton(
                            onClick = onDismissLoading,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .zIndex(82f)
                        ) {
                            Text("隐藏", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                // 底部操作步骤引导卡片 + 底部控制栏
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                        .zIndex(30f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (currentTrackingControl != null) {
                        val steps = currentTrackingControl.steps.ifEmpty {
                            listOf(currentTrackingControl.description.ifBlank { "请对准目标控件进行操作" })
                        }
                        val safeIdx = currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
                        val stepText = steps.getOrNull(safeIdx).orEmpty()
                        Card(
                            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xE8FFFFFF)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${currentTrackingControl.module} · ${currentTrackingControl.control}（步骤 ${safeIdx + 1}/${steps.size}）",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF15803D),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stepText,
                                        fontSize = 11.sp,
                                        color = Color(0xFF1F2937),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (steps.size > 1 && onStepChange != null) {
                                    TextButton(
                                        onClick = { onStepChange((safeIdx - 1).coerceAtLeast(0)) },
                                        enabled = safeIdx > 0,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("上一步", fontSize = 10.sp)
                                    }
                                    TextButton(
                                        onClick = { onStepChange((safeIdx + 1).coerceAtMost(steps.lastIndex)) },
                                        enabled = safeIdx < steps.lastIndex,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("下一步", fontSize = 10.sp)
                                    }
                                }
                                if (onSpeakStep != null && stepText.isNotBlank()) {
                                    TextButton(
                                        onClick = { onSpeakStep(stepText) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("播报", fontSize = 10.sp, color = Color(0xFF16A34A))
                                    }
                                }
                            }
                        }
                    }

                    ManualBottomControlBar(
                        modifier = Modifier.widthIn(max = 270.dp),
                        voiceInputText = voiceInputText,
                        onMicClick = { onMicClick() },
                        onRebuildClick = onEnterLoadingScreen,
                        onDoodleClick = {
                            doodleEnabled = !doodleEnabled
                            if (!doodleEnabled) {
                                doodleLines.clear()
                                activeDoodleLine = emptyList()
                                onDoodleBoundingBoxChanged?.invoke(null)
                            }
                        },
                        onScreenshotClick = {
                            val snap = snapshotProvider?.invoke()
                            if (snap != null) {
                                val ok = saveBitmapToGallery(context, snap)
                                Toast.makeText(
                                    context,
                                    if (ok) "截图已保存到相册" else "截图保存失败",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(context, "当前画面不可截图", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onRecordClick = { onRecordClick() }
                    )
                }
            }
        }
    }
}

