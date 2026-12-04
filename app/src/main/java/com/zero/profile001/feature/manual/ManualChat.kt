package com.zero.profile001

import com.zero.profile001.ui.theme.LingqiColors

/** 手册问答子模块：管理消息结构、快捷入口与聊天气泡渲染。 */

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

data class ChatMessage(
    val fromUser: Boolean,
    val content: String
)

internal fun List<ChatMessage>.replacePendingReply(pending: ChatMessage, answer: String): List<ChatMessage> =
    map { message -> if (message === pending) pending.copy(content = answer) else message }


private fun normalizeFunctionText(text: String): String {
    return text
        .replace("\n", " ")
        .replace(Regex("[#*|·]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .replace(Regex("^\\s*\\d+[.、]?\\s*"), "")
        .replace(Regex("^\\s*[>＞]+\\s*"), "")
        .trim()
}

private fun extractFunctionTitle(text: String, maxLength: Int = 18): String {
    val cleaned = normalizeFunctionText(text)
    if (cleaned.isBlank()) return ""

    
    val splitDelimiters = listOf('：', ':', '。', '；', ';')
    val firstDelimiterIndex = cleaned.indexOfFirst { it in splitDelimiters }
    val core = if (firstDelimiterIndex > 0) cleaned.substring(0, firstDelimiterIndex).trim() else cleaned

    var result = core.trim { ch ->
        ch == '#' || ch == '*' || ch == '|' || ch == '·' || ch == '-' || ch == '—' || ch == '>' || ch == '＞'
    }

    
    result = result
        .replace(Regex("\\s+"), " ")
        .trim()

    if (result.length > maxLength) result = result.take(maxLength)
    if (result.length < 4) return ""

    
    val noise = listOf("功能说明", "标注", "说明", "功能", "配置", "设置", "快捷方式")
    if (noise.any { n -> result == n || result.startsWith(n) }) return ""

    return result
}

private fun functionImportanceScore(title: String, raw: String): Int {
    val t = title
    val r = raw
    var score = 0

    
    val strongKeywords = listOf(
        "切换", "录制", "查询", "背光", "灯效", "宏", "配对", "连接", "切换键",
        "音量", "静音", "截图", "滚轮", "模式", "USB", "蓝牙", "无线", "驱动"
    )
    strongKeywords.forEach { kw ->
        if (t.contains(kw, ignoreCase = true) || r.contains(kw, ignoreCase = true)) score += 3
    }

    
    score += when (t.length) {
        in 6..14 -> 3
        in 4..5 -> 1
        else -> 0
    }

    
    if (Regex("\\b(FN|USB|RGB|DPI|iCUE)\\b", RegexOption.IGNORE_CASE).containsMatchIn(r)) score += 2
    if (Regex("[A-Z0-9]{2,}").containsMatchIn(t)) score += 1

    
    val bad = listOf("标注", "说明", "如下", "请", "如果", "支持", "完成", "已识别")
    bad.forEach { b -> if (t.contains(b)) score -= 2 }

    return score
}

fun selectImportantFunctions(rawFunctions: List<String>, maxCount: Int = 5): List<String> {
    
    val candidates = rawFunctions
        .map { raw -> raw to extractFunctionTitle(raw, maxLength = 18) }
        .mapNotNull { (raw, title) -> title.takeIf { it.isNotBlank() }?.let { raw to it } }

    if (candidates.isEmpty()) return emptyList()

    
    val dedup = LinkedHashMap<String, String>() 
    for ((raw, title) in candidates) {
        if (!dedup.containsKey(title)) dedup[title] = raw
    }

    
    return dedup.entries
        .map { (title, raw) -> title to functionImportanceScore(title, raw) }
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.length })
        .take(maxCount)
        .map { it.first }
}

@Composable
fun ChatPanel(
    modifier: Modifier = Modifier,
    messages: List<ChatMessage>,
    onSendMessage: (String) -> Unit,
    embedded: Boolean = false
) {
    var input by remember { mutableStateOf("") }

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

    Column(modifier = containerModifier) {
        Text(
            text = "AI 对话",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF064E3B)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .background(Color(0xFFF0FDF4), RoundedCornerShape(8.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            messages.forEach { msg ->
                ChatMessageBubble(msg)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(36.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(text = "请输入关于产品的问题...", fontSize = 13.sp) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = {
                    if (input.isNotBlank()) {
                        val text = input
                        input = ""
                        onSendMessage(text)
                    }
                },
                modifier = Modifier.height(32.dp), 
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF10B981),
                    contentColor = Color.White
                )
            ) {
                Text(text = "发送", fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun QuickEntryCard(
    title: String,
    desc: String,
    accent: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(20.dp))
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(accent.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(accent, CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF111827)
            )
        }
        Text(
            text = desc,
            fontSize = 11.sp,
            color = Color(0xFF6B7280)
        )
    }
}

@Composable
fun SmallFeatureCard(
    title: String,
    desc: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(18.dp))
            .background(Color.White, RoundedCornerShape(18.dp))
            .clickable(enabled = onClick != null) { onClick?.invoke() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(LingqiColors.Soft, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = LingqiColors.Primary,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF111827)
                )
                Text(
                    text = desc,
                    fontSize = 10.sp,
                    color = Color(0xFF6B7280)
                )
            }
        }
    }
}
