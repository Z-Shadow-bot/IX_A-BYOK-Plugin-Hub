package com.xianyu.data

import dev.ix.sdk.IxHost

/** 宿主 IX「大模型设置」里当前生效的模型配置。 */
internal data class HostLlmConfig(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
)

/**
 * 把 IX 里已经配好的模型配置同步给闲鱼服务器，做到"只配一次"。
 *
 * IX 的 SDK 只暴露 IxLlm（聊天方法），故意不提供 baseUrl / apiKey 的读取接口。
 * 但闲鱼的 AI 分析跑在远端 Python 后端，必须把真实 Key 交给服务器工作区，
 * 所以这里在尽力而为地读取宿主配置；读不到就返回 null，调用方退回
 * SetupScreen 里手动填写的"服务端模型 Key"。将来宿主若提供正式的只读配置接口，
 * 只需替换这个读取实现，其余调用方不变。
 */
internal object HostLlmConfigReader {
    fun read(host: IxHost?): HostLlmConfig? {
        val activity = host?.activity ?: return null
        return try {
            val app = activity.applicationContext
            val store = app.javaClass.getMethod("getConfigStore").invoke(app) ?: return null
            val config = store.javaClass.getMethod("load").invoke(store) ?: return null
            val baseUrl = (config.javaClass.getMethod("getBaseUrl").invoke(config) as? String).orEmpty().trim()
            val apiKey = (config.javaClass.getMethod("getApiKey").invoke(config) as? String).orEmpty().trim()
            val model = (config.javaClass.getMethod("getModel").invoke(config) as? String).orEmpty().trim()
            if (apiKey.isEmpty()) null else HostLlmConfig(baseUrl, apiKey, model)
        } catch (t: Throwable) {
            host?.log("xianyu", "read host llm config failed: ${t.javaClass.simpleName}")
            null
        }
    }
}
