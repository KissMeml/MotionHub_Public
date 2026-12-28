package com.haifeng.motionhub.core.hook.annotation

/** 标记一个功能，由 annotation-scanner 在编译期收集，无需手动注册。value 为「分类/功能名」。 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class HookItem(val value: String = "")
