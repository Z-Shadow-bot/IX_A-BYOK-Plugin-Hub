package com.xianyu.net

import android.webkit.CookieManager
import com.xianyu.XianyuRuntime
import com.xianyu.data.ServerConfig
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import javax.net.ssl.SSLException

/**
 * 手机端接入服务器的几个接口：`/api/mobile/session`、`/api/mobile/key`、`/health`。
 *
 * 服务器地址和接入令牌由用户填写（原 APK 里写死），令牌放在
 * `X-BYOK-Mobile-Token` 头里。所有方法都是阻塞的，调用方需放在 IO 线程。
 */
object MobileApi {
    const val HEADER_TOKEN = "X-BYOK-Mobile-Token"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000

    data class Reply(val code: Int, val body: String) {
        val ok: Boolean get() = code in 200..299

        fun json(): JSONObject? = runCatching { JSONObject(body) }.getOrNull()
    }

    data class Session(
        val token: String? = null,
        val csrf: String? = null,
        val user: String? = null,
        val error: String? = null,
    )

    fun ensureSession(config: ServerConfig, deviceId: String): Session {
        val payload = JSONObject().put("device_id", deviceId)
        val reply = try {
            postJson(config, "/api/mobile/session", payload)
        } catch (t: Throwable) {
            return Session(error = describeIo(t))
        }
        if (!reply.ok) return Session(error = describe(reply))
        val json = reply.json()
            ?: return Session(error = "服务器返回的不是 JSON，确认地址指向闲鱼助手的后端")
        val token = json.optString("token").takeIf { it.isNotEmpty() }
            ?: return Session(error = "会话接口没有返回 token")
        val user = json.optJSONObject("user")?.optString("username")?.takeIf { it.isNotEmpty() }
        val csrf = json.optString("csrf_token").takeIf { it.isNotEmpty() }
        return Session(token = token, csrf = csrf, user = user)
    }

    fun syncKey(
        config: ServerConfig,
        deviceId: String,
        apiKey: String,
        baseUrl: String = "",
        model: String = "",
    ): Reply? {
        if (apiKey.isEmpty()) return null
        return try {
            val payload = JSONObject().put("device_id", deviceId).put("api_key", apiKey)
            if (baseUrl.isNotEmpty()) payload.put("base_url", baseUrl)
            if (model.isNotEmpty()) payload.put("model", model)
            postJson(config, "/api/mobile/key", payload)
        } catch (_: Throwable) {
            null
        }
    }

    fun health(config: ServerConfig): Reply? = runCatching { get(config, "/health") }.getOrNull()

    /** 把 `goofish_session` Cookie 写进 WebView；完成（或失败）后回到主线程调用 [onDone]。 */
    fun seedSessionCookie(baseUrl: String, token: String, onDone: () -> Unit) {
        if (token.isEmpty()) {
            onDone()
            return
        }
        val secure = baseUrl.startsWith("https://", ignoreCase = true)
        val flags = buildString {
            append("; Path=/; HttpOnly; SameSite=Lax")
            if (secure) append("; Secure")
        }
        val url = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        try {
            val cookies = CookieManager.getInstance()
            cookies.setAcceptCookie(true)
            cookies.setCookie(url, "goofish_session=$token$flags") { onDone() }
        } catch (_: Throwable) {
            flushCookies()
            onDone()
        }
    }

    fun cookieHeader(url: String): String? = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()

    fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    @Throws(IOException::class)
    fun postJson(config: ServerConfig, path: String, body: JSONObject): Reply {
        val connection = open(config, path, "POST")
        try {
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.doOutput = true
            val bytes = body.toString().toByteArray(StandardCharsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            return read(connection)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    @Throws(IOException::class)
    fun get(config: ServerConfig, path: String): Reply {
        val connection = open(config, path, "GET")
        try {
            return read(connection)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    @Throws(IOException::class)
    private fun open(config: ServerConfig, path: String, method: String): HttpURLConnection {
        val connection = URL(config.baseUrl + path).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "application/json")
        val version = XianyuRuntime.host?.pluginVersion ?: "1.1.4"
        connection.setRequestProperty("User-Agent", "IX-Android-Plugin/$version")
        if (config.appToken.isNotEmpty()) {
            connection.setRequestProperty(HEADER_TOKEN, config.appToken)
        }
        return connection
    }

    @Throws(IOException::class)
    private fun read(connection: HttpURLConnection): Reply {
        val code = connection.responseCode
        val stream = if (code in 200..299) {
            runCatching { connection.inputStream }.getOrNull()
        } else {
            connection.errorStream
        }
        val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
        return Reply(code, text)
    }

    fun describe(reply: Reply): String {
        val detail = reply.json()?.optString("detail").orEmpty().ifEmpty { reply.body.take(160) }
        return when (reply.code) {
            401 -> "接入令牌不对（服务器拒绝了 X-BYOK-Mobile-Token）"
            403 -> "接入令牌没有权限"
            404 -> "这个地址上没有 /api/mobile/session —— 是不是填成了别的服务？"
            422 -> "服务器不认可这次请求：" + detail.ifEmpty { "参数不合法" }
            503 -> "服务器的移动端接入没开（GOOFISH_MOBILE_APP_TOKEN 是空的）"
            in 500..599 -> "服务器出错了（HTTP ${reply.code}）：${detail.take(120)}"
            else -> "HTTP ${reply.code}：${detail.take(120)}"
        }
    }

    fun describeIo(error: Throwable): String = when (error) {
        is SocketTimeoutException -> "连接超时，服务器没响应"
        is UnknownHostException -> "解析不到这个域名，检查地址拼写"
        is ConnectException -> "服务器拒绝连接，确认服务已经启动、端口没写错"
        is SSLException -> "HTTPS 握手失败，证书可能不对（自签名证书需要先在系统里信任）"
        else -> "连不上服务器：" + error.javaClass.simpleName
    }
}
