package com.haifeng.motionhub.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.KeyEvent
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.haifeng.motionhub.R
import com.haifeng.motionhub.core.HookEnv

/** 快手设置入口点击后打开的 miuix 全屏设置页。 */
object MotionSettingsEntry {
    fun show(activity: Activity) {
        if (Build.VERSION.SDK_INT < 31) {
            showFallback(activity)
            return
        }
        try {
            MotionSettingsDialog.show(activity)
        } catch (t: Throwable) {
            HookEnv.log("open miuix settings failed", t)
            showFallback(activity)
        }
    }

    private fun showFallback(activity: Activity) {
        runCatching {
            AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("MotionHub")
                .setMessage("设置界面需要 Android 12 及以上系统；当前系统版本较低，模块设置暂不可用。")
                .setPositiveButton("确定", null)
                .show()
        }
    }
}

internal object MotionSettingsDialog {
    fun show(activity: Activity) {
        val controller = SettingsController()
        val dialog = Dialog(activity, R.style.Theme_MotionHub_FullScreenDialog)
        val composeHost = DialogComposeHost(dialog.context).apply {
            setContent {
                MotionSettingsTheme {
                    MotionSettingsScreen(
                        controller = controller,
                        onDismiss = { dialog.dismiss() }
                    )
                }
            }
        }
        dialog.setContentView(composeHost)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                // 拦截 DOWN/UP，避免底层 Dialog 在 UP 之前抢先取消窗口
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled && controller.back()) {
                    dialog.dismiss()
                }
                true
            } else {
                false
            }
        }
        dialog.setOnShowListener {
            val window = dialog.window ?: return@setOnShowListener
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.setDecorFitsSystemWindows(window, false)
            HostWindowRegistry.register(window)
            val dark = (activity.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            WindowInsetsControllerCompat(window, composeHost).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        dialog.setOnDismissListener {
            HostWindowRegistry.unregister(dialog.window)
        }
        dialog.show()
    }
}
