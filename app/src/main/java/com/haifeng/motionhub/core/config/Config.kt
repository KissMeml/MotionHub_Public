package com.haifeng.motionhub.core.config

import com.haifeng.motionhub.core.storage.JsonStore
import com.haifeng.motionhub.core.storage.MotionStorage
import java.io.File

/** 功能配置，保存在 MotionHub/config */
object Config {
    private val store by lazy { JsonStore(File(MotionStorage.dir, "config.json")) }

    fun getBoolean(key: String, def: Boolean = false) = store.getBoolean(key, def)
    fun putBoolean(key: String, value: Boolean) = store.put(key, value)

    fun getString(key: String, def: String = ""): String = store.getString(key, def) ?: def
    fun putString(key: String, value: String) = store.put(key, value)

    fun has(key: String) = key in store.keys()
    fun remove(key: String) = store.remove(key)

    fun getInt(key: String, def: Int = 0) = store.getInt(key, def)
    fun putInt(key: String, value: Int) = store.put(key, value)

    fun flush() = store.saveNow()
}
