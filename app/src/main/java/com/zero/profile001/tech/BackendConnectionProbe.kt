package com.zero.profile001.tech

import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class BackendConnectionResult(val connected: Boolean, val message: String)

/** 只读探测候选地址，不访问全局配置、不携带密钥、不写入后端。 */
class BackendConnectionProbe {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun check(rawAddress: String): BackendConnectionResult {
        val base = runCatching { BackendAddress.normalize(rawAddress) }.getOrElse {
            return BackendConnectionResult(false, it.message.orEmpty())
        }
        val started = System.nanoTime()
        return try {
            val request = Request.Builder().url("$base/healthy").get()
                .apply { AccountSession.tokenFor(base).takeIf { it.isNotEmpty() }?.let { header("Authorization", "Bearer $it") } }.build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 401) {
                        client.newCall(Request.Builder().url("$base/health/live").get().build()).execute().use { live ->
                            val status = runCatching { JsonParser().parse(live.peekBody(4096).string()).asJsonObject }.getOrNull()
                            if (live.isSuccessful && status?.get("service")?.asString == "lingqi") {
                                return BackendConnectionResult(true, "后端连接正常，需要使用该后端的账号登录。切换后请重新登录。")
                            }
                        }
                    }
                    val hint = when (response.code) {
                        in 300..399 -> "地址发生跳转，请填写跳转后的后端根地址"
                        401, 403 -> "服务拒绝访问，请检查网关的访问要求"
                        404 -> "未找到 /healthy，请检查端口与后端路径前缀"
                        else -> "服务返回异常，请检查后端运行状态"
                    }
                    return BackendConnectionResult(false, "HTTP ${response.code}：$hint")
                }
                // 限制读取量，避免把错误端口上的大文件当作健康响应下载。
                val body = response.peekBody(64 * 1024).string()
                val root = runCatching { JsonParser().parse(body).asJsonObject }.getOrNull()
                val data = runCatching {
                    if (root?.has("success") == true) {
                        if (root["success"].asBoolean) root.getAsJsonObject("data") else null
                    } else root
                }.getOrNull()
                val healthy = runCatching { data?.get("status")?.asString == "ok" && data.has("models") && data.has("llm") }.getOrDefault(false)
                if (!healthy) return BackendConnectionResult(false, "已访问该地址，但不是灵用指南后端的健康响应，请检查端口或路径")
                val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                val device = runCatching { data?.get("device")?.asString }.getOrNull().orEmpty()
                val cloud = runCatching { data?.getAsJsonObject("llm")?.get("configured")?.asBoolean }.getOrNull() == true
                val geometry = runCatching { data?.get("geometry_source")?.asString }.getOrNull()
                val mode = when (runCatching { data?.get("mode")?.asString }.getOrNull()) {
                    "full" -> "完整模式"
                    "basic" -> if (geometry == "colmap_sparse") "基础模式 · 本地解析与实物点云" else "基础模式 · 本地解析与 3D 模板"
                    else -> if (cloud) "云端模型已配置" else "使用本地解析兜底"
                }
                BackendConnectionResult(true, "连接成功 · ${elapsed}ms\n推理设备：${device.ifBlank { "未知" }} · $mode\n保存后，新请求将使用此地址。实时引导需重新进入。")
            }
        } catch (_: UnknownHostException) {
            BackendConnectionResult(false, "无法解析域名，请检查拼写、手机网络或 DNS")
        } catch (_: ConnectException) {
            BackendConnectionResult(false, "连接被拒绝，请确认后端已启动、端口正确，且电脑允许手机访问")
        } catch (_: SSLException) {
            BackendConnectionResult(false, "HTTPS 证书校验失败，请检查域名、证书有效期与手机时间")
        } catch (_: InterruptedIOException) {
            BackendConnectionResult(false, "连接超时，请检查双方网络是否互通、Wi-Fi 隔离、防火墙或 VPN 设置")
        } catch (_: Exception) {
            BackendConnectionResult(false, "连接失败，请检查地址、网络与后端运行状态")
        }
    }
}
