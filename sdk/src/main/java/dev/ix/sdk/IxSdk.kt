package dev.ix.sdk

/**
 * IX 插件契约的全局常量。
 *
 * 这里的版本号是宿主与插件之间的兼容性基线：
 * 宿主向后兼容 [SDK_VERSION] 及之前两个大版本的接口，插件在 plugin.json 的
 * requiredSdk 字段里声明自己需要的版本，不匹配时宿主会拒绝加载而不是崩溃。
 */
object IxSdk {

    /**
     * 当前插件契约（SDK）主版本号。接口有不兼容变更时才递增。
     *
     * v2：宿主开始代理前台服务、通知图标、定时广播、FileProvider，并给插件一个
     * 独立的 Application 级上下文与私有目录。这一步是被"群消息秘书"这类
     * 长跑型应用逼出来的——它不能自己声明 Service，而轮询必须活过息屏。
     */
    const val SDK_VERSION: Int = 2

    /** 一官方（自研）插件 id 前缀，宿主对该前缀的插件授予最高信任等级。 */
    const val FIRST_PARTY_ID_PREFIX: String = "dev.ix.plugin."

    /** 第三方插件 id 前缀，保留给将来开放生态时使用。 */
    const val THIRD_PARTY_ID_PREFIX: String = "user."

    /** plugin.json 中允许出现的权限标识。 */
    val KNOWN_PERMISSIONS: Set<String> = setOf(
        "llm",           // 调用宿主提供的大模型能力
        "network",       // 自行发起网络请求
        "storage",       // 读写宿主分配的应用私有目录
        "notifications", // 通过宿主发用户可见的通知
        "background",    // 使用宿主的常驻前台服务跑长任务
        "camera",
        "microphone",
        "clipboard",
        "location",      // 定位：宿主清单里声明权限，插件通过 ActivityResultRegistry 申请
    )

    /** 判断插件 id 是否合法：必须符合反向域名风格，且不包含路径分隔符。 */
    fun isValidPluginId(id: String): Boolean {
        if (id.isBlank() || id.length > 128) return false
        if (id.contains('/') || id.contains('\\') || id.contains("..")) return false
        return Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$").matches(id)
    }
}
