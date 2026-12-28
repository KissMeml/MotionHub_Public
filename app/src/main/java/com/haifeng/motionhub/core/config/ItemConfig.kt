package com.haifeng.motionhub.core.config

import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.hook.FeatureManager
import com.haifeng.motionhub.core.hook.base.BaseSwitchFunctionHookItem
import com.haifeng.motionhub.core.storage.JsonStore
import com.haifeng.motionhub.core.storage.MotionStorage
import java.io.File

/**
 * 功能开关配置，保存在 FastKV 中，按功能路径存储。
 */
object ItemConfig {
    private class Entry(val itemPath: String, var enabled: Boolean, var bypassDefaultLoad: Boolean)

    private const val KEY_DATA = "data"

    private val store by lazy { JsonStore(File(MotionStorage.dir, "item_state")) }

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>()

    @Volatile
    private var loaded = false

    fun load(): Unit = synchronized(lock) {
        if (loaded) return
        loaded = true
        val data = store.getString(KEY_DATA, "") ?: ""
        if (data.isEmpty()) return
        runCatching { parse(data) }.onFailure { HookEnv.log("item config parse failed", it) }
    }

    /** 每行 "enabled|bypass|功能路径"，路径里允许出现 '|'。 */
    private fun parse(data: String) {
        entries.clear()
        for (line in data.lineSequence()) {
            if (line.length < 4 || line[2] != '|') continue
            val path = line.substring(3)
            entries[path] = Entry(path, enabled = line[0] == '1', bypassDefaultLoad = line[1] == '1')
        }
    }

    private fun encode(): String = buildString {
        for (item in FeatureManager.switchItems) {
            val path = pathOf(item)
            val entry = entries[path]
            append(if (isEnabled(item)) '1' else '0')
            append(if (entry?.bypassDefaultLoad == true) '1' else '0')
            append('|')
            append(path)
            append('\n')
        }
    }.trimEnd('\n')

    private fun pathOf(item: BaseSwitchFunctionHookItem) = item.itemPath.ifEmpty { item.key }

    fun isEnabled(item: BaseSwitchFunctionHookItem): Boolean {
        val entry = synchronized(lock) { entries[pathOf(item)] }
        if (entry == null || !entry.bypassDefaultLoad) {
            return item.isEnabledByDefault() || entry?.enabled == true
        }
        return entry.enabled
    }

    fun setEnabled(item: BaseSwitchFunctionHookItem, value: Boolean) {
        if (!HookEnv.isMainProcess) return
        synchronized(lock) {
            val path = pathOf(item)
            val entry = entries.getOrPut(path) { Entry(path, value, true) }
            entry.enabled = value
            entry.bypassDefaultLoad = true
            save()
        }
    }

    private fun save(): Boolean {
        val data = encode()
        return runCatching {
            store.put(KEY_DATA, data)
            true
        }.onFailure { HookEnv.log("item config save failed", it) }.getOrDefault(false)
    }
}
