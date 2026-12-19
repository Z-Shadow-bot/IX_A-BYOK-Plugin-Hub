package dev.ix.sdk

/**
 * 插件入口。
 *
 * 插件把实现了该接口的类名写进 plugin.json 的 entryClass 字段，宿主用独立的
 * DexClassLoader 加载这个类并实例化。类必须：
 * - public 且不是内部类
 * - 提供公开的无参构造函数
 * - 只依赖 android.* 与 dev.ix.sdk.*（SDK 由宿主提供，插件里 compileOnly 引用）
 *
 * 入口类在进程内是单例：同一个插件在一个进程里只会被创建一次，界面会话
 * （[create]）可以有很多次。所以放在对象或字段里的状态既能跨页面保留，
 * 也能被后台任务和定时回调看到。
 */
interface IxPlugin {

    /**
     * 创建插件实例。宿主每次进入插件都会调用一次，返回的对象负责该次会话的界面与生命周期。
     * 这里是插件真正开始执行代码的位置，异常必须自行捕获，抛出会导致宿主展示错误页。
     */
    fun create(host: IxHost): IxPluginInstance

    /**
     * 宿主开机、或进程被系统回收后重新拉起时的回调。
     *
     * 返回 true 表示"我上次处于运行状态，请帮我恢复后台任务"，宿主会立刻尝试
     * 启动前台服务并调用 [IxBackgroundTask.createBackground]。
     *
     * 注意：Android 15 起，从开机广播启动部分类型的前台服务会被系统拒绝，宿主已经
     * 做了捕获。插件不能只靠这个回调：请把"是否启用"持久化，并在用户下次打开界面时
     * 再检查一次，缺一次恢复也不影响用户看到的状态。
     */
    fun onAutoStart(host: IxHost): Boolean = false

    /**
     * [IxHost.scheduleAlarm] 安排的定时器到点了。
     *
     * @param tag 排定时用的标识，由插件自己定义
     */
    fun onAlarm(host: IxHost, tag: String) = Unit
}
