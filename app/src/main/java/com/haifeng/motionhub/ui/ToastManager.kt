package com.haifeng.motionhub.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import com.haifeng.motionhub.core.HookEnv

/**
 * 模块自定义 Toast。
 * 同一时间只显示一个，优先挂到模块窗口/宿主 Activity，后台或无可用窗口时尝试悬浮窗，最终回退系统 Toast。
 */
object ToastManager {
    private lateinit var app: Application
    private val mainHandler = Handler(Looper.getMainLooper())

    private var current: View? = null
    private var windowManager: WindowManager? = null
    private var dismissJob: Runnable? = null
    private var fadeJob: Runnable? = null

    val isShowing: Boolean get() = current != null

    fun init(application: Application) {
        app = application
    }

    fun show(
        message: String,
        autoDismissMillis: Long = 2_500,
        anchor: Activity? = null,
        anchorWindow: Window? = null,
    ) {
        mainHandler.post {
            cancelJobs()
            removeCurrent()
            showLocked(message, autoDismissMillis, anchor, anchorWindow)
        }
    }

    fun dismiss() {
        mainHandler.post {
            cancelJobs()
            val view = current ?: return@post
            val job = Runnable { if (current === view) removeCurrent() }
            fadeJob = job
            view.animate().alpha(0f).translationY(-dp(view.context, 8).toFloat()).setDuration(200)
                .withEndAction(job).start()
        }
    }

    private fun showLocked(
        message: String,
        autoDismissMillis: Long,
        anchor: Activity?,
        anchorWindow: Window?,
    ) {
        val activity = (anchor?.takeIf { !it.isFinishing && !it.isDestroyed }
            ?: HookEnv.topActivity?.takeIf { !it.isFinishing && !it.isDestroyed })
        val view = buildView(message, activity)
        val targetWindow = anchorWindow ?: HostWindowRegistry.activeWindow
        val attached = when {
            targetWindow != null && attachToWindow(targetWindow, view) -> true
            HookEnv.isForeground && activity != null && attachToActivity(activity, view) -> true
            attachOverlay(view) -> true
            else -> false
        }
        if (!attached) {
            fallbackToast(message)
            return
        }
        current = view
        view.alpha = 0f
        view.translationY = -dp(view.context, 8).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(200).start()
        if (autoDismissMillis > 0) {
            dismissJob = Runnable { dismiss() }
            mainHandler.postDelayed(dismissJob!!, if (autoDismissMillis < 600) 600 else autoDismissMillis)
        }
    }

    private fun buildView(message: String, activity: Activity?): ToastView = ToastView(
        activity ?: HookEnv.topActivity ?: if (::app.isInitialized) app else HookEnv.hostContext
    ).apply {
        setMessage(message)
        elevation = dp(context, 8).toFloat()
    }

    private fun attachToWindow(window: Window, view: View): Boolean = runCatching {
        val decor = window.decorView as? ViewGroup ?: return@runCatching false
        val context = decor.context
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = statusBarHeight(context) + dp(context, 56) + dp(context, 8)
        }
        decor.addView(view, params)
        true
    }.getOrDefault(false)

    private fun attachToActivity(activity: Activity, view: View): Boolean = runCatching {
        val decor = activity.window?.decorView as? ViewGroup ?: return@runCatching false
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = statusBarHeight(activity) + titleBarHeight(activity) + dp(activity, 8)
        }
        decor.addView(view, params)
        true
    }.getOrDefault(false)

    private fun titleBarHeight(activity: Activity): Int {
        val actionBar = activity.actionBar
        return actionBar?.takeIf { it.isShowing }?.height?.takeIf { it > 0 } ?: dp(activity, 56)
    }

    private fun attachOverlay(view: View): Boolean {
        if (!::app.isInitialized) return false
        if (android.os.Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(app)) return false
        return runCatching {
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = statusBarHeight(app) + dp(app, 20)
            }
            wm.addView(view, params)
            windowManager = wm
            true
        }.getOrDefault(false)
    }

    private fun removeCurrent() {
        val view = current ?: return
        current = null
        runCatching { (view.parent as? ViewGroup)?.removeView(view) }
        val wm = windowManager
        windowManager = null
        if (wm != null) runCatching { wm.removeView(view) }
    }

    private fun cancelJobs() {
        dismissJob?.let { mainHandler.removeCallbacks(it) }
        fadeJob?.let { mainHandler.removeCallbacks(it) }
        dismissJob = null
        fadeJob = null
    }

    private fun fallbackToast(message: String) {
        runCatching {
            val context = if (::app.isInitialized) app else HookEnv.hostContext
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun statusBarHeight(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else dp(context, 24)
    }
}
