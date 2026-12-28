package com.haifeng.motionhub.ui

import android.view.Window

/** 当前显示在最上层的模块宿主窗口（miuix 设置全屏 Dialog）。 */
object HostWindowRegistry {
    @Volatile
    private var active: Window? = null

    val activeWindow: Window? get() = active

    @Synchronized
    fun register(window: Window?) {
        if (window != null) active = window
    }

    @Synchronized
    fun unregister(window: Window?) {
        if (window != null && active === window) active = null
    }
}
