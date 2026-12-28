package com.haifeng.motionhub.core.hook.item.home

import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.hook.annotation.HookItem
import com.haifeng.motionhub.core.hook.base.BaseSwitchFunctionHookItem
import com.haifeng.motionhub.core.hook.hookAfter
import com.haifeng.motionhub.core.log.MotionLog
import com.haifeng.motionhub.core.util.HostVersion
import com.haifeng.motionhub.core.util.findMethodOrNull
import com.haifeng.motionhub.core.util.toHostClassOrNull
import java.util.concurrent.atomic.AtomicBoolean

/** 辅助功能/主页/显示粉丝和关注真实数量：主页粉丝/关注等数量显示完整数字。 */
@HookItem("辅助功能/主页/显示粉丝和关注真实数量")
class ShowFansRealCountItem : BaseSwitchFunctionHookItem() {
    override fun isEnabledByDefault(): Boolean = true

    override var isEnabled: Boolean
        get() = super.isEnabled
        set(value) {
            super.isEnabled = value
            FansRealCountManager.featureActive = value
        }

    override fun loadHook(classLoader: ClassLoader) {
        if (!HostVersion.isSupported()) return
        FansRealCountManager.featureActive = isEnabled
        FansRealCountManager.install()
    }
}

private object FansRealCountManager {
    private const val FOLLOW_LIKE_PRESENTER_CLASS = "y8l.x"

    @Volatile
    var featureActive: Boolean = false

    private var installed = false
    private val logged = AtomicBoolean(false)

    fun install() {
        if (installed) return
        installed = true
        val presenter = FOLLOW_LIKE_PRESENTER_CLASS.toHostClassOrNull()
        if (presenter == null) {
            HookEnv.log("FansRealCount: $FOLLOW_LIKE_PRESENTER_CLASS not found")
            return
        }
        // qi(long)：粉丝数；ri(long)：关注数 / 获赞数 / 朋友数
        for (name in listOf("qi", "ri")) {
            val format = presenter.findMethodOrNull {
                it.declaringClass == presenter &&
                    it.name == name &&
                    it.parameterCount == 1 &&
                    it.parameterTypes[0] == Long::class.javaPrimitiveType
            }
            format?.hookAfter { param ->
                if (!featureActive) return@hookAfter
                val value = param.args.getOrNull(0) as? Long ?: return@hookAfter
                param.result = value.toString()
                if (logged.compareAndSet(false, true)) {
                    MotionLog.i("real profile count: $name hook active")
                }
            }
            HookEnv.log("FansRealCount: y8l.x.$name hook installed=${format != null}")
        }
    }
}
