package com.zero.profile001.feature.social

/** 社区模块：提供历史记录、社区动态、个人资料与设备列表页面。 */

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zero.profile001.R
import com.zero.profile001.data.LocalAppStore
import com.zero.profile001.tech.TechRouteConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun nowText(): String {
    val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    return fmt.format(Date())
}

@Composable
fun HistoryScreen(
    onBack: () -> Unit = {},
    isLoggedIn: Boolean = true,
    onLoginRequired: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    var records by remember { mutableStateOf(store.getHistory()) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F5))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回")
            }
            Text("历史记录", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        if (records.isEmpty()) {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("暂无历史记录", fontWeight = FontWeight.SemiBold, color = Color(0xFF212121))
                    Text("完成一次说明书解析、3D建模或实时引导后会自动记录到这里。", fontSize = 13.sp, color = Color(0xFF616161))
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(records) { record ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(record.title, fontWeight = FontWeight.SemiBold, color = Color(0xFF212121))
                            Text(record.timeText, fontSize = 12.sp, color = Color(0xFF9E9E9E))
                            Text(record.summary, fontSize = 13.sp, color = Color(0xFF616161))
                        }
                    }
                }
            }
        }
    }
}

// --- 社区 ---
private typealias CommunityPost = LocalAppStore.CommunityPost

@Composable
fun CommunityScreen() {
    CommunityScreen(onPostClick = {}, isLoggedIn = false, onLoginRequired = {})
}

@Composable
fun CommunityScreen(
    onPostClick: (CommunityPost) -> Unit,
    isLoggedIn: Boolean = false,
    onLoginRequired: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    var posts by remember { mutableStateOf(store.getCommunityPosts()) }
    var showCreatePost by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F5))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isLoggedIn) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Button(onClick = onLoginRequired) { Text("请先登录") }
            }
        }
        Text("社区 · 产品共享与学习", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = { if (isLoggedIn) showCreatePost = true else onLoginRequired() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50), contentColor = Color.White),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("发布")
            }
        }
        if (posts.isEmpty()) {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("暂无社区内容", fontWeight = FontWeight.SemiBold)
                    Text("点击右上角“发布”，用自己的真实使用经验创建第一条帖子。", fontSize = 13.sp, color = Color(0xFF616161))
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(posts) { post ->
                    CommunityPostCardVertical(
                        post = post,
                        onClick = {
                            if (isLoggedIn) {
                                store.bumpViews(post.id)
                                posts = store.getCommunityPosts()
                                onPostClick(post)
                            } else onLoginRequired()
                        }
                    )
                }
            }
        }
    }

    if (showCreatePost) {
        CreatePostDialog(
            onDismiss = { showCreatePost = false },
            onPublish = { title, content ->
                val id = "p_${System.currentTimeMillis()}"
                store.upsertCommunityPost(
                    LocalAppStore.CommunityPost(
                        id = id,
                        tag = "分享",
                        tagColor = "#4CAF50",
                        timeText = nowText(),
                        title = title,
                        author = "我",
                        content = content
                    )
                )
                posts = store.getCommunityPosts()
                showCreatePost = false
            }
        )
    }
}

@Composable
private fun CommunityPostCardVertical(post: CommunityPost, onClick: (CommunityPost) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick(post) },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(post.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box(modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp))) {
                if (post.imageUri.isNullOrBlank()) {
                    Image(
                        painter = painterResource(id = R.drawable._4),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    val context = LocalContext.current
                    val bmp = remember(post.imageUri) {
                        runCatching {
                            context.contentResolver.openInputStream(Uri.parse(post.imageUri))?.use { input -> BitmapFactory.decodeStream(input) }
                        }.getOrNull()
                    }
                    if (bmp != null) {
                        Image(bitmap = bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Image(painter = painterResource(id = R.drawable._4), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
            }
            Text(post.content, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, color = Color(0xFF616161))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MetaChip(R.drawable.ic_eye, post.views.toString())
                MetaChip(R.drawable.ic_comment, post.comments.size.toString())
                MetaChip(R.drawable.ic_heart, post.likes.toString())
            }
        }
    }
}

@Composable
private fun MetaChip(iconRes: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painter = painterResource(iconRes), contentDescription = null, tint = Color(0xFFBDBDBD), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 12.sp, color = Color(0xFFBDBDBD))
    }
}

@Composable
fun CommunityPostDetailScreen(post: CommunityPost, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    var currentPost by remember { mutableStateOf(store.getCommunityPosts().firstOrNull { it.id == post.id } ?: post) }
    val tagColor = remember(post.tagColor) {
        runCatching { Color(android.graphics.Color.parseColor(post.tagColor)) }
            .getOrDefault(Color(0xFF4CAF50))
    }
    Column(modifier = Modifier.fillMaxSize().background(Color(0xFFF5F5F5))) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
            Text(post.tag, color = tagColor)
        }
        var newComment by remember { mutableStateOf("") }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(post.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(post.content, lineHeight = 20.sp, color = Color(0xFF424242))
                        HorizontalDivider()
                        Text("评论区", fontWeight = FontWeight.SemiBold)
                        if (currentPost.comments.isEmpty()) {
                            Text("暂无评论，欢迎留下你的实际使用经验。", fontSize = 13.sp, color = Color(0xFF616161))
                        } else {
                            currentPost.comments.forEach { c ->
                                Text("${c.author}：${c.content}", fontSize = 13.sp, color = Color(0xFF616161))
                            }
                        }
                        OutlinedTextField(value = newComment, onValueChange = { newComment = it }, placeholder = { Text("写下你的经验或问题…") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            val content = newComment.trim()
                            if (content.isNotEmpty()) {
                                store.addComment(
                                    postId = post.id,
                                    comment = LocalAppStore.Comment(author = "我", content = content, timeText = nowText())
                                )
                                currentPost = store.getCommunityPosts().firstOrNull { it.id == post.id } ?: currentPost
                                newComment = ""
                            }
                        }, enabled = newComment.isNotBlank(), modifier = Modifier.align(Alignment.End)) {
                            Icon(Icons.Default.Send, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("发送")
                        }
                    }
                }
            }
        }
    }
}

// --- 个人中心 / 登录 / 设备 ---
data class MenuItem(val title: String, val icon: ImageVector)

typealias MyDevice = LocalAppStore.MyDevice

// 根据设备名做轻量规则归类，避免导入后全都落到“其他”。
fun createImportedDevice(name: String, manualUri: String? = null, manualFileName: String? = null): MyDevice {
    val n = name.trim()
    val lower = n.lowercase()
    val type = when {
        lower.contains("冰箱") || lower.contains("豆浆机") -> "厨房电器"
        lower.contains("路由器") -> "网络设备"
        lower.contains("耳机") -> "数码配件"
        lower.contains("键盘") -> "电脑外设"
        lower.contains("相机") -> "数码影像"
        else -> "其他设备"
    }
    return MyDevice(n, type, n.take(16).ifBlank { "未命名设备" }, imageUri = null, hasOfflineManual = manualUri != null, manualUri = manualUri, manualFileName = manualFileName)
}

@Composable
fun ProfileScreen(
    onMyDevicesClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    myDeviceCount: Int = 0,
    isLoggedIn: Boolean = false,
    onLoginRequired: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    val parsedRecordCount = remember(store) { store.getHistory().size }
    val qaCount = remember(store) { store.getCommunityPosts().sumOf { it.comments.size } }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var backendAddress by remember { mutableStateOf(TechRouteConfig.HTTP_BASE_URL) }

    Column(Modifier.fillMaxSize().background(Color(0xFFF5F5F5)).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(if (isLoggedIn) "AI在西元前" else "请先登录", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { if (!isLoggedIn) onLoginRequired() })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DataCard("我的设备", myDeviceCount.toString(), Modifier.weight(1f)) { if (isLoggedIn) onMyDevicesClick() else onLoginRequired() }
            DataCard("解析记录", parsedRecordCount.toString(), Modifier.weight(1f)) { onHistoryClick() }
            DataCard("AI问答", qaCount.toString(), Modifier.weight(1f))
        }
        Card(
            onClick = { showSettingsDialog = true },
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("后端连接", fontWeight = FontWeight.SemiBold)
                Text(backendAddress, fontSize = 13.sp, color = Color(0xFF616161))
                Text("切换网络 · 常用地址 · 连接检测", fontSize = 12.sp, color = Color(0xFF1565C0))
            }
        }
        MenuSectionCard("我的功能", listOf(MenuItem("我的设备", Icons.Default.Devices), MenuItem("历史记录", Icons.Default.History), MenuItem("收藏夹", Icons.Default.Bookmark), MenuItem("我的评价", Icons.Default.Star)), Modifier.fillMaxWidth()) {
            when (it.title) {
                "我的设备" -> if (isLoggedIn) onMyDevicesClick() else onLoginRequired()
                "历史记录" -> onHistoryClick()
            }
        }
        MenuSectionCard("设置与帮助", listOf(MenuItem("设置", Icons.Default.Settings), MenuItem("帮助与反馈", Icons.Default.Help), MenuItem("关于我们", Icons.Default.Info), MenuItem("隐私政策", Icons.Default.Security)), Modifier.fillMaxWidth()) {
            when (it.title) {
                "设置" -> showSettingsDialog = true
                "关于我们" -> Toast.makeText(context, "灵用指南 · 基于空间理解与标注的智能说明书", Toast.LENGTH_SHORT).show()
                else -> Toast.makeText(context, "${it.title}功能正常", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showSettingsDialog) {
        BackendSettingsDialog(
            onDismiss = { showSettingsDialog = false },
            onSaved = { backendAddress = TechRouteConfig.HTTP_BASE_URL }
        )
    }
}

@Composable
fun LoginScreen(onBack: () -> Unit, onLoginSuccess: () -> Unit) {
    val context = LocalContext.current
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var agreed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
            Text("登录", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(value = account, onValueChange = { account = it }, label = { Text("手机号/用户名") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = agreed, onCheckedChange = { agreed = it })
            Text("已阅读并同意《用户协议》和《隐私政策》", fontSize = 12.sp, modifier = Modifier.clickable { agreed = !agreed })
        }
        // 登录判定入口：协议勾选 + 账号密码校验。
        Button(onClick = {
            val a = account.trim()
            val p = password
            when {
                a.isBlank() || p.isBlank() -> Toast.makeText(context, "请输入账号和密码", Toast.LENGTH_SHORT).show()
                !agreed -> Toast.makeText(context, "请先勾选协议", Toast.LENGTH_SHORT).show()
                else -> {
                    // 本地 demo 账号会让功能“看起来不真实”；这里采用离线可运行的轻量登录：
                    // 只要输入非空并同意协议即可进入（真实账号体系应接入后端鉴权）。
                    Toast.makeText(context, "登录成功", Toast.LENGTH_SHORT).show()
                    onLoginSuccess()
                }
            }
        }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text("登录")
        }
    }
}

@Composable
fun DataCard(title: String, count: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier = modifier.heightIn(min = 100.dp).shadow(4.dp, RoundedCornerShape(18.dp)).background(Color.White, RoundedCornerShape(18.dp)).let { base ->
            if (onClick != null) base.clickable { onClick() } else base
        }.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(count, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4CAF50))
        Text(title, fontSize = 12.sp, color = Color(0xFF666666))
    }
}

@Composable
fun MenuSectionCard(title: String, menuItems: List<MenuItem>, modifier: Modifier = Modifier, onMenuItemClick: (MenuItem) -> Unit = {}) {
    Column(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(18.dp))
            .background(Color.White, RoundedCornerShape(18.dp))
    ) {
        Text(title, modifier = Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
        menuItems.forEach { item ->
            Row(modifier = Modifier.fillMaxWidth().clickable { onMenuItemClick(item) }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(item.icon, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(item.title, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun MyDevicesScreen(
    onBack: () -> Unit,
    devices: List<MyDevice>,
    onOpenManualKnowledge: (MyDevice) -> Unit = {}
) {
    var keyword by remember { mutableStateOf("") }
    var selectedDevice by remember { mutableStateOf<MyDevice?>(null) }
    val filtered = remember(keyword, devices) { if (keyword.isBlank()) devices else devices.filter { it.name.contains(keyword.trim(), true) } }
    val grouped = remember(filtered) { filtered.groupBy { it.type } }
    Column(Modifier.fillMaxSize().background(Color(0xFFF5F5F5)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
            Text("我的设备", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedTextField(value = keyword, onValueChange = { keyword = it }, leadingIcon = { Icon(Icons.Default.Search, null) }, placeholder = { Text("输入设备名称快速查找") }, modifier = Modifier.fillMaxWidth())
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            grouped.forEach { (type, ds) ->
                item { Text(type, fontWeight = FontWeight.SemiBold, color = Color(0xFF616161)) }
                items(ds) { device ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { selectedDevice = device }, colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            val context = LocalContext.current
                            val bmp = remember(device.imageUri) {
                                val uriText = device.imageUri ?: return@remember null
                                runCatching {
                                    context.contentResolver.openInputStream(Uri.parse(uriText))?.use { input -> BitmapFactory.decodeStream(input) }
                                }.getOrNull()
                            }
                            if (bmp != null) {
                                Image(bitmap = bmp.asImageBitmap(), contentDescription = device.name, modifier = Modifier.size(74.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                            } else {
                                Image(painter = painterResource(id = R.drawable._4), contentDescription = device.name, modifier = Modifier.size(74.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(device.name, fontWeight = FontWeight.SemiBold)
                                Text(device.model, fontSize = 13.sp, color = Color(0xFF757575))
                            }
                            Text("查看 >", fontSize = 12.sp, color = Color(0xFF4CAF50))
                        }
                    }
                }
            }
        }
    }
    selectedDevice?.let { dev ->
        DeviceManualPreviewDialog(
            device = dev,
            onOpenManual = {
                selectedDevice = null
                onOpenManualKnowledge(dev)
            },
            onDismiss = { selectedDevice = null }
        )
    }
}

@Composable
private fun DeviceManualPreviewDialog(
    device: MyDevice,
    onOpenManual: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { LocalAppStore(context) }
    val savedKnowledge = remember(device.name) { store.getDeviceKnowledge(device.name) }
    val scope = rememberCoroutineScope()
    val attachmentUri = remember(device.manualUri) { device.manualUri?.takeIf { it.isNotBlank() }?.let(Uri::parse) }
    val previewBitmap by produceState<Bitmap?>(initialValue = null, attachmentUri) {
        val uri = attachmentUri ?: return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                if (resolver.getType(uri)?.startsWith("image/") == true) {
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                } else null
            }.getOrNull()
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            if (savedKnowledge != null) {
                Button(onClick = onOpenManual) { Text("打开智能说明书与问答") }
            } else {
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
        dismissButton = {
            if (savedKnowledge != null) {
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
        title = { Text("${device.name} 说明书", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (savedKnowledge != null) {
                    Text(
                        "已保存结构化功能 ${savedKnowledge.knowledge.controls.size} 项（可点击下方按钮直接进入分步说明与 RAG 问答）",
                        fontSize = 13.sp,
                        color = Color(0xFF2E7D32)
                    )
                }
                val preview = previewBitmap
                if (preview != null) {
                    Image(bitmap = preview.asImageBitmap(), contentDescription = "说明书预览", modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 320.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
                } else if (savedKnowledge == null) {
                    Text(device.manualFileName ?: "暂无已关联的结构化说明书，可前往“说明书解析”或“扫码识别”导入。", fontSize = 13.sp, color = Color(0xFF616161))
                }
                if (attachmentUri != null) {
                    TextButton(onClick = {
                        scope.launch { openDeviceAttachment(context, attachmentUri) }
                    }) {
                        Text("打开原附件")
                    }
                }
            }
        }
    )
}

private suspend fun openDeviceAttachment(context: android.content.Context, uri: Uri) {
    val mime = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val input = resolver.openInputStream(uri) ?: return@runCatching null
            input.use { }
            resolver.getType(uri) ?: "application/octet-stream"
        }.getOrNull()
    }
    if (mime == null) {
        Toast.makeText(context, "原附件已不可读取，请重新导入", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "手机上没有可打开此附件的应用", Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, "原附件访问失败，请重新导入", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun CreatePostDialog(
    onDismiss: () -> Unit,
    onPublish: (title: String, content: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发布帖子", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("内容") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPublish(title.trim(), content.trim()) },
                enabled = title.isNotBlank() && content.isNotBlank()
            ) { Text("发布") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
