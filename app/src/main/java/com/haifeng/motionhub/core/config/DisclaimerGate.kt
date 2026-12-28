package com.haifeng.motionhub.core.config

import com.haifeng.motionhub.core.storage.JsonStore
import com.haifeng.motionhub.core.storage.MotionStorage
import java.io.File

/**
 * 首次打开 MotionHub 设置页时展示的免责声明。
 * 用户输入「我知道了」并确认后才写入 accepted，重启快手后功能才会加载。
 */
object DisclaimerGate {
    private val store by lazy { JsonStore(File(MotionStorage.dir, "disclaimer.json")) }

    @Volatile
    private var cached: Boolean? = null

    fun accepted(): Boolean {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: store.getBoolean("accepted", false).also { cached = it }
        }
    }

    @Synchronized
    fun accept() {
        cached = true
        store.put("accepted", true)
        store.saveNow()
    }
}
