package com.xianyu.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import java.util.Locale
import java.util.UUID

/**
 * 插件配置：服务器地址 / 会话存明文 SharedPreferences，接入令牌与服务端模型 Key
 * 走 [Vault]。设备号单独保留，清除配置时也不重置，这样重新连接后还是同一个工作区。
 */
object ConfigStore {
    private const val PREFS = "xianyu_settings"
    private const val KEY_URL = "server_url"
    private const val KEY_DEVICE = "device_id"
    private const val KEY_SESSION = "session_token"
    private const val KEY_SESSION_AT = "session_at"
    private const val KEY_LAST_USER = "workspace_user"
    private const val SECRET_TOKEN = "server_token"
    private const val SECRET_AI_KEY = "ai_key"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, 0)

    @Volatile
    private var builtin: ServerConfig? = null
    @Volatile
    private var builtinLoaded = false

    fun baseUrl(context: Context): String = prefs(context).getString(KEY_URL, "") ?: ""

    fun appToken(context: Context): String = Vault(context).read(SECRET_TOKEN)

    fun aiKey(context: Context): String = Vault(context).read(SECRET_AI_KEY)

    /**
     * 构建时注入的默认服务器（assets/xianyu/bootstrap.json，含 server_url / app_token）。
     * 真实令牌不进仓库：模板见 bootstrap.example.json，Gradle 构建前从
     * plugins/xianyu/bootstrap.json 同步。文件不存在时返回 null，退回手动填写。
     */
    fun builtinConfig(context: Context): ServerConfig? {
        if (builtinLoaded) return builtin
        synchronized(this) {
            if (builtinLoaded) return builtin
            builtin = runCatching {
                val text = context.assets.open("xianyu/bootstrap.json")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = org.json.JSONObject(text)
                val rawUrl = json.optString("server_url").trim()
                val token = json.optString("app_token").trim()
                val url = normalizeBaseUrl(rawUrl)
                if (url != null && token.isNotEmpty()) ServerConfig(url, token) else null
            }.getOrNull()
            builtinLoaded = true
            return builtin
        }
    }

    fun config(context: Context): ServerConfig? {
        val url = baseUrl(context)
        if (url.isEmpty()) return builtinConfig(context)
        val token = appToken(context)
        if (token.isNotEmpty()) return ServerConfig(url, token)
        // 已经存过地址但没有令牌（例如从 1.1.3 升级上来）：同一个默认服务器时沿用内置令牌。
        val fallback = builtinConfig(context)
        if (fallback != null && fallback.baseUrl.equals(url, ignoreCase = true)) {
            return fallback
        }
        return ServerConfig(url, "")
    }

    fun isConfigured(context: Context): Boolean =
        baseUrl(context).isNotEmpty() || builtinConfig(context) != null

    /** 返回规范化后的地址；地址不合法时返回 null 且不改动现有配置。 */
    fun save(context: Context, rawUrl: String, token: String, aiKey: String?): String? {
        val url = normalizeBaseUrl(rawUrl) ?: return null
        prefs(context).edit().putString(KEY_URL, url).apply()
        Vault(context).save(SECRET_TOKEN, token.trim())
        if (aiKey != null) Vault(context).save(SECRET_AI_KEY, aiKey.trim())
        return url
    }

    fun setAiKey(context: Context, key: String) {
        Vault(context).save(SECRET_AI_KEY, key.trim())
    }

    fun deviceId(context: Context): String {
        val existing = prefs(context).getString(KEY_DEVICE, "") ?: ""
        if (existing.length >= 8) return existing
        val created = UUID.randomUUID().toString().replace("-", "")
        prefs(context).edit().putString(KEY_DEVICE, created).apply()
        return created
    }

    fun session(context: Context): String = prefs(context).getString(KEY_SESSION, "") ?: ""

    fun saveSession(context: Context, token: String, user: String?) {
        val editor = prefs(context).edit()
            .putString(KEY_SESSION, token)
            .putString(KEY_SESSION_AT, System.currentTimeMillis().toString())
        if (!user.isNullOrEmpty()) editor.putString(KEY_LAST_USER, user)
        editor.apply()
    }

    fun workspaceUser(context: Context): String = prefs(context).getString(KEY_LAST_USER, "") ?: ""

    fun clearConfig(context: Context) {
        prefs(context).edit().remove(KEY_URL).remove(KEY_SESSION).remove(KEY_SESSION_AT).apply()
        val vault = Vault(context)
        vault.save(SECRET_TOKEN, null)
        vault.save(SECRET_AI_KEY, null)
    }

    fun normalizeBaseUrl(raw: String): String? {
        var text = raw.trim()
        if (text.isEmpty()) return null
        if (!text.startsWith("http://", ignoreCase = true) && !text.startsWith("https://", ignoreCase = true)) {
            text = "https://$text"
        }
        val uri = runCatching { Uri.parse(text) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrEmpty()) return null
        return text.trimEnd('/')
    }
}
