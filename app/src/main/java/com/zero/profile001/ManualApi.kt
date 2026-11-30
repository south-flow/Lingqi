package com.zero.profile001

/** 手册 AI 接口定义：集中维护后端对话兼容接口与模型常量（无客户端硬编码密钥）。 */

import com.zero.profile001.tech.TechRouteConfig
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

data class AndesVlCompletionsRequest(
    val model: String,
    val messages: List<Map<String, Any>>,
    val temperature: Double = 0.2
)

data class ApiChatMessage(
    val role: String?,
    val content: Any?
)

data class ChatChoice(
    val index: Int?,
    val message: ApiChatMessage?
)

data class AndesVlCompletionsResponse(
    val id: String?,
    val choices: List<ChatChoice>?
)

interface ManualService {
    // 兼容旧客户端约定路径，后端内部统一转发到 LLM/RAG 服务。
    @POST("/v1/andesvl/chat/completions")
    suspend fun andesVlCompletions(@Body body: AndesVlCompletionsRequest): Response<AndesVlCompletionsResponse>
}

object ManualApi {
    val BASE_URL: String
        // 强制带尾斜杠，避免 Retrofit 拼接相对路径时丢段。
        get() = TechRouteConfig.HTTP_BASE_URL.trimEnd('/') + "/"

    val API_KEY: String
        get() = TechRouteConfig.getCustomApiKey()

    const val MODEL_ANDES_VL_PRO = "andesvl"
}
