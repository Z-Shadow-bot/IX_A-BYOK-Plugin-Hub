package com.xianyu.data

import android.net.Uri

/** 当前生效的服务器连接配置。`appToken` 是服务器 .env 里的 GOOFISH_MOBILE_APP_TOKEN。 */
data class ServerConfig(val baseUrl: String, val appToken: String) {
    val workspaceUrl: String get() = "$baseUrl/app/"

    val host: String
        get() = runCatching { Uri.parse(baseUrl).host ?: "" }.getOrDefault("")
}
