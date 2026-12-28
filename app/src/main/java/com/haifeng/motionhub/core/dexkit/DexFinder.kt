@file:OptIn(DexKitExperimentalApi::class)

package com.haifeng.motionhub.core.dexkit

import org.luckypray.dexkit.DexKitCacheBridge
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import com.haifeng.motionhub.BuildConfig
import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.storage.JsonStore
import com.haifeng.motionhub.core.storage.MotionStorage
import java.io.File

/**
 * DexKit 2.3 DexKitCacheBridge 封装。
 * 启动阶段只读缓存，不加载原生库也不解析 dex；查找由 scanAll 在后台线程统一执行。
 */
object DexFinder {
    private const val KEY_VERSION = "version"
    private const val KEY_SCANNED = "scanned_items"
    private const val KEY_RUNNING = "scan_running"
    private const val KEY_CRASHED = "scan_crashed"

    @Volatile
    private var initialized = false
    private lateinit var cache: JsonStore
    private lateinit var meta: JsonStore
    private lateinit var bridge: DexKitCacheBridge.RecyclableBridge
    private val scannedItems = HashSet<String>()

    var lastScanCrashed = false
        private set

    private val appTag: String
        get() {
            val apkLength = runCatching { File(HookEnv.hostApp.applicationInfo.sourceDir).length() }.getOrDefault(0L)
            val versionName = HookEnv.hostVersionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
            return "ks_${HookEnv.hostVersionCode}_${versionName}_${apkLength}_${BuildConfig.VERSION_CODE}"
        }

    @Synchronized
    fun init() {
        if (initialized) return
        val dir = File(MotionStorage.dir, "dexkit/${BuildConfig.APPLICATION_ID}")
        cache = JsonStore(File(dir, "cache.json"))
        meta = JsonStore(File(dir, "meta.json"))
        if (meta.getString(KEY_VERSION, null) != appTag) {
            HookEnv.log("DexKit cache version changed -> $appTag, cache cleared")
            cache.clear()
            cache.saveNow()
            meta.clear()
            meta.put(KEY_VERSION, appTag)
            meta.saveNow()
        }
        if (meta.getBoolean(KEY_RUNNING, false)) {
            HookEnv.log("previous DexKit scan did not finish, auto scan disabled")
            meta.put(KEY_RUNNING, false)
            meta.put(KEY_CRASHED, true)
            meta.saveNow()
        }
        lastScanCrashed = meta.getBoolean(KEY_CRASHED, false)
        synchronized(scannedItems) { scannedItems += meta.getStringList(KEY_SCANNED).orEmpty() }

        DexKitCacheBridge.init(StoreCache(cache))
        DexKitCacheBridge.idleTimeoutMillis = 10_000L
        bridge = DexKitCacheBridge.create(appTag, HookEnv.hostApp.applicationInfo.sourceDir)
        initialized = true
    }

    fun isScanned(itemKey: String) = synchronized(scannedItems) { itemKey in scannedItems }

    fun cacheFinder(itemKey: String): MethodFinder {
        check(initialized) { "DexFinder 未初始化" }
        if (!isScanned(itemKey)) throw DexNotScannedException(itemKey)
        return MethodFinder(itemKey, bridge, scanning = false)
    }

    fun scanAll(items: List<Pair<String, IMethodFinder>>, onProgress: (index: Int, total: Int, key: String) -> Unit) {
        check(initialized) { "DexFinder 未初始化" }
        val pending = items.filter { !isScanned(it.first) }
        if (pending.isEmpty()) return
        meta.put(KEY_RUNNING, true)
        meta.saveNow()
        loadNativeLibrary()
        val start = System.currentTimeMillis()
        pending.forEachIndexed { i, (key, item) ->
            onProgress(i + 1, pending.size, key)
            runCatching { item.startFind(MethodFinder(key, bridge, scanning = true)) }
                .onFailure { HookEnv.log("scan $key failed", it) }
            synchronized(scannedItems) { scannedItems += key }
        }
        cache.saveNow()
        meta.put(KEY_SCANNED, synchronized(scannedItems) { scannedItems.toList() })
        meta.put(KEY_RUNNING, false)
        meta.put(KEY_CRASHED, false)
        meta.saveNow()
        HookEnv.log("DexKit scan done in ${System.currentTimeMillis() - start}ms")
    }

    private fun loadNativeLibrary() {
        try {
            System.loadLibrary("dexkit")
        } catch (e: UnsatisfiedLinkError) {
            val libDir = HookEnv.module.moduleApplicationInfo.nativeLibraryDir
            HookEnv.log("loadLibrary(dexkit) failed, fallback to $libDir")
            System.load(File(libDir, "libdexkit.so").absolutePath)
        }
    }

    fun clearCache() {
        if (!initialized) return
        cache.clear()
        cache.saveNow()
        meta.clear()
        meta.saveNow()
        synchronized(scannedItems) { scannedItems.clear() }
        lastScanCrashed = false
    }

    private class StoreCache(private val store: JsonStore) : DexKitCacheBridge.Cache {
        override fun getString(key: String, default: String?) = store.getString(key, default)
        override fun putString(key: String, value: String) = store.put(key, value)
        override fun getStringList(key: String, default: List<String>?) = store.getStringList(key) ?: default
        override fun putStringList(key: String, value: List<String>) = store.put(key, value)
        override fun remove(key: String) = store.remove(key)
        override fun getAllKeys(): Collection<String> = store.keys()
        override fun clearAll() = store.clear()
    }
}
