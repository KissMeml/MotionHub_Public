package com.haifeng.motionhub.core.storage

import io.fastkv.FastKV
import com.haifeng.motionhub.core.HookEnv
import java.io.File

/**
 * 模块数据目录：/data/user/0/com.smile.gifmaker/files/MotionHub
 * 快手私有目录，其他应用无法直接读取。
 */
object MotionStorage {
    private const val HOST = "com.smile.gifmaker"
    private const val PRIVATE_PATH = "/data/user/0/$HOST/files/MotionHub"

    val dir: File by lazy {
        val app = if (HookEnv.isHostAppReady) HookEnv.hostApp else null
        val private = app?.let { File(it.filesDir, "MotionHub") } ?: File(PRIVATE_PATH)
        private.mkdirs()
        private
    }

    val logDir: File get() = File(dir, "log").also { it.mkdirs() }
    val crashLogDir: File get() = File(logDir, "Crash").also { it.mkdirs() }
    val errorLogDir: File get() = File(logDir, "ErrorLog").also { it.mkdirs() }
    val runLogDir: File get() = File(logDir, "Runlog").also { it.mkdirs() }
}

/**
 * 模块键值存储：底层 FastKV。
 */
class JsonStore(private val file: File) {
    private val lock = Any()

    private val kv: FastKV by lazy {
        val dir = file.parentFile ?: MotionStorage.dir
        dir.mkdirs()
        FastKV.Builder(dir.absolutePath, file.name.removeSuffix(".json"))
            .blocking()
            .build()
    }

    fun getString(key: String, def: String?): String? = kv.getString(key, def)
    fun getBoolean(key: String, def: Boolean) = kv.getBoolean(key, def)
    fun getInt(key: String, def: Int) = kv.getInt(key, def)
    fun getLong(key: String, def: Long) = kv.getLong(key, def)
    fun getStringList(key: String): List<String>? = kv.getStringSet(key, null)?.toList()

    fun put(key: String, value: Any?) {
        synchronized(lock) {
            when (value) {
                null -> kv.remove(key)
                is Boolean -> kv.putBoolean(key, value)
                is Int -> kv.putInt(key, value)
                is Long -> kv.putLong(key, value)
                is String -> kv.putString(key, value)
                is Collection<*> -> kv.putStringSet(key, value.map { it.toString() }.toSet())
                else -> kv.putString(key, value.toString())
            }
            kv.commit()
        }
    }

    fun remove(key: String) = put(key, null)
    fun keys(): List<String> = kv.all.keys.toList()
    fun clear() {
        synchronized(lock) {
            kv.clear()
            kv.commit()
        }
    }
    fun saveNow() {
        synchronized(lock) { kv.commit() }
    }
}
