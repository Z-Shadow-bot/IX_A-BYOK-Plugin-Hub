package dev.ix.sdk

import kotlinx.coroutines.flow.Flow

/** 消息角色。 */
enum class IxRole(val wireName: String) {
    SYSTEM("system"),
    USER("user"),
    ASSISTANT("assistant"),
}

/** 一条对话消息。 */
data class IxMessage(val role: IxRole, val content: String) {
    companion object {
        fun system(content: String) = IxMessage(IxRole.SYSTEM, content)
        fun user(content: String) = IxMessage(IxRole.USER, content)
        fun assistant(content: String) = IxMessage(IxRole.ASSISTANT, content)
    }
}

/**
 * 一次模型调用请求。
 *
 * 所有参数都是"建议值"：宿主可能因为额度策略或用户配置而覆盖 model / maxTokens，
 * 但 baseUrl、apiKey、鉴权方式永远由宿主决定，插件无权干预。
 */
data class IxChatRequest(
    val messages: List<IxMessage>,
    /** 指定模型；为 null 表示用用户在 IX 里配置的默认模型。 */
    val model: String? = null,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
    /** 置为 true 时要求服务端返回 JSON 对象（OpenAI 兼容的 response_format）。 */
    val jsonMode: Boolean = false,
)

/** token 用量，用于宿主记账。 */
data class IxUsage(val promptTokens: Int, val completionTokens: Int) {
    val totalTokens: Int get() = promptTokens + completionTokens
}

/** 非流式调用的结果。 */
data class IxChatResponse(
    val content: String,
    val model: String,
    val usage: IxUsage? = null,
    val finishReason: String? = null,
)

/** 流式调用的增量分片。[done] 为 true 的一段标志流结束，此时 [delta] 通常为空。 */
data class IxChatChunk(val delta: String, val done: Boolean)

/**
 * 模型调用失败。
 *
 * [statusCode] 为 HTTP 状态码，0 表示网络层错误（超时、DNS、证书等），
 * 插件应据此决定是提示重试还是引导用户去检查配置。
 */
class IxLlmException(
    val statusCode: Int,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    val isAuthError: Boolean get() = statusCode == 401 || statusCode == 403
    val isRetryable: Boolean get() = statusCode == 0 || statusCode == 429 || statusCode >= 500
}

/**
 * 宿主提供的大模型能力。
 *
 * 插件只拿到方法，拿不到密钥与端点。这让"三个应用共用一次配置"成为架构层面的保证，
 * 而不是靠每个应用自觉不去读配置文件。
 */
interface IxLlm {

    /** 用户在 IX 里配置的默认模型 id。 */
    val defaultModel: String

    /** 宿主配置里可选的模型列表。插件可据此做模型选择界面。 */
    fun availableModels(): List<String>

    fun isReady(): Boolean

    /** 非流式调用，一次性返回完整结果。 */
    suspend fun chat(request: IxChatRequest): IxChatResponse

    /** 流式调用，按增量返回。异常通过 Flow 抛出 [IxLlmException]。 */
    fun chatStream(request: IxChatRequest): Flow<IxChatChunk>

    /** 单轮提问的便捷方法，返回纯文本。 */
    suspend fun ask(prompt: String, system: String? = null): String {
        val messages = buildList {
            if (system != null) add(IxMessage.system(system))
            add(IxMessage.user(prompt))
        }
        return chat(IxChatRequest(messages)).content
    }
}
