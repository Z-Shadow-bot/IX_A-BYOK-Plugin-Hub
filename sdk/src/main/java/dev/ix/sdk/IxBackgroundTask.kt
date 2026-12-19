package dev.ix.sdk

import android.os.Bundle

/**
 * 后台任务的能力约定。
 *
 * 插件没有自己的 AndroidManifest，因此不能声明 Service。需要长跑的任务（轮询同步、
 * 批量下载、日志上报）通过这个接口交给宿主：宿主用自己声明的前台服务承载，
 * 负责常驻通知、进程保活和系统限制的兜底。
 *
 * 实现方式是让入口类同时实现 [IxPlugin] 与 [IxBackgroundTask]：
 *
 * ```
 * class MyPlugin : IxPlugin, IxBackgroundTask {
 *     override fun create(host: IxHost): IxPluginInstance = ...
 *     override fun createBackground(host: IxHost): IxBackgroundInstance = MyTask(host)
 * }
 * ```
 *
 * 宿主会保证：同一时刻每个插件最多只有一个 [IxBackgroundInstance]；
 * 用户点"停止"、插件被卸载、APP 数据被清除时都会调用 [IxBackgroundInstance.onStop]。
 */
interface IxBackgroundTask {

    /**
     * 创建后台任务实例。宿主每次启动任务时调用一次。
     *
     * 这里返回的对象在服务存活期间一直存在，不要持有 Activity；要弹通知用
     * [IxHost.context] 与 [IxHost.launchPendingIntent]。
     */
    fun createBackground(host: IxHost): IxBackgroundInstance
}

/**
 * 一次后台任务的会话。
 *
 * 生命周期：onStart → (onAction)* → onStop。
 * [onStart] 必须尽快返回——宿主在服务启动的几秒内要完成 startForeground，
 * 超时会崩溃。需要长跑的工作一律自己开协程。
 */
interface IxBackgroundInstance {

    /** 任务开始。宿主已经完成了 startForeground。 */
    fun onStart()

    /** 任务结束，必须停掉所有协程、释放 wakeLock。之后不会再有回调。 */
    fun onStop()

    /**
     * 常驻通知上的按钮文案，例如"生成日报"；返回 null 表示不需要按钮。
     * 宿主只在任务启动时读一次，运行期不会变。
     */
    val actionLabel: String?

    /**
     * 用户点了常驻通知的按钮。
     *
     * @param action 目前只有 [ACTION_PRIMARY]，留给将来扩展
     */
    fun onAction(action: String) = Unit

    /** 完成任务后想在界面上补充的统计信息（可选）。 */
    fun stats(): Bundle? = null

    companion object {
        const val ACTION_PRIMARY = "primary"
    }
}
