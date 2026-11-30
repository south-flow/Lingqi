package com.zero.profile001.feature.social

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.zero.profile001.tech.BackendAddress
import com.zero.profile001.tech.BackendConnectionProbe
import com.zero.profile001.tech.BackendConnectionResult
import com.zero.profile001.tech.TechRouteConfig
import com.zero.profile001.tech.TechRouteService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@Composable
internal fun BackendSettingsDialog(onDismiss: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val probe = remember { BackendConnectionProbe() }
    val modelConfigService = remember {
        TechRouteService(OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build())
    }
    val currentAddress = remember { TechRouteConfig.HTTP_BASE_URL }
    var address by rememberSaveable { mutableStateOf(currentAddress) }
    val normalized = runCatching { BackendAddress.normalize(address) }.getOrNull()
    var apiKey by remember(normalized) {
        mutableStateOf(runCatching { TechRouteConfig.getApiKeyForBaseUrl(context, address) }.getOrDefault(""))
    }
    var testing by remember { mutableStateOf(false) }
    var syncingKey by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<BackendConnectionResult?>(null) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showModelConfig by rememberSaveable { mutableStateOf(false) }
    var modelConfigStatus by remember { mutableStateOf<String?>(null) }
    val error = runCatching { BackendAddress.normalize(address) }.exceptionOrNull()?.message
    val recent = remember { TechRouteConfig.getRecentBaseUrls() }

    fun changeAddress(value: String) {
        address = value
        result = null
        modelConfigStatus = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("连接后端", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("当前使用：$currentAddress", style = MaterialTheme.typography.bodySmall)
                Text("切换 Wi-Fi 或热点后，填写电脑在新网络中的 IP。外网服务可填写 HTTPS 域名。", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = address,
                    onValueChange = ::changeAddress,
                    label = { Text("后端地址") },
                    placeholder = { Text("192.168.1.10:8000") },
                    supportingText = { Text(error ?: "可省略 http://；默认后端端口为 8000，请保留端口") },
                    isError = error != null,
                    enabled = !testing,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                if (recent.isNotEmpty()) {
                    Text("常用地址 · 点选后测试或保存", style = MaterialTheme.typography.labelMedium)
                    recent.forEach { saved ->
                        OutlinedButton(
                            onClick = { changeAddress(saved) },
                            enabled = !testing,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) { Text(saved, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                Text("快捷填写", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { changeAddress("http://10.0.2.2:8000") }, label = { Text("Android 模拟器") }, enabled = !testing)
                    AssistChip(onClick = { changeAddress("http://127.0.0.1:8000") }, label = { Text("USB 转发") }, enabled = !testing)
                    AssistChip(onClick = { changeAddress(TechRouteConfig.defaultBaseUrl) }, label = { Text("默认地址") }, enabled = !testing)
                }
                if (normalized?.contains("127.0.0.1") == true || normalized?.contains("localhost") == true) {
                    Text("此地址指向手机自身。连接电脑前，请通过 USB 在电脑执行 adb reverse tcp:8000 tcp:8000。", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        val candidate = normalized ?: return@Button
                        testing = true
                        result = null
                        scope.launch {
                            try {
                                result = withContext(Dispatchers.IO) { probe.check(candidate) }
                            } finally {
                                testing = false
                            }
                        }
                    },
                    enabled = !testing && normalized != null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testing) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (syncingKey) "正在同步密钥…" else if (testing) "正在测试连接…" else "测试连接")
                }
                result?.let { status ->
                    Surface(
                        color = if (status.connected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(status.message, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("测试仅检查连接；保存后才会切换。已打开的实时引导请退出后重新进入。", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { showHelp = !showHelp }) { Text(if (showHelp) "收起连接帮助" else "不同网络怎么填？") }
                if (showHelp) {
                    Text(
                        "同一 Wi-Fi / 热点：填写电脑当前的 IPv4 地址和端口，例如 http://192.168.1.10:8000。电脑可用 ipconfig 查询。\n\n" +
                            "电脑后端需监听 0.0.0.0:8000，并允许该端口的入站连接。访客 Wi-Fi 可能禁止设备互访。\n\n" +
                            "Android 官方模拟器：使用 http://10.0.2.2:8000。\n\n" +
                            "USB：连接并授权 USB 调试，在电脑执行 adb reverse tcp:8000 tcp:8000，再选择 USB 转发。重新连接后可能需要再次执行。\n\n" +
                            "不同地点 / 移动数据：填写已部署且手机可访问的 HTTPS 后端域名；局域网 IP 无法直接跨网访问。反向代理需同时支持 WebSocket，路径前缀可以保留。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider()
                TextButton(onClick = { showModelConfig = !showModelConfig }) { Text(if (showModelConfig) "收起模型配置" else "模型 API Key（可选）") }
                if (showModelConfig) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it; modelConfigStatus = null },
                        label = { Text("此后端的 API Key") },
                        supportingText = { Text("按地址保存在本机，测连不会上传；留空可使用后端已配置的模型。") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        enabled = !testing,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("如需更新后端的云端模型密钥，请先测连，再点击下方按钮。此操作会将密钥写入该后端配置。", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        enabled = !testing && result?.connected == true && apiKey.isNotBlank(),
                        onClick = {
                            val candidate = normalized ?: return@OutlinedButton
                            val key = apiKey
                            testing = true
                            syncingKey = true
                            scope.launch {
                                try {
                                    val saved = withContext(Dispatchers.IO) { modelConfigService.updateBackendRuntimeConfig(key, candidate) }
                                    modelConfigStatus = if (saved) "后端模型密钥已更新。本机配置请点击「保存并使用」。" else "如使用 Windows 一键启动，请在电脑的 techroute_backend/.env 配置模型密钥，然后重新运行启动入口。"
                                } finally {
                                    testing = false
                                    syncingKey = false
                                }
                            }
                        }
                    ) { Text("同步密钥到此后端") }
                    modelConfigStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !testing && normalized != null,
                onClick = {
                    TechRouteConfig.setCustomBaseUrl(context, normalized ?: return@TextButton)
                    TechRouteConfig.setCustomApiKey(context, apiKey)
                    Toast.makeText(context, "已保存，后续请求使用新地址", Toast.LENGTH_SHORT).show()
                    onSaved()
                    onDismiss()
                }
            ) { Text("保存并使用") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
