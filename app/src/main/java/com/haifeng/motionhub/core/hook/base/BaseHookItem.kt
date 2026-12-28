package com.haifeng.motionhub.core.hook.base

import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.config.Config
import com.haifeng.motionhub.core.log.MotionLog

/** 所有功能的基类。不要写带参构造方法，生成代码通过无参构造实例化。 */
abstract class BaseHookItem {
    var itemPath: String = ""
        private set

    fun initPath(path: String) {
        itemPath = path
    }

    var apiName: String = ""
        private set

    fun initApi(name: String) {
        apiName = name
    }

    open val targetProcesses: Set<String> get() = PROCESS_MAIN

    val hasPath: Boolean get() = itemPath.isNotEmpty()

    /** 安全模式/入口壳阶段是否加载 */
    open val loadInSafeMode: Boolean get() = false

    var key: String = ""
        get() = field.ifEmpty { javaClass.simpleName }
        private set

    fun initKey(fixedKey: String) {
        key = fixedKey
    }

    /** 三级路径：辅助功能/分类/功能名 */
    private val pathParts: List<String> get() = itemPath.split('/')
    val parentTitle: String get() = if (pathParts.size >= 3) pathParts[0] else "辅助功能"
    val category: String get() = if (pathParts.size >= 3) pathParts[1] else pathParts[0]
    val itemName: String get() = itemPath.substringAfterLast('/').ifEmpty { apiName.ifEmpty { key } }

    var isLoaded = false
        private set

    val errors = mutableListOf<Throwable>()
    val hasError: Boolean get() = errors.isNotEmpty()

    fun addError(t: Throwable) {
        synchronized(errors) { if (errors.size < 20) errors += t }
        MotionLog.featureError(itemName, "[$key] ${t.message ?: t.javaClass.simpleName}", t)
    }

    fun startLoadHook() {
        if (isLoaded) return
        isLoaded = true
        try {
            loadHook(HookEnv.hostClassLoader)
        } catch (t: Throwable) {
            addError(t)
        }
    }

    @Throws(Throwable::class)
    protected abstract fun loadHook(classLoader: ClassLoader)

    companion object {
        val PROCESS_MAIN = setOf("")
        val PROCESS_APP_BRAND = setOf(":appbrand0", ":appbrand1")
    }

    protected fun cfgString(name: String, def: String = "") = Config.getString("${key}_$name", def)
    protected fun cfgInt(name: String, def: Int = 0) = Config.getInt("${key}_$name", def)
    protected fun cfgBoolean(name: String, def: Boolean = false) = Config.getBoolean("${key}_$name", def)
    protected fun setCfg(name: String, value: String) = Config.putString("${key}_$name", value)
    protected fun setCfg(name: String, value: Int) = Config.putInt("${key}_$name", value)
    protected fun setCfg(name: String, value: Boolean) = Config.putBoolean("${key}_$name", value)
}
