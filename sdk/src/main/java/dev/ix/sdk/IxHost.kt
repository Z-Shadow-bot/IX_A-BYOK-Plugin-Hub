package dev.ix.sdk

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import androidx.activity.result.ActivityResultRegistry
import java.io.File

/**
 * 宿主暴露给插件的能力集合。
 *
 * 关键约束：插件拿不到大模型 API Key。所有模型调用都经过 [IxLlm]，由宿主进程注入
 * 鉴权头、选择模型、记账额度。插件即使被反编译也读不到密钥，这是把三个应用的
 * 配置收敛到 IX 一次的核心机制。
 *
 * v2 增加的是一整套"被 Android 清单绑死的能力"：前台服务、通知图标、定时广播、
 * FileProvider。插件没有自己的清单，这些资源全都是宿主的，所以必须由宿主代理：
 * 插件只表达"我要做什么"，具体怎么落到系统上由宿主决定。
 */
interface IxHost {

    /** 当前插件的 id，与 plugin.json 中一致。 */
    val pluginId: String

    /** 当前插件的版本名。 */
    val pluginVersion: String

    /** 宿主实现的插件契约版本，插件可用它做能力探测。 */
    val sdkVersion: Int

    /** 大模型能力。调用前建议先用 [isLlmReady] 判断是否已配置。 */
    val llm: IxLlm

    /** 宿主是否已经配置好 baseUrl / apiKey / 模型，可以直接调用大模型。 */
    fun isLlmReady(): Boolean

    /** 打开宿主的模型配置页，供插件在没有配置时引导用户。 */
    fun openLlmSettings()

    /** 在宿主界面弹一条提示。 */
    fun toast(message: CharSequence)

    /** 写入宿主日志，便于排查插件问题。 */
    fun log(tag: String, message: String)

    // ---------------------------------------------------------------- 运行环境

    /**
     * 插件自己的 Application 级上下文。
     *
     * 它把资源表、ClassLoader、私有目录全部指向插件，但 `packageName` 仍然是宿主的——
     * 因为插件没有自己的包，通知、权限、FileProvider 都得用宿主身份。
     *
     * 插件里凡是长期存活的对象（数据库、日志器、后台任务）都应该用这个上下文，
     * 不要持有 Activity。
     */
    val context: Context

    /** 插件私有数据目录（`context.filesDir` 已指向这里，通常不需要直接用）。 */
    val dataDir: File

    /** 插件的外部私有目录，用于放下载的附件、日志等用户可见的文件。 */
    val externalFilesDir: File?

    /**
     * 承载插件的宿主 Activity，仅在界面的生命周期内有效；后台任务里为 null。
     *
     * 打开浏览器、分享、系统设置页这类"必须由 Activity 发起"的跳转要用它，
     * 不要用 [context]（后者没有窗口）。
     */
    val activity: Activity?

    /**
     * 宿主的 ActivityResultRegistry。
     *
     * 插件要通过系统文件选择器导出/导入文件时，必须借这个注册表发起请求，
     * 因为只有真正的 Activity 才能拿到 onActivityResult。
     * 用法：`register(key, contract, callback).launch(input)`，
     * key 必须全局唯一（建议带上前缀和随机串）。
     */
    val activityResultRegistry: ActivityResultRegistry

    // -------------------------------------------------------------------- 文件

    /**
     * 宿主的 FileProvider authority。
     *
     * 插件把自己的私有文件交给别的应用打开时，用
     * `FileProvider.getUriForFile(host.context, host.fileProviderAuthority, file)`。
     */
    val fileProviderAuthority: String

    // -------------------------------------------------------------------- 通知

    /**
     * 通知栏小图标资源 id。
     *
     * 必须用宿主的资源 id：通知由 SystemUI 渲染，它会拿宿主的包名去解析图标，
     * 插件资源表里的 id 在那里无效，会变成空白方块或者抛异常。
     */
    val notificationIconResId: Int

    /** 指向"打开本插件"的 PendingIntent，用作通知的点击目标。 */
    fun launchPendingIntent(): PendingIntent

    /**
     * 带参数的版本：点通知进来时，插件能从 [launchArgs] 读到这些参数。
     * 例如把 `open=report, report_id=12` 放进去，插件就能直接打开那份日报。
     */
    fun launchPendingIntent(args: android.os.Bundle?): PendingIntent

    /**
     * 宿主拉起插件时携带的参数，没有则为 null。
     *
     * 典型用法：插件从通知点进来时，通知里带 `{"open":"report","report_id":123}`，
     * 插件据此直接打开对应页面，而不是让用户再从首页点一遍。
     */
    val launchArgs: android.os.Bundle?

    /** 申请通知权限。插件没有自己的清单，只能请宿主代为申请。 */
    fun requestNotificationPermission()

    /** 当前是否已经有通知权限（Android 13 以下恒为 true）。 */
    fun hasNotificationPermission(): Boolean

    /**
     * 发一条用户可见的通知（日报、待办提醒这类"需要看一眼"的消息）。
     *
     * 插件不能自己发通知，原因不是权限而是资源：通知渠道必须在清单里预建、
     * 小图标必须能在宿主包名下解析。所以插件只交内容，宿主用自己的渠道和图标发。
     *
     * @param id 插件内唯一即可；同 id 重复调用是更新而不是叠加
     * @param launchArgs 用户点通知后带进 [IxPlugin.launchArgs] 的参数
     */
    fun notify(id: Int, title: String, text: String, launchArgs: android.os.Bundle? = null)

    /** 撤掉 [notify] 发出去的那条通知。 */
    fun cancelNotification(id: Int)

    // ---------------------------------------------------------------- 后台任务

    /**
     * 启动插件的后台任务，由宿主的前台服务承载。
     *
     * 插件不能自己声明 Service，长跑任务（轮询同步、下载）必须挂到宿主的前台服务上，
     * 否则息屏后会被系统冻结。任务实现见 [IxBackgroundTask]。
     *
     * @return true 表示已启动；false 表示插件没有实现后台任务，或系统拒绝了前台服务
     */
    fun startBackgroundTask(): Boolean

    /** 停止后台任务（同时撤销前台服务）。 */
    fun stopBackgroundTask()

    /** 后台任务当前是否在运行。 */
    fun isBackgroundTaskRunning(): Boolean

    /**
     * 更新常驻通知的正文，例如"已连接电脑，收到 3 条新消息"。
     *
     * 宿主内部做了节流，但插件仍应按状态变化调用，不要每收一条消息就调一次。
     */
    fun setBackgroundStatus(text: String)

    // -------------------------------------------------------------------- 定时

    /**
     * 安排一次性定时回调，触发时宿主调用 `IxPlugin.onAlarm(host, tag)`。
     *
     * 同一个 tag 重复安排会覆盖前一次。底层用系统的 `setAndAllowWhileIdle`，
     * 息屏/Doze 下也能在几分钟内送达，但不保证毫秒级精确——提醒类场景够用。
     */
    fun scheduleAlarm(tag: String, triggerAtMillis: Long)

    /** 取消某个 tag 的定时回调。 */
    fun cancelAlarm(tag: String)
}
