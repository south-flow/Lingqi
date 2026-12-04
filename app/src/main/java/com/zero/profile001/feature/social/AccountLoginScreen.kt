package com.zero.profile001.feature.social

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zero.profile001.tech.*
import com.zero.profile001.ui.theme.LingqiColors as C
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AccountLoginScreen(onBack: () -> Unit, onLoginSuccess: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var registering by rememberSaveable { mutableStateOf(false) }
    var username by rememberSaveable { mutableStateOf("") }
    // Deliberately not rememberSaveable: no password in saved state or on disk.
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf(TechRouteConfig.HTTP_BASE_URL) }
    var showAddress by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(C.Background).imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            TextButton(onClick = onBack, enabled = !busy) { Text("退出") }
            Surface(color = C.Deep, shape = RoundedCornerShape(20.dp)) {
                Icon(Icons.Default.ViewInAr, null, Modifier.padding(18.dp).size(32.dp), tint = Color.White)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (registering) "创建你的账号" else "欢迎来到灵启解物", color = C.Ink, fontSize = 27.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
                Text("读懂设备，让操作更简单。", color = C.Muted)
            }
            Surface(color = Color.White, shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(if (registering) "注册账号" else "账号登录", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(username, { username = it; message = null }, label = { Text("用户名") },
                        supportingText = { Text("3–32 位英文字母、数字或下划线") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
                    OutlinedTextField(password, { password = it; message = null }, label = { Text("密码") },
                        supportingText = { Text("10–128 位，请使用独立密码") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    if (registering) OutlinedTextField(confirm, { confirm = it }, label = { Text("确认密码") },
                        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    message?.let { Text(it, color = if (failed) MaterialTheme.colorScheme.error else C.Primary, style = MaterialTheme.typography.bodySmall) }
                    Button(enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), onClick = {
                        val base = runCatching { BackendAddress.normalize(address) }.getOrNull()
                        val name = username.trim().lowercase(java.util.Locale.ROOT)
                        failed = true
                        if (base == null) message = "请检查后端地址。"
                        else if (!name.matches(Regex("[a-z0-9_]{3,32}"))) message = "用户名格式不正确。"
                        else if (password.length !in 10..128 || password.isBlank()) message = "密码长度应为 10–128 位，且不能全为空格。"
                        else if (registering && confirm != password) message = "两次输入的密码不一致。"
                        else {
                            val submittedPassword = password
                            busy = true; message = null
                            scope.launch {
                                try {
                                    if (registering) {
                                        withContext(Dispatchers.IO) { AccountApi.register(base, name, submittedPassword) }
                                        registering = false; password = ""; confirm = ""
                                        failed = false; message = "注册成功，请使用新账号登录。"
                                    } else {
                                        val account = withContext(Dispatchers.IO) { AccountApi.login(base, name, submittedPassword) }
                                        TechRouteConfig.setCustomBaseUrl(context, base)
                                        AccountSession.accept(account)
                                        password = ""; confirm = ""
                                        onLoginSuccess()
                                    }
                                } catch (cancelled: CancellationException) { throw cancelled }
                                catch (error: Exception) {
                                    failed = true
                                    message = if (error is java.io.IOException) "无法连接后端，请确认服务已启动并检查下方地址。" else error.message ?: "操作失败，请重试。"
                                } finally { busy = false }
                            }
                        }
                    }) {
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text(if (registering) "注册" else "登录")
                    }
                    TextButton(enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally), onClick = {
                        registering = !registering; password = ""; confirm = ""; message = null
                    }) { Text(if (registering) "已有账号？返回登录" else "还没有账号？立即注册") }
                }
            }
            TextButton(enabled = !busy, onClick = { showAddress = !showAddress }) { Text(if (showAddress) "收起后端连接设置" else "连接设置 · 无法登录时点这里") }
            if (showAddress) OutlinedTextField(address, { address = it }, label = { Text("后端地址") },
                singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                supportingText = { Text("同一台后端的账号才互通。局域网填写电脑 IP 和端口；公网请使用 HTTPS。") })
            Text("账号由你连接的项目后端验证。当前后端是团队共享工作区；手机上的设备与历史记录按账号保存。暂不支持短信登录或自助找回密码。", color = C.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
