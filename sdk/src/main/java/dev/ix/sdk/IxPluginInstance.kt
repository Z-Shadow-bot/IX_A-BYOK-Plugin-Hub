package dev.ix.sdk

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup

/**
 * 一个插件会话。
 *
 * 生命周期与宿主里承载它的全屏页面绑定，顺序为
 * onCreateContentView → onStart → onResume → (onPause → onStop)* → onDestroy。
 *
 * 插件不使用 Fragment / Activity，原因是宿主无法在运行时把插件里声明的 Activity
 * 注册进系统，而 Fragment 又强依赖宿主 Activity 的资源上下文。直接返回一个 View
 * 是最稳的做法：视图树挂在宿主页面上，插件仍然可以用自己的 LayoutInflater 和
 * Resources 解析自己的布局。
 */
interface IxPluginInstance {

    /**
     * 创建插件的根视图。
     *
     * @param context 已绑定插件资源与插件 ClassLoader 的上下文，插件内所有
     *                `context.resources`、`context.getString()` 都指向插件自己的资源表
     * @param inflater 由插件主题包装过的 LayoutInflater，用它解析插件布局
     * @param container 宿主提供的容器，仅用于生成 LayoutParams，不要把它加入视图树
     */
    fun onCreateContentView(
        context: Context,
        inflater: LayoutInflater,
        container: ViewGroup,
    ): View

    fun onStart() = Unit

    fun onResume() = Unit

    fun onPause() = Unit

    fun onStop() = Unit

    fun onDestroy() = Unit

    /**
     * 返回 true 表示插件自己消费了返回键（例如内部还有二级页面），
     * 返回 false 时宿主会退出插件页面回到菜单。
     */
    fun onBackPressed(): Boolean = false
}
