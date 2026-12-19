package dev.ix.plugin.hello

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import dev.ix.sdk.IxChatRequest
import dev.ix.sdk.IxHost
import dev.ix.sdk.IxLlmException
import dev.ix.sdk.IxMessage
import dev.ix.sdk.IxPlugin
import dev.ix.sdk.IxPluginInstance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 最小可用示例插件。
 *
 * 它刻意只依赖两样东西：
 * - 自己的 res/layout/plugin_hello.xml —— 用来验证插件资源表能被正确加载
 * - 宿主的 IxLlm —— 用来验证"配置一次、三个插件共用"
 *
 * 如果这个插件能在 IX 里正常打开并流式输出，说明整条链路（验签、解压、只读、
 * 类加载、资源加载、上下文注入、密钥隔离）都是通的。
 */
class HelloPlugin : IxPlugin {

    override fun create(host: IxHost): IxPluginInstance = HelloPluginInstance(host)
}

private class HelloPluginInstance(private val host: IxHost) : IxPluginInstance {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    private var output: TextView? = null
    private var progress: ProgressBar? = null
    private var notConfigured: TextView? = null
    private var openSettings: Button? = null
    private var send: Button? = null

    override fun onCreateContentView(
        context: Context,
        inflater: LayoutInflater,
        container: ViewGroup,
    ): View {
        val view = inflater.inflate(R.layout.plugin_hello, container, false)

        val input = view.findViewById<EditText>(R.id.input)
        output = view.findViewById(R.id.output)
        progress = view.findViewById(R.id.progress)
        notConfigured = view.findViewById(R.id.notConfigured)
        openSettings = view.findViewById(R.id.openSettings)
        send = view.findViewById(R.id.send)

        openSettings?.setOnClickListener { host.openLlmSettings() }
        send?.setOnClickListener { ask(input.text.toString()) }

        refreshReadiness()
        host.log("Hello", "界面已创建，sdkVersion=${host.sdkVersion}")
        return view
    }

    /**
     * 用户可能在宿主里刚配好模型就返回，这时不能还显示"未配置"。
     * 每次回到前台都重新问一次宿主的状态，是插件侧的常规做法。
     */
    override fun onResume() {
        refreshReadiness()
    }

    private fun refreshReadiness() {
        val ready = host.isLlmReady()
        notConfigured?.visibility = if (ready) View.GONE else View.VISIBLE
        openSettings?.visibility = if (ready) View.GONE else View.VISIBLE
        send?.isEnabled = ready
    }

    private fun ask(prompt: String) {
        val question = prompt.trim().ifEmpty { "用三句话介绍一下你自己" }
        job?.cancel()
        output?.text = ""
        progress?.visibility = View.VISIBLE

        job = scope.launch {
            try {
                host.llm
                    .chatStream(IxChatRequest(listOf(IxMessage.user(question))))
                    .collect { chunk ->
                        if (chunk.done) {
                            progress?.visibility = View.GONE
                        } else {
                            output?.append(chunk.delta)
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IxLlmException) {
                output?.text = if (e.isAuthError) {
                    "鉴权失败，请检查 IX 里的 API Key：${e.message}"
                } else {
                    "调用失败：${e.message}"
                }
                progress?.visibility = View.GONE
            } catch (t: Throwable) {
                output?.text = "插件内部错误：${t.message}"
                progress?.visibility = View.GONE
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        output = null
        progress = null
        notConfigured = null
        openSettings = null
        send = null
    }
}
