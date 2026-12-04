package com.zero.profile001

import com.zero.profile001.ui.theme.LingqiColors

/** 手册功能面板：组织导入入口、功能清单与左右侧信息区。 */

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
import com.zero.profile001.data.LocalAppStore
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
fun IllustrationsPanel(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "插图",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF064E3B)
                )
                Text(
                    text = "建议拍摄：说明书页面、包装铭牌、按键布局等",
                    fontSize = 11.sp,
                    color = Color(0xFF6B7280),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        val context = LocalContext.current
        val store = remember(context) { LocalAppStore(context) }
        val recentUris = remember {
            val media = store.getRecentMedia()
                .mapNotNull { runCatching { Uri.parse(it.uri) }.getOrNull() }
            val fallback = store.getDevices()
                .mapNotNull { it.manualUri }
                .mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
            (media + fallback).distinct().take(6)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (recentUris.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .width(260.dp)
                            .height(84.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F4F6))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("暂无最近导入", fontSize = 12.sp, color = Color(0xFF374151), fontWeight = FontWeight.SemiBold)
                            Text("导入后会在这里显示缩略图，方便快速确认内容。", fontSize = 11.sp, color = Color(0xFF6B7280))
                        }
                    }
                }
            } else {
                items(recentUris) { uri ->
                    val bmp = rememberUriImageBitmap(uri)
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = null,
                            modifier = Modifier
                                .width(150.dp)
                                .height(84.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .width(150.dp)
                                .height(84.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFE5E7EB))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ImportOptionsPanel(
    modifier: Modifier = Modifier,
    selectedCount: Int,
    analyzeStatus: String,
    onShootPhoto: () -> Unit,
    onShootVideo: () -> Unit,
    onUploadFile: () -> Unit,
    onClearSelection: () -> Unit,
    onStartAnalyze: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "导入方式",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF064E3B)
        )

        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ImportMainCard(
                modifier = Modifier.weight(1f),
                title = "直接拍摄",
                subtitle = "拍照 / 录像",
                iconRes = R.drawable.ic_import_camera,
                primaryActionLabel = "拍照",
                onPrimaryAction = onShootPhoto,
                secondaryActionLabel = "录像",
                onSecondaryAction = onShootVideo
            )
            ImportMainCard(
                modifier = Modifier.weight(1f),
                title = "上传文件",
                subtitle = "图片/PDF/视频",
                iconRes = R.drawable.ic_import_upload,
                primaryActionLabel = "选择文件",
                onPrimaryAction = onUploadFile
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (selectedCount == 0) "暂未选择文件" else "已选 $selectedCount 个",
                fontSize = 12.sp,
                color = if (selectedCount == 0) Color(0xFF9CA3AF) else Color(0xFF047857)
            )
            if (selectedCount > 0) {
                Text(
                    text = "清空",
                    fontSize = 12.sp,
                    color = Color(0xFF059669),
                    modifier = Modifier.clickable { onClearSelection() }
                )
            }
        }

        Button(
            onClick = onStartAnalyze,
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF059669),
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(10.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
        ) {
            Text(text = "开始分析", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }

        Text(
            text = analyzeStatus,
            fontSize = 11.sp,
            color = Color(0xFF047857)
        )
    }
}

@Composable
private fun ImportMainCard(
    title: String,
    subtitle: String,
    iconRes: Int,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF0FDF4))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF065F46)
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = Color(0xFF047857)
                )
            }
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(34.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ImportChip(text = primaryActionLabel, onClick = onPrimaryAction)
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                ImportChip(text = secondaryActionLabel, onClick = onSecondaryAction, outlined = true)
            }
        }
    }
}

@Composable
private fun ImportChip(
    text: String,
    onClick: () -> Unit,
    outlined: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (outlined) Color.White else Color(0xFF059669))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (outlined) Color(0xFF059669) else Color.White
        )
    }
}

@Composable
fun ManualBottomTabs(
    modifier: Modifier = Modifier,
    functions: List<String>,
    messages: List<ChatMessage>,
    onFunctionClick: (String) -> Unit,
    onSendMessage: (String) -> Unit
) {
    var tab by remember { mutableStateOf(0) } 

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        
        Row(modifier = Modifier.fillMaxWidth()) {
            ManualTab(
                text = "产品功能",
                selected = tab == 0,
                modifier = Modifier.weight(1f),
                onClick = { tab = 0 }
            )
            ManualTab(
                text = "AI对话",
                selected = tab == 1,
                modifier = Modifier.weight(1f),
                onClick = { tab = 1 }
            )
        }

        
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (tab == 0) {
                    ManualFeaturesPanel(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true),
                        functions = functions,
                        onFunctionClick = onFunctionClick
                    )
                } else {
                    ManualAiPanel(
                        modifier = Modifier.fillMaxSize(),
                        messages = messages,
                        onSendMessage = onSendMessage
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            
            .background(if (selected) LingqiColors.Primary else LingqiColors.Soft)
            .clickable { onClick() }
            .heightIn(min = 40.dp)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else Color(0xFF2E7D32)
        )
    }
}

@Composable
fun LeftPanel(
    modifier: Modifier = Modifier,
    selectedFileText: String,
    analyzeStatus: String,
    onPickFile: () -> Unit,
    onStartAnalyze: () -> Unit
) {
    Column(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(24.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "说明书分析",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF124C2E)
        )

        Text(
            text = "支持图片/PDF，自动 OCR 并分析。",
            fontSize = 14.sp,
            color = Color(0xFF6B7280)
        )

        Button(
            onClick = onPickFile,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = LingqiColors.Primary,
                contentColor = Color.White
            )
        ) {
            Text(text = "选择文件")
        }

        Text(
            text = "已选择：$selectedFileText",
            fontSize = 14.sp,
            color = Color(0xFF374151)
        )

        Button(
            onClick = onStartAnalyze,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = LingqiColors.Primary,
                contentColor = Color.White
            )
        ) {
            Text(text = "开始分析")
        }

        Text(
            text = analyzeStatus,
            fontSize = 14.sp,
            color = Color(0xFF10B981)
        )
    }
}

@Composable
fun RightPanel(
    modifier: Modifier = Modifier,
    functions: List<String>,
    chatMessages: List<ChatMessage>,
    onSendMessage: (String) -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        
        FunctionListPanel(
            modifier = Modifier
                .weight(0.5f)
                .fillMaxWidth(),
            functions = functions
        )

        
        ChatPanel(
            modifier = Modifier
                .weight(0.5f)
                .fillMaxWidth(),
            messages = chatMessages,
            onSendMessage = onSendMessage
        )
    }
}

@Composable
fun FunctionListPanel(
    modifier: Modifier = Modifier,
    functions: List<String>,
    embedded: Boolean = false
) {
    val containerModifier = if (embedded) {
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFF0FDF4))
            .padding(10.dp)
    } else {
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(12.dp)
    }

    Column(
        modifier = containerModifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "产品功能",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF064E3B)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (functions.isEmpty()) {
                Text(
                    text = "未识别到功能，请先导入并分析。",
                    fontSize = 12.sp,
                    color = Color(0xFF6B7280)
                )
            } else {
                functions.forEach { item ->
                    FunctionItem(text = item)
                }
            }
        }
    }
}

@Composable
fun FunctionItem(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFF0FDF4), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            color = Color(0xFF065F46)
        )
    }
}

@Composable
fun FeatureTag(text: String) {
    Box(
        modifier = Modifier
            .background(Color(0xFFF0FDF4), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            color = Color(0xFF047857)
        )
    }
}
