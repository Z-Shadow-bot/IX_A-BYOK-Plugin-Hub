package com.xianyu

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.xianyu.data.ConfigStore
import com.xianyu.ui.Navigator
import com.xianyu.ui.SetupScreen
import com.xianyu.ui.WebScreen
import dev.ix.sdk.IxHost
import dev.ix.sdk.IxPluginInstance

/** 一次插件会话：把 Navigator 挂到宿主给的容器里，并把生命周期转发给当前页面。 */
internal class XianyuInstance(private val host: IxHost) : IxPluginInstance {
    private var navigator: Navigator? = null

    override fun onCreateContentView(context: Context, inflater: LayoutInflater, container: ViewGroup): View {
        XianyuRuntime.attach(host)
        val root = FrameLayout(context)
        val nav = Navigator(host, context, root)
        navigator = nav
        if (ConfigStore.isConfigured(context)) {
            nav.push(WebScreen())
        } else {
            nav.push(SetupScreen(false) { nav.reset(WebScreen()) })
        }
        return root
    }

    override fun onResume() {
        navigator?.dispatchHostResume()
    }

    override fun onPause() {
        navigator?.dispatchHostPause()
    }

    override fun onBackPressed(): Boolean = navigator?.onBack() ?: false

    override fun onDestroy() {
        navigator?.destroy()
        navigator = null
        XianyuRuntime.detach()
    }
}
