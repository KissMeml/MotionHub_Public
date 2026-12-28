@file:OptIn(DexKitExperimentalApi::class)

package com.haifeng.motionhub.core.dexkit

import org.luckypray.dexkit.DexKitCacheBridge
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import com.haifeng.motionhub.core.HookEnv
import java.lang.reflect.Constructor
import java.lang.reflect.Method

/** 正常启动时读到了还没查找过的目标 */
class DexNotScannedException(key: String) : IllegalStateException("混淆目标未查找：$key")

/** 传给 IMethodFinder 的查找器，按功能区分缓存键。scanning = true 时查询，否则只读缓存。 */
class MethodFinder internal constructor(
    private val owner: String,
    private val bridge: DexKitCacheBridge.RecyclableBridge,
    val scanning: Boolean,
) {
    fun findMethod(name: String, query: FindMethod.() -> Unit): Method? {
        val key = "$owner.$name"
        val list = findMethodsFromCache(key, query)
        return list.firstOrNull { it.isMethod }
            ?.getMethodInstance(HookEnv.hostClassLoader)
            ?.apply { isAccessible = true }
    }

    fun findMethods(name: String, query: FindMethod.() -> Unit): List<Method> =
        findMethodsFromCache("$owner.$name", query)
            .filter { it.isMethod }
            .mapNotNull { data ->
                runCatching {
                    data.getMethodInstance(HookEnv.hostClassLoader).apply { isAccessible = true }
                }.getOrNull()
            }

    private fun findMethodsFromCache(key: String, query: FindMethod.() -> Unit) =
        if (scanning) {
            bridge.getMethodsOrEmpty(key, FindMethod().apply(query))
        } else {
            readCache(key) { bridge.getMethodsOrEmpty(key) }
        }

    fun findConstructor(name: String, query: FindMethod.() -> Unit): Constructor<*>? {
        val key = "$owner.$name"
        val list = if (scanning) {
            bridge.getMethodsOrEmpty(key, FindMethod().apply(query))
        } else {
            readCache(key) { bridge.getMethodsOrEmpty(key) }
        }
        return list.firstOrNull { it.isConstructor }
            ?.getConstructorInstance(HookEnv.hostClassLoader)
            ?.apply { isAccessible = true }
    }

    fun requireConstructor(name: String, query: FindMethod.() -> Unit): Constructor<*> =
        findConstructor(name, query) ?: throw IllegalStateException("未找到 $owner.$name，当前快手版本可能不支持")

    fun findClass(name: String, query: FindClass.() -> Unit): Class<*>? {
        val key = "$owner.$name"
        val list = if (scanning) {
            bridge.getClassesOrEmpty(key, FindClass().apply(query))
        } else {
            readCache(key) { bridge.getClassesOrEmpty(key) }
        }
        return list.firstOrNull()?.getInstance(HookEnv.hostClassLoader)
    }

    fun requireMethod(name: String, query: FindMethod.() -> Unit): Method =
        findMethod(name, query) ?: throw IllegalStateException("未找到 $owner.$name，当前快手版本可能不支持")

    fun requireClass(name: String, query: FindClass.() -> Unit): Class<*> =
        findClass(name, query) ?: throw IllegalStateException("未找到 $owner.$name，当前快手版本可能不支持")

    private inline fun <T> readCache(key: String, block: () -> T): T = try {
        block()
    } catch (e: NoSuchElementException) {
        throw DexNotScannedException(key)
    }
}
