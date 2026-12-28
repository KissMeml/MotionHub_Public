package com.haifeng.motionhub.core.hook.item.spark

import com.haifeng.motionhub.core.config.Config
import com.haifeng.motionhub.core.hook.annotation.HookItem
import com.haifeng.motionhub.core.hook.base.BaseSwitchFunctionHookItem

/** 实验功能：记录续火详细日志到模块私有目录 MotionHub/log。 */
@HookItem("辅助功能/实验功能/运行日志")
class SparkLogItem : BaseSwitchFunctionHookItem() {
    override fun getTips(): String = "记录自动续火执行过程到 MotionHub/log 目录，便于排查问题"
    override fun isEnabledByDefault(): Boolean = true

    override var isEnabled: Boolean
        get() = super.isEnabled
        set(value) {
            super.isEnabled = value
            Config.putBoolean("spark_verbose_log", value)
            Config.flush()
        }

    override fun loadHook(classLoader: ClassLoader) {
        // 纯配置开关，由 MotionLog.verbose 读取 Config 决定是否写日志
    }
}
