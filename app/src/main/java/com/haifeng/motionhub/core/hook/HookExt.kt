package com.haifeng.motionhub.core.hook

import io.github.libxposed.api.XposedInterface
import com.haifeng.motionhub.core.HookEnv
import java.lang.reflect.Executable
import java.lang.reflect.Method

/** 把 libxposed 的拦截链包装成 before/after 写法。 */
class HookParam internal constructor(private val chain: XposedInterface.Chain) {
    val method: Executable get() = chain.executable
    val thisObject: Any? get() = chain.thisObject
    val args: Array<Any?> = chain.args.toTypedArray()

    internal var returnEarly = false
    private var _result: Any? = null
    private var _throwable: Throwable? = null

    var result: Any?
        get() = _result
        set(value) {
            _result = value
            _throwable = null
            returnEarly = true
        }

    var throwable: Throwable?
        get() = _throwable
        set(value) {
            _throwable = value
            returnEarly = value != null
        }

    internal fun setOriginalResult(value: Any?) {
        _result = value
    }

    internal fun setOriginalThrowable(value: Throwable?) {
        _throwable = value
    }

    fun invokeOriginal(vararg newArgs: Any?): Any? =
        chain.proceed(if (newArgs.isEmpty()) args else arrayOf(*newArgs))

    fun thisAs(): Any = thisObject!!
}

typealias HookCallback = (HookParam) -> Unit

private fun runCallback(name: String, callback: HookCallback, param: HookParam) {
    try {
        callback(param)
    } catch (t: Throwable) {
        HookEnv.log("hook callback error: $name", t)
    }
}

fun Executable.hook(
    priority: Int = XposedInterface.PRIORITY_DEFAULT,
    before: HookCallback? = null,
    after: HookCallback? = null,
): XposedInterface.HookHandle {
    runCatching { isAccessible = true }
    val label = "${declaringClass.name}.$name"
    return HookEnv.module.hook(this)
        .setPriority(priority)
        .intercept { chain ->
            val param = HookParam(chain)
            if (before != null) {
                runCallback(label, before, param)
                if (param.returnEarly) {
                    param.throwable?.let { throw it }
                    return@intercept param.result
                }
            }
            try {
                param.setOriginalResult(chain.proceed(param.args))
            } catch (t: Throwable) {
                param.setOriginalThrowable(t)
            }
            if (after != null) runCallback(label, after, param)
            param.throwable?.let { throw it }
            param.result
        }
}

fun Executable.hookBefore(callback: HookCallback) = hook(before = callback)
fun Executable.hookAfter(callback: HookCallback) = hook(after = callback)

fun Executable.hookReplace(callback: (HookParam) -> Any?): XposedInterface.HookHandle {
    runCatching { isAccessible = true }
    return HookEnv.module.hook(this).intercept { chain -> callback(HookParam(chain)) }
}

fun Class<*>.hookAllConstructors(after: HookCallback) = declaredConstructors.map { it.hook(after = after) }
