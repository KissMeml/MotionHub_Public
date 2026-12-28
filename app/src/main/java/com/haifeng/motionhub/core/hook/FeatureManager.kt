package com.haifeng.motionhub.core.hook

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.SimpleActivityCallbacks
import com.haifeng.motionhub.core.config.Config
import com.haifeng.motionhub.core.config.DisclaimerGate
import com.haifeng.motionhub.core.storage.JsonStore
import com.haifeng.motionhub.core.storage.MotionStorage
import com.haifeng.motionhub.core.dexkit.DexFinder
import com.haifeng.motionhub.core.dexkit.IMethodFinder
import com.haifeng.motionhub.core.hook.base.BaseHookItem
import com.haifeng.motionhub.core.hook.base.BaseSwitchFunctionHookItem
import com.haifeng.motionhub.core.hook.gen.HookItemEntryList
import com.haifeng.motionhub.core.log.MotionLog
import com.haifeng.motionhub.core.util.HostUtil
import com.haifeng.motionhub.core.util.HostVersion
import com.haifeng.motionhub.ui.MotionSettingsEntry
import com.haifeng.motionhub.ui.HostScanPrompt
import com.haifeng.motionhub.ui.ToastManager
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

object FeatureManager {
    private const val LAUNCHER_UI = "com.yxcorp.gifshow.HomeActivity"

    data class CategoryGroup(
        val parentTitle: String,
        val title: String,
        val items: List<BaseSwitchFunctionHookItem>,
    )

    val items: List<BaseHookItem> by lazy { HookItemEntryList.getAllHookItems() }

    val switchItems: List<BaseSwitchFunctionHookItem> by lazy {
        items.filterIsInstance<BaseSwitchFunctionHookItem>().filter { it.hasPath }
    }

    private fun BaseHookItem.inThisProcess() = HookEnv.processSuffix in targetProcesses

    /**
     * 父分类 -> 分类 -> 功能。
     * 不再写死分类列表：完全根据 @HookItem("父分类/分类/功能名") 路径自动归组，
     * 例如新增 @HookItem("辅助功能/实验功能/测试") 后「实验功能」分类会自动出现在页面上。
     */
    val parentGroups: List<Pair<String, List<CategoryGroup>>> by lazy {
        val tree = LinkedHashMap<String, LinkedHashMap<String, MutableList<BaseSwitchFunctionHookItem>>>()
        for (item in switchItems) {
            val parent = item.parentTitle.ifBlank { "其他" }
            val category = item.category.ifBlank { "未分类" }
            tree.getOrPut(parent) { LinkedHashMap() }
                .getOrPut(category) { ArrayList() }
                .add(item)
        }
        tree.map { (parent, categories) ->
            parent to categories.map { (category, list) ->
                CategoryGroup(parent, category, list)
            }
        }
    }

    private val waitingItems = HashSet<String>()
    fun isWaitingForScan(item: BaseHookItem) = item.key in waitingItems

    private val loadedKeys = ConcurrentHashMap.newKeySet<String>()
    private var dexReady = false
    private var launcherSeen = false
    private var appRef: Application? = null

    /** 连续多次启动后很快退出，判定为模块导致闪退，下次启动自动进入安全模式 */
    private const val MAX_FAILED_BOOTS = 2
    private const val KEY_USER_SAFE_MODE = "user_safe_mode"
    private val state by lazy { JsonStore(File(MotionStorage.dir, "state.json")) }

    var crashSafeMode = false
        private set

    /** 用户手动开启的安全模式，保存在 state.json，重启快手后生效 */
    val userSafeMode: Boolean get() = runCatching { state.getBoolean(KEY_USER_SAFE_MODE, false) }.getOrDefault(false)

    /** 本次启动是否处于安全模式：只加载 loadInSafeMode 的入口，不加载任何功能 hook */
    var safeMode = false
        private set

    fun setUserSafeMode(enabled: Boolean) {
        state.put(KEY_USER_SAFE_MODE, enabled)
        state.saveNow()
    }

    fun init(app: Application) {
        appRef = app
        val failedBoots = runCatching { state.getInt("failed_boots", 0) }.getOrDefault(0)
        runCatching {
            state.put("failed_boots", failedBoots + 1)
            state.saveNow()
        }
        crashSafeMode = failedBoots >= MAX_FAILED_BOOTS
        safeMode = crashSafeMode || userSafeMode
        HookEnv.postDelayed(15_000) { markBootOk() }

        // 入口和版本校验始终加载（兼容旧版本提示也不依赖免责声明）
        loadShell()
        if (!HostVersion.isSupported()) {
            HookEnv.log("unsupported host version ${HookEnv.hostVersionLabel}, supported versions: ${HostVersion.SUPPORTED_VERSION_NAMES}")
            return
        }

        app.registerActivityLifecycleCallbacks(object : SimpleActivityCallbacks() {
            override fun onActivityResumed(activity: Activity) {
                if (activity.javaClass.name == LAUNCHER_UI) onLauncherResumed(activity)
            }
        })

        if (safeMode) {
            HookEnv.log(
                if (crashSafeMode) "Kuaishou exited early $failedBoots times in a row, features disabled this boot"
                else "user safe mode on, features disabled"
            )
            return
        }
        if (!DisclaimerGate.accepted()) {
            HookEnv.log("features locked; waiting for disclaimer")
            return
        }

        dexReady = runCatching { DexFinder.init() }
            .onFailure { HookEnv.log("DexFinder init failed", it) }
            .isSuccess
        loadAllowedFeatures()
    }

    private fun loadShell() {
        items.filter { it !is BaseSwitchFunctionHookItem && it.loadInSafeMode }.forEach(::loadOnce)
    }

    private fun markBootOk() {
        runCatching {
            if (state.getInt("failed_boots", 0) == 0) return
            state.put("failed_boots", 0)
            state.saveNow()
        }
    }

    private fun loadAllowedFeatures() {
        if (!HostVersion.isSupported() || safeMode || !DisclaimerGate.accepted()) return
        items.filter { it !is BaseSwitchFunctionHookItem }.forEach(::loadOnce)
        switchItems.filter { it.isEnabled && it.inThisProcess() }.forEach(::loadOnce)
    }

    private fun loadOnce(item: BaseHookItem) {
        if (!loadedKeys.add(item.key)) return
        load(item)
    }

    private fun load(item: BaseHookItem) {
        val alwaysOn = item !is BaseSwitchFunctionHookItem
        if (item is IMethodFinder) {
            if (!DexFinder.isScanned(item.key)) {
                waitingItems += item.key
                if (!alwaysOn) return
            } else {
                try {
                    item.getMethod(DexFinder.cacheFinder(item.key))
                } catch (t: Throwable) {
                    item.addError(t)
                    if (!alwaysOn) return
                }
            }
        }
        runCatching { item.startLoadHook() }
            .onFailure {
                item.addError(it)
                HookEnv.log("[${item.key}] startLoadHook failed", it)
            }
        if (item.hasError) HookEnv.log("[${item.key}] loaded with errors")
    }

    /** 设置页切换开关后调用 */
    fun onItemToggled(item: BaseSwitchFunctionHookItem) {
        if (item.isEnabled && HostVersion.isSupported() && !safeMode && DisclaimerGate.accepted()) {
            HookEnv.runOnUi {
                if (!item.isEnabled || safeMode || !DisclaimerGate.accepted()) return@runOnUi
                if (item is IMethodFinder && !DexFinder.isScanned(item.key)) {
                    waitingItems += item.key
                    return@runOnUi
                }
                loadOnce(item)
            }
        }
    }

    private fun onLauncherResumed(activity: Activity) {
        if (!HostVersion.isSupported()) return
        val first = !launcherSeen
        if (first) {
            launcherSeen = true
            markBootOk()
            if (crashSafeMode) {
                ToastManager.show(
                    "MotionHub：快手连续启动失败，本次已暂停加载功能。日志已写入模块私有目录 MotionHub/log",
                    autoDismissMillis = 4_000,
                )
                return
            }
        }
        if (safeMode) return
        if (!DisclaimerGate.accepted()) return
        if (!dexReady) return
        if (first) loadAllowedFeatures()
        if (!needsScan()) {
            waitingItems.clear()
            return
        }
        if (DexFinder.lastScanCrashed) {
            HookEnv.log("skip auto scan because last scan crashed")
            return
        }
        if (!first) return
        HookEnv.postDelayed(1500) { startScan(activity) }
    }

    private fun finderItems(): List<Pair<String, IMethodFinder>> =
        items.filterIsInstance<IMethodFinder>().map { (it as BaseHookItem).key to it }

    private fun needsScan(): Boolean =
        runCatching { finderItems().any { !DexFinder.isScanned(it.first) } }.getOrDefault(false)

    private fun startScan(activity: Activity) {
        if (activity.isFinishing) return
        val dialog = runCatching { HostScanPrompt.show(activity) }
            .onFailure {
                HookEnv.log("show scan dialog failed", it)
                ToastManager.show("MotionHub 正在适配当前快手版本，完成后会自动重启快手", autoDismissMillis = 3_500)
            }
            .getOrNull()
        Thread({
            val result = runCatching {
                DexFinder.scanAll(finderItems()) { i, total, _ ->
                    HookEnv.runOnUi { dialog?.setProgress(i, total) }
                }
            }
            result.onFailure { HookEnv.log("scan failed", it) }
            HookEnv.runOnUi {
                if (result.isSuccess) {
                    if (dialog != null && dialog.isShowing) dialog.setDone()
                    else ToastManager.show("MotionHub 适配完成，正在重启快手")
                    HookEnv.postDelayed(800) {
                        runCatching { restartHost(HookEnv.hostContext) }
                            .onFailure { HookEnv.log("restart after scan failed", it) }
                        dialog?.close()
                    }
                } else {
                    dialog?.close()
                    ToastManager.show("MotionHub 适配失败，详见日志", autoDismissMillis = 3_500)
                }
            }
        }, "MotionHub-DexScan").start()
    }

    fun restartHost(context: Context) {
        Config.flush()
        // 主动重启不算闪退
        runCatching {
            state.put("failed_boots", 0)
            state.saveNow()
        }
        HostUtil.restart(context)
    }

    /** 清除 DexKit 缓存并重启快手，重启后自动重新执行混淆方法查找 */
    fun rescanDexkit() {
        if (!HostVersion.isSupported()) return
        if (safeMode) {
            ToastManager.show("安全模式中不可用")
            return
        }
        HookEnv.log("user requested DexKit rescan")
        runCatching { DexFinder.clearCache() }
            .onFailure { HookEnv.log("clear DexKit cache failed", it) }
        ToastManager.show("已清除 DexKit 缓存，正在重启快手重新查找…", autoDismissMillis = 2_000)
        HookEnv.postDelayed(1_200) {
            runCatching { restartHost(HookEnv.hostContext) }
                .onFailure { HookEnv.log("restart after DexKit rescan failed", it) }
        }
    }

    fun openSettings(context: Context = HookEnv.topActivity ?: HookEnv.hostContext) {
        if (!HostVersion.isSupported()) return
        val activity = context.findActivity() ?: HookEnv.topActivity
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            ToastManager.show("请先打开快手任意页面再进入设置")
            return
        }
        try {
            MotionSettingsEntry.show(activity)
        } catch (t: Throwable) {
            HookEnv.log("open settings failed", t)
            ToastManager.show("打开 MotionHub 设置失败：${t.message}")
        }
    }

    private fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> if (baseContext !== this) baseContext.findActivity() else null
        else -> null
    }
}
