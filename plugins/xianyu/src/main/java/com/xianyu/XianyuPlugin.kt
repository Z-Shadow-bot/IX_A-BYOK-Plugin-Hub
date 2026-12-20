package com.xianyu

import dev.ix.sdk.IxHost
import dev.ix.sdk.IxPlugin
import dev.ix.sdk.IxPluginInstance

/**
 * 闲鱼助手插件入口。
 *
 * 前身是 BYOK 三合一 APK 的"闲鱼助手"页：手机端只是外壳，抓取（Playwright）和
 * AI 分析都在用户自己的服务器上。改造成 IX 插件时移除了硬编码的服务器地址和
 * 接入令牌，改为首次进入时由 [com.xianyu.ui.SetupScreen] 填写。
 */
class XianyuPlugin : IxPlugin {
    override fun create(host: IxHost): IxPluginInstance = XianyuInstance(host)
}
