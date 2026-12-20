package com.xianyu.ui

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import dev.ix.sdk.IxHost

/** 插件内部的页面栈。栈深度大于 1 时返回键先弹栈，否则交给宿主退出插件。 */
class Navigator(
    val host: IxHost,
    val context: Context,
    private val container: FrameLayout,
) {
    private val stack = ArrayList<XyScreen>()

    val activity: Activity? get() = host.activity
    val current: XyScreen? get() = stack.lastOrNull()
    val depth: Int get() = stack.size

    fun reset(screen: XyScreen) {
        while (stack.isNotEmpty()) destroyTop(false)
        push(screen)
    }

    fun push(screen: XyScreen) {
        stack.lastOrNull()?.let { previous ->
            previous.getView()?.visibility = View.GONE
            runCatching { previous.onCovered() }
        }
        val view = screen.attach(this)
        container.addView(view, matchParent())
        stack.add(screen)
        runCatching { screen.onShown() }
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        destroyTop(true)
        return true
    }

    fun onBack(): Boolean {
        val top = stack.lastOrNull() ?: return false
        val consumed = runCatching { top.onBack() }.getOrDefault(false)
        if (consumed) return true
        if (stack.size <= 1) return false
        destroyTop(true)
        return true
    }

    fun destroy() {
        while (stack.isNotEmpty()) destroyTop(false)
    }

    fun dispatchHostPause() {
        stack.lastOrNull()?.let { runCatching { it.onHostPause() } }
    }

    fun dispatchHostResume() {
        stack.lastOrNull()?.let { runCatching { it.onHostResume() } }
    }

    private fun destroyTop(reveal: Boolean) {
        val top = stack.removeLastOrNull() ?: return
        top.getView()?.let { container.removeView(it) }
        top.detach()
        if (reveal) {
            val revealed = stack.lastOrNull() ?: return
            val view = revealed.getView()
            if (view != null) {
                if (view.parent == null) container.addView(view, matchParent())
                view.visibility = View.VISIBLE
            }
            runCatching { revealed.onRevealed() }
        }
    }

    private fun matchParent() = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT,
    )
}
