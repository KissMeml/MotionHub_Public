package com.haifeng.motionhub.core.hook.annotation

/** 标记一个强制开启的内部功能（模块入口、版本校验等），不显示在设置页，也没有开关。 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class API(val value: String)
