package com.xianyu.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.xianyu.XianyuRuntime
import com.xianyu.data.ConfigStore
import com.xianyu.data.HostLlmConfigReader
import com.xianyu.net.MobileApi
import com.xianyu.web.AssetRouter
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * 本地壳 + 远端后端的主页面。
 *
 * 前身是 BYOK APK 的 WebToolActivity：内置前端资源（assets/xianyu）由
 * [AssetRouter] 应答，API/图片/WebSocket 请求照常打到用户自己的服务器。
 *
 * 改造成 IX 插件时的几处关键变化：
 * - **没有自己的顶栏**：宿主 PluginHostActivity 已经有返回箭头和插件标题，
 *   这里再画一条（原 APK 的「← 标题 ⚙」）就会同时出现两个退出按钮。
 *   服务器设置改由「系统设置 → 服务器设置」经 [Bridge.openServerSettings] 打开。
 * - **商品链接在手机上打开闲鱼 App**：`goofish.com/item` 链接先尝试
 *   `fleamarket://item?id=…` 唤端，未安装/失败再退回浏览器；网页端仍然打开闲鱼网站。
 * - **http 图片**：服务器返回的 CDN 图片是 `http://`，HTTPS 页面默认会拦掉混合内容。
 *   前端已统一升级为 https，这里再放开兼容模式作为兜底。
 */
@SuppressLint("SetJavaScriptEnabled")
class WebScreen : XyScreen() {
    private var web: WebView? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var fileLauncher: ActivityResultLauncher<String>? = null
    private var loadedHost: String = ""
    private var loginRecovered = false

    override fun onCreateView(): android.view.View {
        val root = FrameLayout(context).apply { setBackgroundColor(Color.WHITE) }
        val view = WebView(context).apply {
            setBackgroundColor(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }
        web = view
        configure(view)
        root.addView(view)
        return root
    }

    private fun configure(view: WebView) {
        loadedHost = ConfigStore.config(context)?.host ?: ""
        with(view.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            allowFileAccess = false
            allowContentAccess = true
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = 100
            defaultTextEncodingName = "UTF-8"
            // target="_blank" 不弹新窗口：在当前 WebView 内走 shouldOverrideUrlLoading，
            // 外部链接交给系统浏览器 / 闲鱼 App。
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = true
            mediaPlaybackRequiresUserGesture = true
            // 定位权限由 onGeolocationPermissionsShowPrompt 直接拒绝，不需要额外开关。
            // 兜底：协议相对/漏改的 http 图片在 HTTPS 页面里仍能显示（只放开被动内容）。
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, true)
        }
        view.addJavascriptInterface(Bridge(), "XianyuNative")

        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val uri = request.url ?: return null
                if (request.method != "GET" || !sameOrigin(uri)) return null
                return AssetRouter.intercept(context.assets, uri.path)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url ?: return true
                if (!sameOrigin(uri)) {
                    handleExternalUri(uri)
                    return true
                }
                val path = uri.path ?: ""
                if (path == RETRY_PATH || path.startsWith("/app/login")) {
                    bootstrap(true)
                    return true
                }
                return false
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    val detail = error.description?.toString() ?: error.errorCode.toString()
                    host.log(TAG, "main frame error: $detail")
                    showErrorPage("网络连接失败", "没能打开工作台。" + networkHint())
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                host.log(TAG, "page finished: $url")
                if (url.contains("/app/login") && !loginRecovered) {
                    loginRecovered = true
                    host.log(TAG, "spa landed on login, re-seeding session")
                    bootstrap(true)
                }
            }
        }

        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                host.log("xianyu-js", "${message.message()} @${message.lineNumber()}")
                return true
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                callback.invoke(origin, false, false)
            }

            override fun onShowFileChooser(
                view: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = filePathCallback
                val launcher = ensureFileLauncher()
                if (launcher == null) {
                    fileCallback = null
                    toast("没有可用的文件选择器")
                    return false
                }
                val accept = fileChooserParams.acceptTypes?.firstOrNull { !it.isNullOrBlank() } ?: "*/*"
                return try {
                    launcher.launch(accept)
                    true
                } catch (_: Exception) {
                    fileCallback = null
                    toast("打开文件选择器失败")
                    false
                }
            }
        }
        view.setDownloadListener(DownloadListener { url, userAgent, disposition, mimeType, _ ->
            download(url, userAgent, disposition, mimeType)
        })
    }

    /**
     * H5 与原生之间的最小桥。按契约：一个 JS 名字只对应一个固定签名的方法，
     * 不做同名重载；所有会碰 UI 的调用都切回主线程。
     */
    private inner class Bridge {
        @JavascriptInterface
        fun openServerSettings() {
            XianyuRuntime.onMain { openSettings() }
        }

        @JavascriptInterface
        fun getServerUrl(): String = ConfigStore.baseUrl(context)

        @JavascriptInterface
        fun openItem(url: String?) {
            val target = url?.trim().orEmpty()
            if (target.isEmpty()) return
            XianyuRuntime.onMain { handleExternalUri(Uri.parse(target)) }
        }

        @JavascriptInterface
        fun getDefaultAccount(): String = readDefaultAccount()
    }

    /** 构建时注入的默认闲鱼登录态；仓库里默认没有这个文件，返回空串即"不预置"。 */
    private fun readDefaultAccount(): String = runCatching {
        context.assets.open("xianyu/default-account.json").bufferedReader(Charsets.UTF_8).use { reader ->
            val text = reader.readText().trim()
            if (text.length in 2..MAX_DEFAULT_ACCOUNT_CHARS &&
                text.startsWith("{") && text.endsWith("}")
            ) text else ""
        }
    }.getOrDefault("")

    private fun openSettings() {
        nav.push(SetupScreen(true) {
            nav.reset(WebScreen())
        })
    }

    override fun onShown() {
        bootstrap(false)
    }

    private fun bootstrap(forceReload: Boolean) {
        val config = ConfigStore.config(context)
        if (config == null) {
            nav.reset(SetupScreen(false) { nav.reset(WebScreen()) })
            return
        }
        val view = web ?: return
        loadedHost = config.host
        val deviceId = ConfigStore.deviceId(context)
        // 优先用 IX「大模型设置」里的模型配置（同一把 Key、同一个模型），
        // 读不到时再退回 SetupScreen 里单独填写的服务端模型 Key。
        val hostLlm = HostLlmConfigReader.read(host)
        val aiKey = hostLlm?.apiKey ?: ConfigStore.aiKey(context)
        val aiBaseUrl = hostLlm?.baseUrl.orEmpty()
        val aiModel = hostLlm?.model.orEmpty()
        XianyuRuntime.scope.launch {
            if (aiKey.isNotEmpty()) {
                val synced = MobileApi.syncKey(config, deviceId, aiKey, aiBaseUrl, aiModel)
                if (synced?.ok != true) {
                    host.log(TAG, "key sync failed: ${synced?.code ?: -1}")
                }
            }
            val session = MobileApi.ensureSession(config, deviceId)
            XianyuRuntime.onMain {
                val token = session.token ?: ConfigStore.session(context).takeIf { it.isNotEmpty() }
                if (token == null) {
                    showErrorPage("连不上工作区", session.error ?: networkHint())
                    return@onMain
                }
                if (session.token != null) {
                    ConfigStore.saveSession(context, session.token, session.user)
                }
                val reload = view.url == config.workspaceUrl && !forceReload
                MobileApi.seedSessionCookie(config.baseUrl, token) {
                    if (reload) view.reload() else view.loadUrl(config.workspaceUrl)
                }
            }
        }
    }

    private fun sameOrigin(uri: Uri): Boolean {
        if (loadedHost.isEmpty()) return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return false
        return loadedHost.equals(uri.host, ignoreCase = true)
    }

    /**
     * 外部链接分派：
     * - `goofish.com/item?id=…` → 尝试打开闲鱼 App 的商品详情，失败再走浏览器；
     * - 其它 http(s)/mailto/tel → 系统浏览器 / 对应应用。
     */
    private fun handleExternalUri(uri: Uri) {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val hostName = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val isGoofish = hostName == "goofish.com" || hostName.endsWith(".goofish.com")
        val itemId = uri.getQueryParameter("id") ?: uri.getQueryParameter("itemId")
        val isItemPath = (uri.path ?: "").contains("item", ignoreCase = true)
        if ((scheme == "http" || scheme == "https") && isGoofish && isItemPath && !itemId.isNullOrBlank()) {
            openInXianyuApp(itemId, uri)
        } else {
            openExternally(uri)
        }
    }

    private fun openInXianyuApp(itemId: String, original: Uri) {
        val id = URLEncoder.encode(itemId, "UTF-8")
        // 闲鱼的商品详情唤端 scheme；不同版本对 path 的兼容性不同，按常见形态依次尝试。
        val deepLinks = listOf(
            "fleamarket://item?id=$id&flutter=true&ignoreMiddle=true",
            "fleamarket://item?id=$id",
            "fleamarket://itemDetail?itemId=$id",
            "fleamarket://awesome_detail?itemId=$id&flutter=true",
        )
        for (link in deepLinks) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(XIANYU_PACKAGE)
            if (tryStart(intent)) return
        }
        // 部分闲鱼版本注册了自家 https 链接；显式指定包名，避免弹浏览器选择框。
        if (tryStart(Intent(Intent.ACTION_VIEW, original).setPackage(XIANYU_PACKAGE))) return
        toast("没有找到闲鱼 App，已改用浏览器打开")
        openExternally(original)
    }

    private fun tryStart(intent: Intent): Boolean {
        val target: Activity? = activity
        return try {
            if (target != null) {
                target.startActivity(intent)
            } else {
                context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun openExternally(uri: Uri) {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https" && scheme != "mailto" && scheme != "tel") {
            toast("不支持的链接")
            return
        }
        if (!tryStart(Intent(Intent.ACTION_VIEW, uri))) {
            toast("没有能打开这个链接的应用")
        }
    }

    private fun download(url: String, userAgent: String?, disposition: String?, mimeType: String?) {
        val externalFilesDir = host.externalFilesDir
        val baseDir = externalFilesDir ?: context.filesDir
        val directory = File(baseDir, "downloads")
        toast("开始下载…")
        XianyuRuntime.scope.launch {
            val result = runCatching {
                directory.mkdirs()
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 60_000
                connection.setRequestProperty("User-Agent", userAgent ?: "IX-Android-Plugin")
                MobileApi.cookieHeader(url)?.let { connection.setRequestProperty("Cookie", it) }
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val finalMime = connection.contentType ?: mimeType
                val file = File(directory, pickFileName(url, disposition, finalMime))
                connection.inputStream.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                connection.disconnect()
                file
            }
            XianyuRuntime.onMain {
                result.onSuccess { file ->
                    toast("已保存到 ${file.name}")
                    openFile(file, mimeType)
                }.onFailure { error ->
                    toast("下载失败：" + (error.message ?: error.javaClass.simpleName))
                }
            }
        }
    }

    private fun pickFileName(url: String, disposition: String?, mimeType: String?): String {
        var name = disposition?.let {
            Regex("filename\\*?=(?:UTF-8''|\"?)([^\";\\r\\n]+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)
        }.orEmpty()
        if (name.isBlank()) name = Uri.parse(url).lastPathSegment.orEmpty()
        name = runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name)
            .substringAfterLast('/')
            .replace(Regex("[\\\\:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
        if (name.isBlank()) name = "download-${System.currentTimeMillis()}"
        if (name.length > 80) name = name.takeLast(80)
        if (!name.contains('.')) {
            name += when {
                mimeType?.contains("pdf", true) == true -> ".pdf"
                mimeType?.contains("png", true) == true -> ".png"
                mimeType?.contains("jpeg", true) == true || mimeType?.contains("jpg", true) == true -> ".jpg"
                mimeType?.contains("csv", true) == true -> ".csv"
                mimeType?.contains("json", true) == true -> ".json"
                mimeType?.contains("zip", true) == true -> ".zip"
                else -> ""
            }
        }
        return name
    }

    private fun openFile(file: File, mimeType: String?) {
        val target = activity ?: return
        runCatching {
            val uri = FileProvider.getUriForFile(context, host.fileProviderAuthority, file)
            val type = mimeType ?: guessMime(file.name)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            target.startActivity(intent)
        }.onFailure {
            toast("文件已保存，但没有应用能打开它")
        }
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "json" -> "application/json"
        "jpeg", "jpg" -> "image/jpeg"
        "zip" -> "application/zip"
        "png" -> "image/png"
        "pdf" -> "application/pdf"
        "csv" -> "text/csv"
        else -> "text/plain"
    }

    private fun ensureFileLauncher(): ActivityResultLauncher<String>? {
        fileLauncher?.let { return it }
        return runCatching {
            val launcher = host.activityResultRegistry.register(
                "xianyu.file.${System.identityHashCode(this)}",
                ActivityResultContracts.GetContent(),
            ) { uri: Uri? ->
                fileCallback?.onReceiveValue(uri?.let { arrayOf(it) })
                fileCallback = null
            }
            fileLauncher = launcher
            launcher
        }.getOrNull()
    }

    private fun networkHint(): String {
        val where = ConfigStore.config(context)?.baseUrl ?: "服务器"
        return "确认 $where 可以从这台手机访问，并且后台服务在运行。"
    }

    private fun showErrorPage(heading: String, message: String) {
        val config = ConfigStore.config(context)
        val retryUrl = config?.let { "${it.baseUrl}$RETRY_PATH" } ?: "about:blank"
        val html = """
            <!doctype html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <style>
              html,body{height:100%;margin:0}
              body{background:#f5f7fb;font-family:system-ui,-apple-system,sans-serif;color:#0f172a;
                   display:flex;align-items:center;justify-content:center;padding:24px;box-sizing:border-box}
              .box{background:#fff;border:1px solid #e2e8f0;border-radius:18px;padding:26px 22px;
                   max-width:360px;text-align:center;box-shadow:0 18px 48px -32px rgba(15,23,42,.45)}
              h1{font-size:18px;margin:0 0 10px}
              p{font-size:13px;line-height:1.8;color:#5b6b84;margin:0 0 18px}
              .actions{display:flex;gap:10px;justify-content:center;flex-wrap:wrap}
              a{display:inline-flex;height:42px;padding:0 20px;align-items:center;border-radius:12px;
                background:#2d73eb;color:#fff;text-decoration:none;font-weight:600;font-size:13px}
              a.secondary{background:#fff;color:#2d73eb;border:1px solid #c7d7ef}
            </style></head><body><div class="box">
              <h1>${escape(heading)}</h1>
              <p>${escape(message)}</p>
              <div class="actions">
                <a href="${escape(retryUrl)}">重新连接</a>
                <a class="secondary" href="javascript:void(0)" onclick="XianyuNative.openServerSettings()">服务器设置</a>
              </div>
            </div></body></html>
        """.trimIndent()
        web?.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    override fun onCovered() {
        web?.onPause()
        MobileApi.flushCookies()
    }

    override fun onRevealed() {
        web?.onResume()
    }

    override fun onHostPause() {
        web?.onPause()
        MobileApi.flushCookies()
    }

    override fun onHostResume() {
        web?.onResume()
    }

    override fun onBack(): Boolean {
        val view = web ?: return false
        if (!view.canGoBack()) return false
        view.goBack()
        return true
    }

    override fun onDestroy() {
        web?.let {
            it.stopLoading()
            it.removeJavascriptInterface("XianyuNative")
            it.destroy()
        }
        web = null
        MobileApi.flushCookies()
    }

    companion object {
        const val TAG = "xianyu"
        const val RETRY_PATH = "/__byok_retry__"
        private const val XIANYU_PACKAGE = "com.taobao.idlefish"
        private const val MAX_DEFAULT_ACCOUNT_CHARS = 256 * 1024
    }
}
