package com.zero.profile001.tech

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AccountIdentity(val id: String, val username: String, val token: String, val baseUrl: String, val expiresAt: Long)

/** Session tokens stay in memory; passwords are never persisted. Cold starts require login. */
object AccountSession {
    var current by mutableStateOf<AccountIdentity?>(null)
        private set
    val isActive: Boolean get() = tokenFor(TechRouteConfig.HTTP_BASE_URL).isNotEmpty()
    fun tokenFor(baseUrl: String): String = current?.takeIf {
        it.baseUrl == baseUrl && it.expiresAt > System.currentTimeMillis() / 1000
    }?.token.orEmpty()
    fun accept(account: AccountIdentity) { clear(); current = account }
    fun clear() {
        current = null
        TechRouteKnowledgeStore.latestKnowledge = null
        TechRouteKnowledgeStore.latestManualId = null
    }
}

object AccountApi {
    private val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()

    private fun request(base: String, path: String, body: JSONObject, token: String = ""): JSONObject {
        val uri = java.net.URI(base)
        val host = uri.host.orEmpty().lowercase()
        val parts = host.split('.').mapNotNull { it.toIntOrNull() }
        val privateV4 = parts.size == 4 && parts.all { it in 0..255 } &&
            (parts[0] == 10 || parts[0] == 127 || (parts[0] == 192 && parts[1] == 168) || (parts[0] == 172 && parts[1] in 16..31))
        require(uri.scheme == "https" || (uri.scheme == "http" && (privateV4 || host in listOf("localhost", "[::1]", "::1")))) {
            "公网账号登录必须使用 HTTPS 地址；HTTP 仅支持本机或局域网 IP。"
        }
        val req = Request.Builder().url(base + path)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .apply { if (token.isNotEmpty()) header("Authorization", "Bearer $token") }.build()
        client.newCall(req).execute().use { response ->
            val result = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
            if (!response.isSuccessful || result?.optBoolean("success") != true) {
                val hint = result?.optJSONObject("error")?.optString("message").orEmpty()
                throw IllegalStateException(if (response.code == 404) "后端版本过旧，请更新支持账号登录的后端。" else hint.ifBlank { "服务暂时不可用（${response.code}）" })
            }
            return result.getJSONObject("data")
        }
    }
    fun register(base: String, username: String, password: String) {
        request(base, "/v2/auth/register", JSONObject().put("username", username).put("password", password))
    }
    fun login(base: String, username: String, password: String): AccountIdentity {
        val result = request(base, "/v2/auth/login", JSONObject().put("username", username).put("password", password))
        val user = result.getJSONObject("user")
        val token = result.getString("access_token")
        val expires = result.getLong("expires_at")
        require(token.isNotBlank() && expires > System.currentTimeMillis() / 1000) { "服务器返回了无效的登录凭证。" }
        return AccountIdentity(user.getString("id"), user.getString("username"), token, base, expires)
    }
    fun logout(account: AccountIdentity) { request(account.baseUrl, "/v2/auth/logout", JSONObject(), account.token) }
}
