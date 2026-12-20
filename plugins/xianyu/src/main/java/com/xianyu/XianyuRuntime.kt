package com.xianyu

import android.os.Handler
import android.os.Looper
import dev.ix.sdk.IxHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 进程级共享状态：宿主引用、网络协程作用域、主线程投递。 */
object XianyuRuntime {
    @Volatile
    var host: IxHost? = null
        private set

    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val main = Handler(Looper.getMainLooper())

    fun attach(source: IxHost) {
        host = source
    }

    fun detach() {
        host = null
    }

    fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            main.post(block)
        }
    }
}
