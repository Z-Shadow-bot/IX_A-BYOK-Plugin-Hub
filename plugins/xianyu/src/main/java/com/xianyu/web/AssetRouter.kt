package com.xianyu.web

import android.content.res.AssetManager
import android.webkit.WebResourceResponse
import java.io.IOException

/**
 * 把同源的 `/app` 及其子路径、以及 `/assets/...` 映射到插件内置的前端构建产物
 * （assets/xianyu/）。其它路径返回 null，让请求照常走网络（后端接口照常打到服务器）。
 */
object AssetRouter {
    private const val ROOT = "xianyu"

    fun intercept(assets: AssetManager, path: String?): WebResourceResponse? {
        if (path.isNullOrEmpty() || path.contains("..") || path.contains('\\')) return null
        val assetPath = when {
            path == "/app" || path.startsWith("/app/") -> "$ROOT/index.html"
            path.startsWith("/assets/") -> ROOT + path
            else -> return null
        }
        return try {
            val stream = assets.open(assetPath)
            WebResourceResponse(mimeOf(assetPath), "UTF-8", stream).apply {
                responseHeaders = mapOf(
                    "Cache-Control" to "no-store",
                    "Access-Control-Allow-Origin" to "*",
                )
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun mimeOf(assetPath: String): String = when {
        assetPath.endsWith(".html") -> "text/html"
        assetPath.endsWith(".js") || assetPath.endsWith(".mjs") -> "application/javascript"
        assetPath.endsWith(".css") -> "text/css"
        assetPath.endsWith(".json") || assetPath.endsWith(".map") -> "application/json"
        assetPath.endsWith(".svg") -> "image/svg+xml"
        assetPath.endsWith(".png") -> "image/png"
        assetPath.endsWith(".jpg") || assetPath.endsWith(".jpeg") -> "image/jpeg"
        assetPath.endsWith(".webp") -> "image/webp"
        assetPath.endsWith(".gif") -> "image/gif"
        assetPath.endsWith(".ico") -> "image/x-icon"
        assetPath.endsWith(".woff2") -> "font/woff2"
        assetPath.endsWith(".woff") -> "font/woff"
        assetPath.endsWith(".ttf") -> "font/ttf"
        else -> "application/octet-stream"
    }
}
