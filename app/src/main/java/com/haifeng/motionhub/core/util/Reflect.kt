package com.haifeng.motionhub.core.util

import com.haifeng.motionhub.core.HookEnv
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** 用宿主 ClassLoader 加载类 */
fun String.toHostClass(): Class<*> = HookEnv.hostClassLoader.loadClass(this)

fun String.toHostClassOrNull(): Class<*>? = runCatching { toHostClass() }.getOrNull()

/** 当前类及父类的所有声明字段 */
fun Class<*>.allFields(): Sequence<Field> = generateSequence(this) { it.superclass }
    .flatMap { it.declaredFields.asSequence() }

/** 当前类及父类的所有声明方法 */
fun Class<*>.allMethods(): Sequence<Method> = generateSequence(this) { it.superclass }
    .flatMap { it.declaredMethods.asSequence() }

fun Class<*>.findField(predicate: (Field) -> Boolean): Field =
    allFields().first(predicate).apply { isAccessible = true }

fun Class<*>.findFieldOrNull(predicate: (Field) -> Boolean): Field? =
    allFields().firstOrNull(predicate)?.apply { isAccessible = true }

fun Class<*>.findMethod(predicate: (Method) -> Boolean): Method =
    allMethods().first(predicate).apply { isAccessible = true }

fun Class<*>.findMethodOrNull(predicate: (Method) -> Boolean): Method? =
    allMethods().firstOrNull(predicate)?.apply { isAccessible = true }

fun Class<*>.findMethods(predicate: (Method) -> Boolean): List<Method> =
    allMethods().filter(predicate).onEach { it.isAccessible = true }.toList()

fun Class<*>.method(name: String): Method = findMethod { it.name == name }

fun Class<*>.methodOrNull(name: String, vararg params: Class<*>): Method? =
    findMethodOrNull { it.name == name && (params.isEmpty() || it.parameterTypes.contentEquals(params)) }

fun Class<*>.newInstanceWith(vararg args: Any?): Any {
    val ctor = declaredConstructors.first { it.parameterCount == args.size }
    ctor.isAccessible = true
    return ctor.newInstance(*args)
}

fun Constructor<*>.accessible() = apply { isAccessible = true }

fun Any.getFieldValue(name: String): Any? =
    javaClass.findField { it.name == name }.get(this)

fun Any.getFieldValueOrNull(name: String): Any? =
    javaClass.findFieldOrNull { it.name == name }?.get(this)

fun Any.setFieldValue(name: String, value: Any?) {
    javaClass.findField { it.name == name }.set(this, value)
}

/** 取第一个指定类型的实例字段值 */
fun <T> Any.getFieldByType(type: Class<T>): T? {
    @Suppress("UNCHECKED_CAST")
    return javaClass.findFieldOrNull {
        it.type == type && !Modifier.isStatic(it.modifiers)
    }?.get(this) as T?
}

fun Any.callMethod(name: String, vararg args: Any?): Any? {
    val m = javaClass.findMethod { it.name == name && it.parameterCount == args.size }
    return m.invoke(this, *args)
}

fun stackTraceText(): String = Throwable().stackTrace.joinToString("\n") { it.toString() }
