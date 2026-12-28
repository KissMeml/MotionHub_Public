package com.haifeng.motionhub

import android.app.Application
import android.app.Instrumentation
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.config.ItemConfig
import com.haifeng.motionhub.core.hook.FeatureManager
import com.haifeng.motionhub.core.hook.hookAfter
import com.haifeng.motionhub.core.log.MotionLog
import com.haifeng.motionhub.ui.ToastManager
import java.util.concurrent.atomic.AtomicBoolean

/** libxposed API 102 入口，在 META-INF/xposed/java_init.list 中声明 */
class ModuleMain : XposedModule() {
    private var processName = ""
    private val started = AtomicBoolean(false)

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        processName = param.processName
        HookEnv.initModule(this)
    }

    override fun onPackageReady(param: PackageReadyParam) {
        if (param.packageName != HookEnv.HOST_PACKAGE || !param.isFirstPackage) return
        val suffix = processName.removePrefix(HookEnv.HOST_PACKAGE)
        // 快手设置与私信均在主进程，其它进程不处理
        if (suffix.isNotEmpty()) return
        HookEnv.initProcess(suffix)
        MotionLog.installCrashHandler()
        HookEnv.initHost(param.classLoader)
        HookEnv.log("==== MotionHub ${BuildConfig.VERSION_NAME} loaded in $processName, framework=$frameworkName $frameworkVersion api=$apiVersion")

        Instrumentation::class.java
            .getDeclaredMethod("callApplicationOnCreate", Application::class.java)
            .hookAfter { p ->
                val app = p.args[0] as Application
                if (app.packageName != HookEnv.HOST_PACKAGE || started.getAndSet(true)) return@hookAfter
                try {
                    HookEnv.initHost(app.classLoader)
                    HookEnv.attachApplication(app)
                    ToastManager.init(app)
                    MotionLog.cleanupOnVersionChange(BuildConfig.VERSION_NAME)
                    MotionLog.cleanupDaily()
                    ItemConfig.load()
                    MotionLog.installCrashHandler()
                    MotionLog.writeStartInfo()
                    FeatureManager.init(app)
                } catch (t: Throwable) {
                    HookEnv.log("init failed", t)
                }
            }
    }

}
