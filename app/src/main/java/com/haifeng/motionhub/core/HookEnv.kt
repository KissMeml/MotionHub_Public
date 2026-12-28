package com.haifeng.motionhub.core

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.libxposed.api.XposedModule
import com.haifeng.motionhub.core.log.MotionLog
import com.haifeng.motionhub.core.proxy.ResInjector
import java.lang.ref.WeakReference

/** 宿主进程内的全局环境，由 ModuleMain 在快手主进程启动时初始化。 */
@SuppressLint("StaticFieldLeak")
object HookEnv {
    const val TAG = "MotionHub"
    const val HOST_PACKAGE = "com.smile.gifmaker"

    lateinit var module: XposedModule
        private set
    lateinit var hostClassLoader: ClassLoader
        private set
    lateinit var moduleApkPath: String
        private set
    lateinit var hostApp: Application
        private set

    var processSuffix: String = ""
        private set

    val isMainProcess: Boolean get() = processSuffix.isEmpty()

    fun initProcess(suffix: String) {
        processSuffix = suffix
    }

    var hostVersionCode: Long = 0L
        private set
    var hostVersionName: String = ""
        private set

    val hostVersionLabel: String get() = hostVersionName.ifEmpty { "未知版本" }

    val moduleClassLoader: ClassLoader = HookEnv::class.java.classLoader!!

    private var topActivityRef: WeakReference<Activity>? = null
    val topActivity: Activity? get() = topActivityRef?.get()

    /** 宿主当前是否处于前台（用于后台 Toast 选择悬浮窗/系统 Toast） */
    @Volatile
    var isForeground: Boolean = false
        private set

    val isHostAppReady: Boolean get() = ::hostApp.isInitialized

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    fun initModule(module: XposedModule) {
        this.module = module
        moduleApkPath = module.moduleApplicationInfo.sourceDir
    }

    fun initHost(classLoader: ClassLoader) {
        hostClassLoader = classLoader
    }

    fun attachApplication(app: Application) {
        hostApp = app
        readHostVersion(app)
        runCatching {
            ResInjector.inject(app)
            app.registerActivityLifecycleCallbacks(object : SimpleActivityCallbacks() {
                override fun onActivityResumed(activity: Activity) {
                    topActivityRef = WeakReference(activity)
                    isForeground = true
                    ResInjector.inject(activity)
                }

                override fun onActivityPaused(activity: Activity) {
                    if (topActivityRef?.get() === activity) isForeground = false
                }
            })
        }
    }

    private fun readHostVersion(app: Application) {
        var name = ""
        var code = 0L
        runCatching {
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            name = info.versionName ?: ""
            code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
                @Suppress("DEPRECATION") info.versionCode.toLong()
            }
        }
        hostVersionName = name
        hostVersionCode = code
        log("host version: $hostVersionLabel ($hostVersionCode)")
    }

    fun runOnUi(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    fun postDelayed(delayMillis: Long, block: () -> Unit) {
        mainHandler.postDelayed(block, delayMillis)
    }

    fun log(msg: String) {
        MotionLog.i(msg)
        if (::module.isInitialized) runCatching { module.log(Log.INFO, TAG, msg) }
    }

    fun log(msg: String, tr: Throwable) {
        MotionLog.e(msg, tr)
        if (::module.isInitialized) runCatching { module.log(Log.ERROR, TAG, msg, tr) }
    }

    val hostContext: Context get() = hostApp
}

open class SimpleActivityCallbacks : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
