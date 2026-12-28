package com.haifeng.motionhub.core.hook.item.api

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.SimpleActivityCallbacks
import com.haifeng.motionhub.core.hook.annotation.API
import com.haifeng.motionhub.core.hook.base.BaseHookItem
import com.haifeng.motionhub.core.util.HostVersion
import com.haifeng.motionhub.ui.ToastManager
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 版本门禁：支持快手 14.11.20.51705、14.11.40.51911。
 * 版本不支持时不加载任何功能、不显示设置入口，并在用户打开快手首页时弹出对话框说明。
 */
@API("版本校验")
object VersionGate : BaseHookItem() {
    override val loadInSafeMode: Boolean get() = true
    private val dialogShown = AtomicBoolean(false)

    override fun loadHook(classLoader: ClassLoader) {
        if (HostVersion.isSupported()) return
        HookEnv.hostApp.registerActivityLifecycleCallbacks(object : SimpleActivityCallbacks() {
            override fun onActivityResumed(activity: Activity) {
                if (HostVersion.isSupported()) return
                if (activity.javaClass.name != "com.yxcorp.gifshow.HomeActivity") return
                if (!dialogShown.compareAndSet(false, true)) return
                showUnsupportedDialog(activity)
            }
        })
    }

    private fun showUnsupportedDialog(activity: Activity) {
        val message = buildString {
            append("当前快手版本：").append(HookEnv.hostVersionLabel).append('\n')
            append("MotionHub 仅适配快手 ").append(HostVersion.SUPPORTED_VERSION_NAMES).append("，")
            append("当前版本不支持，模块功能不会生效。")
        }
        val shown = runCatching {
            if (activity.isFinishing || activity.isDestroyed) return@runCatching false
            AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("MotionHub 版本不支持")
                .setMessage(message)
                .setPositiveButton("确定", null)
                .setCancelable(true)
                .show()
            true
        }.onFailure { HookEnv.log("show version dialog failed", it) }.getOrDefault(false)
        if (!shown) {
            HookEnv.runOnUi { ToastManager.show("MotionHub：当前快手版本不支持，仅适配 ${HostVersion.SUPPORTED_VERSION_NAMES}") }
        }
    }
}
