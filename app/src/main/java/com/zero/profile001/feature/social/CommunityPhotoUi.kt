package com.zero.profile001.feature.social

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zero.profile001.data.*
import com.zero.profile001.ui.theme.LingqiColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun postImages(post: LocalAppStore.CommunityPost): List<String> =
    (post.imageUris.orEmpty() + listOfNotNull(post.imageUri)).filter { it.isNotBlank() }.distinct().take(MAX_POST_IMAGES)

@Composable
private fun SavedPhoto(uri: String, modifier: Modifier, fullSize: Boolean = false) {
    val context = LocalContext.current
    var loaded by remember(uri, fullSize) { mutableStateOf(false) }
    val bitmap by produceState<android.graphics.Bitmap?>(null, uri, fullSize) {
        value = withContext(Dispatchers.IO) { CommunityImages.thumbnail(context, uri, if (fullSize) 1920 else 600) }
        loaded = true
    }
    Box(modifier.background(LingqiColors.Soft), contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), "帖子图片", Modifier.fillMaxSize(), contentScale = if (fullSize) ContentScale.Fit else ContentScale.Crop) }
            ?: if (loaded) Text("图片无法读取", style = MaterialTheme.typography.bodySmall) else CircularProgressIndicator(Modifier.size(24.dp))
    }
}

@Composable
internal fun CommunityPhotoGrid(uris: List<String>, previewLimit: Int = 9, onRemove: ((String) -> Unit)? = null) {
    var viewing by remember(uris) { mutableStateOf<Int?>(null) }
    val shown = uris.take(previewLimit)
    if (shown.isEmpty()) return
    val columns = if (shown.size == 1) 1 else if (shown.size == 2) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.chunked(columns).forEachIndexed { row, group ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEachIndexed { col, uri ->
                    val index = row * columns + col
                    Box(Modifier.weight(1f).aspectRatio(if (columns == 1) 1.6f else 1f).clip(RoundedCornerShape(12.dp)).clickable { viewing = index }) {
                        SavedPhoto(uri, Modifier.fillMaxSize())
                        if (index == shown.lastIndex && uris.size > shown.size) {
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)), contentAlignment = Alignment.Center) {
                                Text("+${uris.size - shown.size}", color = Color.White, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                        if (onRemove != null) IconButton(onClick = { onRemove(uri) }, modifier = Modifier.align(Alignment.TopEnd).background(Color.Black.copy(alpha = .55f), RoundedCornerShape(12.dp))) {
                            Icon(Icons.Default.Close, "移除第 ${index + 1} 张图片", tint = Color.White)
                        }
                    }
                }
                repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    viewing?.let { index ->
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(color = Color(0xFF10231D), modifier = Modifier.fillMaxWidth().fillMaxHeight(.9f)) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1} / ${uris.size}", color = Color.White, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewing = null }) { Icon(Icons.Default.Close, "关闭图片预览", tint = Color.White) }
                    }
                    SavedPhoto(uris[index], Modifier.fillMaxWidth().weight(1f), fullSize = true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { viewing = index - 1 }, enabled = index > 0) { Text("上一张", color = if (index > 0) Color.White else Color.Gray) }
                        TextButton(onClick = { viewing = index + 1 }, enabled = index < uris.lastIndex) { Text("下一张", color = if (index < uris.lastIndex) Color.White else Color.Gray) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CreatePhotoPostDialog(onDismiss: () -> Unit, onPublish: (String, String, List<String>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draft = remember { CommunityImageDraft(context.applicationContext) }
    DisposableEffect(draft) { onDispose { draft.close() } }
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var photos by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { selected ->
        if (selected.isNotEmpty() && !busy) {
            val candidates = selected.distinct().filter { uri -> photos.none { it.first == uri.toString() } }
            val accepted = candidates.take(MAX_POST_IMAGES - photos.size)
            error = if (candidates.size > accepted.size) "每帖最多 9 张，超出的图片未添加。" else null
            busy = true
            scope.launch {
                try {
                    for (uri in accepted) {
                        try {
                            val saved = withContext(Dispatchers.IO) { draft.add(CommunityImages.saveSelected(context, uri)) }
                            if (saved != null) photos = photos + (uri.toString() to saved)
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (failure: Exception) { error = failure.message ?: "图片添加失败，请重新选择。" }
                    }
                } finally { busy = false }
            }
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text("发布图文") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it.take(100) }, label = { Text("标题") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(content, { content = it.take(5000) }, label = { Text("内容（有图片时可不填）") }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp))
                Text("图片 ${photos.size}/9 · 单张最多 20 MB", style = MaterialTheme.typography.bodySmall)
                CommunityPhotoGrid(photos.map { it.second }, onRemove = if (busy) null else { uri ->
                    photos = photos.filterNot { it.second == uri }; draft.remove(uri)
                })
                OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !busy && photos.size < MAX_POST_IMAGES, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text("添加图片")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text("图片随帖子保存在本机，当前不会联网发布。", style = MaterialTheme.typography.bodySmall, color = LingqiColors.Muted)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && title.isNotBlank() && (content.isNotBlank() || photos.isNotEmpty()), onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        val paths = photos.map { it.second }
                        withContext(Dispatchers.IO) { draft.publish(paths) { onPublish(title.trim(), content.trim(), paths) } }
                        onDismiss()
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (failure: Exception) { error = failure.message ?: "帖子保存失败，请重试。" }
                    finally { busy = false }
                }
            }) { Text(if (busy) "处理中…" else "发布") }
        }, dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") } }
    )
}
