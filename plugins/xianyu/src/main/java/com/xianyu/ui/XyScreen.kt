package com.xianyu.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.view.View
import dev.ix.sdk.IxHost

/** 插件内部页面的基类（替代原 APK 里的 Activity）。由 [Navigator] 管理挂载与生命周期。 */
abstract class XyScreen {
    internal lateinit var nav: Navigator
    private var view: View? = null

    protected val host: IxHost get() = nav.host
    protected val context: Context get() = nav.context
    protected val activity: Activity? get() = nav.activity

    protected abstract fun onCreateView(): View

    internal fun attach(nav: Navigator): View {
        this.nav = nav
        val created = onCreateView()
        this.view = created
        onBound()
        return created
    }

    internal fun detach() {
        this.view = null
        runCatching { onDestroy() }
    }

    fun getView(): View? = view

    protected open fun onBound() = Unit
    open fun onShown() = Unit
    open fun onCovered() = Unit
    open fun onRevealed() = Unit
    open fun onHostPause() = Unit
    open fun onHostResume() = Unit
    open fun onBack(): Boolean = false
    open fun onDestroy() = Unit

    protected fun toast(message: CharSequence) {
        host.toast(message)
    }

    protected fun confirm(
        title: CharSequence,
        message: CharSequence,
        positive: CharSequence,
        negative: CharSequence = "取消",
        onConfirm: () -> Unit,
    ) {
        val builder = activity?.let { AlertDialog.Builder(it) } ?: AlertDialog.Builder(context)
        builder.setTitle(title)
            .setMessage(message)
            .setPositiveButton(positive) { _, _ -> onConfirm() }
            .setNegativeButton(negative, null)
            .show()
    }
}
