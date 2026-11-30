package com.zero.profile001.tech

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 与 Android 无关的地址校验，HTTP、WebSocket 和设置页共用。 */
object BackendAddress {
    fun normalize(raw: String): String {
        val input = raw.trim()
        require(input.isNotEmpty()) { "请填写电脑 IP 或后端域名" }
        require(input.none { it.isWhitespace() } && '\\' !in input) { "地址中不能包含空格或反斜杠" }
        val explicitScheme = input.contains("://")
        val url = (if (explicitScheme) input else "http://$input").toHttpUrlOrNull()
        require(url != null) { "请输入有效的 HTTP / HTTPS 地址，端口应在 1～65535 之间" }
        require(url.username.isEmpty() && url.password.isEmpty()) { "请勿在地址中填写用户名、密码或密钥" }
        require(url.query == null && url.fragment == null) { "请填写后端根地址，不要附带查询参数或 # 标记" }
        require(url.host !in setOf("0.0.0.0", "::")) { "0.0.0.0 是监听地址，请改填电脑的实际 IP" }
        require(url.pathSegments.none { it in setOf("health", "healthy", "docs", "openapi.json") }) {
            "请填写后端根地址，不要附带 /health、/healthy 或 /docs"
        }
        return url.toString().trimEnd('/')
    }

    fun websocketBase(raw: String): String {
        val url = normalize(raw)
        return if (url.startsWith("https://")) "wss://${url.removePrefix("https://")}" else "ws://${url.removePrefix("http://")}"
    }
}
