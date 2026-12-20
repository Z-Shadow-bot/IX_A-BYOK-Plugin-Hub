package com.xianyu.ui

import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.xianyu.XianyuRuntime
import com.xianyu.data.ConfigStore
import com.xianyu.data.ServerConfig
import com.xianyu.net.MobileApi
import kotlinx.coroutines.launch

/**
 * 服务器地址 / 接入令牌 / 服务端模型 Key 的配置页。
 * 首次进入（未配置）时由 [XianyuInstance] 打开；已配置后从 H5 的
 * 「系统设置 → 服务器设置」通过 JS 桥再次打开（editing = true）。
 */
class SetupScreen(
    private val editing: Boolean,
    private val onSaved: () -> Unit,
) : XyScreen() {
    private var urlField: EditText? = null
    private var tokenField: EditText? = null
    private var keyField: EditText? = null
    private var status: TextView? = null
    private var busy = false

    override fun onCreateView(): View {
        val scroll = ScrollView(context).apply {
            setBackgroundColor(Color.parseColor("#F5F7FB"))
            isFillViewport = true
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiKit.dp(context, 20)
            setPadding(pad, pad, pad, pad)
        }
        scroll.addView(column)

        column.addView(UiKit.title(context, if (editing) "服务器与模型" else "连接你的服务器"))
        column.addView(UiKit.space(context, 6))
        column.addView(
            UiKit.body(
                context,
                if (editing) "改完地址会重新建一次工作区会话；设备号不变，原来的任务和结果都还在。"
                else "闲鱼助手的抓取和 AI 分析都在一台服务器上跑。先把它连上，剩下的都在工作台里。"
            )
        )
        column.addView(UiKit.space(context, 16))

        val builtin = ConfigStore.builtinConfig(context)
        val urlCard = UiKit.card(context)
        urlCard.addView(UiKit.label(context, "服务器地址"))
        urlCard.addView(UiKit.space(context, 6))
        urlField = UiKit.field(
            context,
            ConfigStore.baseUrl(context).ifEmpty { builtin?.baseUrl.orEmpty() },
            "https://你的服务器域名或 IP",
            numeric = true,
        )
        urlCard.addView(urlField)
        urlCard.addView(UiKit.space(context, 4))
        urlCard.addView(UiKit.hint(context, "只填域名也可以，默认按 https 处理；局域网自建可以写 http://192.168.1.100:8000"))
        column.addView(urlCard)
        column.addView(UiKit.space(context, 12))

        val tokenCard = UiKit.card(context)
        tokenCard.addView(UiKit.label(context, "接入令牌"))
        tokenCard.addView(UiKit.space(context, 6))
        tokenField = UiKit.field(
            context,
            ConfigStore.appToken(context).ifEmpty { builtin?.appToken.orEmpty() },
            "服务器 .env 里的 GOOFISH_MOBILE_APP_TOKEN",
            secret = true,
        )
        tokenCard.addView(tokenField)
        tokenCard.addView(UiKit.space(context, 4))
        tokenCard.addView(UiKit.hint(context, "服务器没配这个值时，/api/mobile/* 会直接返回 503"))
        column.addView(tokenCard)
        column.addView(UiKit.space(context, 12))

        val hostLlm = com.xianyu.data.HostLlmConfigReader.read(host)
        val keyCard = UiKit.card(context)
        keyCard.addView(UiKit.label(context, "服务端模型 Key（可选）"))
        keyCard.addView(UiKit.space(context, 6))
        keyField = UiKit.field(
            context,
            ConfigStore.aiKey(context),
            if (hostLlm != null) "IX 已配置模型，留空即自动同步 IX 的 Key" else "sk-... 留空就沿用服务器上已配好的",
            secret = true,
        )
        keyCard.addView(keyField)
        keyCard.addView(UiKit.space(context, 4))
        keyCard.addView(
            UiKit.hint(
                context,
                if (hostLlm != null) {
                    "已检测到 IX 里的模型配置（${hostLlm.model.ifEmpty { "默认模型" }}）：进入闲鱼时会自动把 IX 的 Base URL、Key 和模型同步到服务器工作区，不需要在这里重复填写。"
                } else {
                    "AI 分析在服务器上跑。IX 里配好模型后会自动同步到服务器工作区；也可以在这里单独填一把给服务器用的 Key（加密存在本机）。"
                }
            )
        )
        column.addView(keyCard)
        column.addView(UiKit.space(context, 18))

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val test = UiKit.ghostButton(context, "测试连接") { runTest() }
        val save = UiKit.primaryButton(context, if (editing) "保存并重新连接" else "保存并进入") { runSave() }
        buttons.addView(test, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = UiKit.dp(context, 10)
        })
        buttons.addView(save, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(buttons)

        val statusView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setLineSpacing(UiKit.dp(context, 4).toFloat(), 1f)
            setPadding(0, UiKit.dp(context, 12), 0, 0)
            visibility = View.GONE
        }
        status = statusView
        column.addView(statusView)
        column.addView(UiKit.space(context, 8))
        column.addView(
            UiKit.hint(
                context,
                "工作区按设备自动创建，不需要账号密码。随时可以在这个页面换服务器 —— 换掉之后看到的是新服务器上这台设备的工作区。"
            )
        )

        if (editing) {
            column.addView(UiKit.space(context, 10))
            column.addView(
                UiKit.linkButton(context, "清除本机配置（保留设备号）") {
                    confirm("清除配置", "地址、令牌和模型 Key 都会被删掉，设备号保留。", "清除") {
                        ConfigStore.clearConfig(context)
                        toast("已清除")
                        onSaved()
                    }
                }
            )
        }
        return scroll
    }

    private fun readFields(): Triple<String, String, String> {
        val rawUrl = urlField?.text?.toString()?.trim().orEmpty()
        val token = tokenField?.text?.toString()?.trim().orEmpty()
        val typedKey = keyField?.text?.toString()?.trim().orEmpty()
        val existingKey = ConfigStore.aiKey(context)
        // 留空 = 沿用本机已保存的 Key（与输入框 hint 一致）。
        val key = typedKey.ifEmpty { existingKey }
        return Triple(rawUrl, token, key)
    }

    private fun runSave() {
        if (busy) return
        val (rawUrl, token, key) = readFields()
        val normalized = ConfigStore.normalizeBaseUrl(rawUrl)
        if (normalized == null) {
            showStatus("服务器地址不合法，至少要能看出协议和域名", true)
            return
        }
        if (token.isEmpty()) {
            showStatus("接入令牌不能为空 —— 服务器没有它会拒绝一切移动端请求", true)
            return
        }
        ConfigStore.save(context, normalized, token, key)
        toast("已保存")
        onSaved()
    }

    private fun runTest() {
        if (busy) return
        val (rawUrl, token, _) = readFields()
        val normalized = ConfigStore.normalizeBaseUrl(rawUrl)
        if (normalized == null) {
            showStatus("服务器地址不合法", true)
            return
        }
        busy = true
        showStatus("正在连接 $normalized …", false)
        val config = ServerConfig(normalized, token)
        val deviceId = ConfigStore.deviceId(context)
        XianyuRuntime.scope.launch {
            val health = MobileApi.health(config)
            if (health == null) {
                XianyuRuntime.onMain {
                    busy = false
                    showStatus("连不上 $normalized，检查地址、端口和网络", true)
                }
                return@launch
            }
            if (health.code == 404) {
                XianyuRuntime.onMain {
                    busy = false
                    showStatus("地址通了，但那个位置上没有闲鱼助手的后端（/health 404）", true)
                }
                return@launch
            }
            val session = MobileApi.ensureSession(config, deviceId)
            XianyuRuntime.onMain {
                busy = false
                if (session.token == null) {
                    showStatus(session.error ?: "建会话失败", true)
                } else {
                    showStatus("连接正常 · 工作区 ${session.user ?: "mobile_…"} · 可以保存了", false)
                }
            }
        }
    }

    private fun showStatus(text: String, error: Boolean) {
        status?.let {
            it.visibility = View.VISIBLE
            it.text = text
            it.setTextColor(Color.parseColor(if (error) "#DC2626" else "#166534"))
        }
    }
}
