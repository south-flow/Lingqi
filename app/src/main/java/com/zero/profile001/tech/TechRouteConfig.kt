package com.zero.profile001.tech

/** 技术链路配置：集中管理后端 HTTP/WS 地址、用户自定义配置及本地持久化。 */

import android.content.Context
import android.os.Build
import org.json.JSONArray

object TechRouteConfig {
    private const val PREFS_NAME = "techroute_config"
    private const val KEY_CUSTOM_BASE_URL = "custom_base_url"
    private const val KEY_CUSTOM_API_KEY = "custom_api_key"
    private const val KEY_RECENT_URLS = "recent_base_urls"
    private const val KEY_SCOPED_API_KEY = "backend_api_key:"
    private const val DEFAULT_REAL_DEVICE_HOST = "127.0.0.1"
    private const val PORT = 8001

    @Volatile
    private var customBaseUrl: String = ""

    @Volatile
    private var customApiKey: String = ""

    @Volatile
    private var recentBaseUrls: List<String> = emptyList()

    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        customBaseUrl = runCatching { BackendAddress.normalize(sp.getString(KEY_CUSTOM_BASE_URL, "").orEmpty()) }.getOrDefault("")
        // 将旧版全局密钥绑定到当前后端，换地址时不会误发给另一台服务。
        val keySlot = KEY_SCOPED_API_KEY + HTTP_BASE_URL
        if (!sp.contains(keySlot)) {
            sp.edit().putString(keySlot, sp.getString(KEY_CUSTOM_API_KEY, "").orEmpty()).apply()
        }
        customApiKey = sp.getString(keySlot, "").orEmpty().trim()
        recentBaseUrls = runCatching {
            val values = JSONArray(sp.getString(KEY_RECENT_URLS, "[]"))
            (0 until values.length()).mapNotNull { index ->
                runCatching { BackendAddress.normalize(values.getString(index)) }.getOrNull()
            }.distinct().take(5)
        }.getOrDefault(emptyList())
    }

    fun isEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.lowercase()
        val model = Build.MODEL.lowercase()
        val brand = Build.BRAND.lowercase()
        val device = Build.DEVICE.lowercase()
        val product = Build.PRODUCT.lowercase()
        return fingerprint.contains("generic") ||
            model.contains("emulator") ||
            model.contains("sdk") ||
            brand.contains("generic") && device.contains("generic") ||
            product.contains("sdk")
    }

    private fun resolvedHost(): String = if (isEmulator()) "10.0.2.2" else DEFAULT_REAL_DEVICE_HOST

    val defaultBaseUrl: String
        get() = "http://${resolvedHost()}:$PORT"

    fun setCustomBaseUrl(context: Context, url: String) {
        val normalized = BackendAddress.normalize(url)
        val previous = HTTP_BASE_URL
        if (normalized != previous) AccountSession.clear()
        recentBaseUrls = (listOf(normalized, previous) + recentBaseUrls).distinct().take(5)
        customBaseUrl = normalized
        customApiKey = getApiKeyForBaseUrl(context, normalized)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_BASE_URL, normalized)
            .putString(KEY_RECENT_URLS, JSONArray(recentBaseUrls).toString())
            .putString(KEY_CUSTOM_API_KEY, customApiKey)
            .apply()
    }

    fun getCustomBaseUrl(): String = customBaseUrl

    fun resetCustomBaseUrl(context: Context) {
        AccountSession.clear()
        customBaseUrl = ""
        customApiKey = getApiKeyForBaseUrl(context, defaultBaseUrl)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CUSTOM_BASE_URL)
            .putString(KEY_CUSTOM_API_KEY, customApiKey)
            .apply()
    }

    fun setCustomApiKey(context: Context, apiKey: String) {
        val trimmed = apiKey.trim()
        customApiKey = trimmed
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_API_KEY, trimmed)
            .putString(KEY_SCOPED_API_KEY + HTTP_BASE_URL, trimmed)
            .apply()
    }

    fun getCustomApiKey(): String = AccountSession.tokenFor(HTTP_BASE_URL).ifBlank { customApiKey }

    fun getApiKeyForBaseUrl(context: Context, baseUrl: String): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SCOPED_API_KEY + BackendAddress.normalize(baseUrl), "").orEmpty()

    fun getRecentBaseUrls(): List<String> = recentBaseUrls

    val HTTP_BASE_URL: String
        get() = customBaseUrl.ifBlank { defaultBaseUrl }

    val WS_BASE_URL: String
        get() = BackendAddress.websocketBase(HTTP_BASE_URL)
}
