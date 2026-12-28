package com.haifeng.motionhub.core.hook.base

import androidx.compose.runtime.Composable
import io.github.libxposed.api.XposedInterface
import com.haifeng.motionhub.core.config.ItemConfig
import com.haifeng.motionhub.core.hook.HookCallback
import com.haifeng.motionhub.core.hook.hook
import com.haifeng.motionhub.core.util.HostVersion
import java.lang.reflect.Executable

/**
 * 可在设置页开关的功能。hook 回调只在开关打开且版本受支持时执行，回调中的异常自动记录。
 */
abstract class BaseSwitchFunctionHookItem : BaseHookItem() {

    open fun getTips(): String? = null

    open fun isEnabledByDefault(): Boolean = false

    /** 是否有独立设置页面（由 UI 层根据具体类型展示） */
    open val hasSettingsPage: Boolean get() = false

    /** 兼容旧写法保留，本项目 UI 由 miuix 设置页接管 */
    open val settingsDialog: (@Composable (onDismiss: () -> Unit) -> Unit)? = null

    /** 纯动作项（如重新查找 DexKit）：点击整行直接执行，不显示开关 */
    open val isActionItem: Boolean get() = false

    open fun invokeAction() {}

    open var isEnabled: Boolean
        get() = ItemConfig.isEnabled(this)
        set(value) = ItemConfig.setEnabled(this, value)

    private fun guard(callback: HookCallback): HookCallback = { param ->
        if (isEnabled && HostVersion.isSupported()) {
            try {
                callback(param)
            } catch (t: Throwable) {
                addError(t)
            }
        }
    }

    protected fun hookBefore(
        method: Executable,
        priority: Int = XposedInterface.PRIORITY_DEFAULT,
        callback: HookCallback,
    ) = method.hook(priority = priority, before = guard(callback))

    protected fun hookAfter(
        method: Executable,
        priority: Int = XposedInterface.PRIORITY_DEFAULT,
        callback: HookCallback,
    ) = method.hook(priority = priority, after = guard(callback))
}
