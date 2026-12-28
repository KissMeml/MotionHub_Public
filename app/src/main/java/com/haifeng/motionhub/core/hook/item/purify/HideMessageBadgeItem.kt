package com.haifeng.motionhub.core.hook.item.purify

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.hook.annotation.HookItem
import com.haifeng.motionhub.core.hook.base.BaseSwitchFunctionHookItem
import com.haifeng.motionhub.core.hook.hookBefore
import com.haifeng.motionhub.core.log.MotionLog
import com.haifeng.motionhub.core.util.HostVersion
import com.haifeng.motionhub.core.util.callMethod
import com.haifeng.motionhub.core.util.findMethodOrNull
import com.haifeng.motionhub.core.util.getFieldValueOrNull
import com.haifeng.motionhub.core.util.toHostClassOrNull
import java.lang.reflect.Modifier
import java.util.concurrent.atomic.AtomicBoolean

/** 净化/主页/隐藏底栏消息数量：隐藏首页底栏「消息」Tab 上的未读消息数量角标。 */
@HookItem("净化/主页/隐藏底栏消息数量")
class HideMessageBadgeItem : BaseSwitchFunctionHookItem() {
    override fun getTips(): String =
        "隐藏首页底栏「消息」入口上的未读消息数量角标（好友/群聊新消息条数不再显示）"

    override fun isEnabledByDefault(): Boolean = true

    override var isEnabled: Boolean
        get() = super.isEnabled
        set(value) {
            super.isEnabled = value
            HideMessageBadgeManager.featureActive = value
            HideMessageBadgeManager.refreshTopActivity()
        }

    override fun loadHook(classLoader: ClassLoader) {
        if (!HostVersion.isSupported()) return
        HideMessageBadgeManager.featureActive = isEnabled
        HideMessageBadgeManager.install()
    }
}

private object HideMessageBadgeManager {
    private const val PRESENTER_CLASS = "fui.a"
    private const val BADGE_CLASS = "be9.k"
    private const val BOTTOM_TAB_VIEW_CLASS =
        "com.yxcorp.gifshow.homepage.kcube.actionbar.bottom.widget.BottomTabView"

    @Volatile
    var featureActive: Boolean = false

    private var installed = false
    private val logged = AtomicBoolean(false)

    @Volatile
    private var lastMessageBadge: Any? = null

    fun install() {
        if (installed) return
        installed = true
        val presenterClass = PRESENTER_CLASS.toHostClassOrNull()
        if (presenterClass == null) {
            HookEnv.log("HideMessageBadge: $PRESENTER_CLASS not found")
            return
        }
        // fui.a.oi(be9.k)：把 TabelBadge 应用到 BottomTabView 前拦截，消息 Tab 替换为隐藏 badge
        val applyBadge = presenterClass.findMethodOrNull {
            it.declaringClass == presenterClass &&
                it.name == "oi" &&
                it.parameterCount == 1
        }
        if (applyBadge == null) {
            HookEnv.log("HideMessageBadge: fui.a.oi not found")
            return
        }
        applyBadge.hookBefore { param ->
            if (!featureActive) return@hookBefore
            val badge = param.args.getOrNull(0) ?: return@hookBefore
            if (!isMessageTab(param.thisObject)) return@hookBefore
            lastMessageBadge = badge
            val hidden = createHiddenBadge() ?: return@hookBefore
            param.args[0] = hidden
            if (logged.compareAndSet(false, true)) {
                MotionLog.i("hide message badge: suppressed message tab badge")
            }
        }
        HookEnv.log("HideMessageBadge: hook installed")
    }

    private fun isMessageTab(presenter: Any?): Boolean {
        val tabNode = runCatching { presenter?.getFieldValueOrNull("h") }.getOrNull() ?: return false
        val identifier = runCatching { tabNode.callMethod("g1") }.getOrNull() ?: return false
        val type = runCatching { identifier.getFieldValueOrNull("type")?.toString() }
            .getOrNull()?.trim()?.lowercase().orEmpty()
        val id = runCatching { identifier.getFieldValueOrNull("id")?.toString() }
            .getOrNull()?.trim()?.lowercase().orEmpty()
        return type == "ato_msg" || type == "ato_message" || id == "msg" || id == "message"
    }

    private fun createHiddenBadge(): Any? {
        val badgeClass = BADGE_CLASS.toHostClassOrNull() ?: return null
        return runCatching {
            badgeClass.findMethodOrNull {
                it.name == "h" && it.parameterCount == 0 && Modifier.isStatic(it.modifiers)
            }?.invoke(null)
        }.getOrNull()
    }

    fun refreshTopActivity() {
        val activity = HookEnv.topActivity ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        HookEnv.runOnUi {
            runCatching { activity.window?.decorView?.let(::traverse) }
                .onFailure { MotionLog.w("hide message badge refresh failed: ${it.message}") }
        }
    }

    private fun traverse(view: View?) {
        if (view == null) return
        if (view.javaClass.name == BOTTOM_TAB_VIEW_CLASS && isMessageBottomTabView(view)) {
            val badge = if (featureActive) createHiddenBadge() else lastMessageBadge
            if (badge != null) {
                runCatching {
                    view.javaClass.findMethodOrNull {
                        it.name == "a" && it.parameterCount == 1 &&
                            it.parameterTypes[0].name == BADGE_CLASS
                    }?.invoke(view, badge)
                }
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) traverse(view.getChildAt(i))
        }
    }

    private fun isMessageBottomTabView(view: View): Boolean {
        val label = runCatching {
            (view.getFieldValueOrNull("b") as? TextView)?.text?.toString()
        }.getOrNull()?.replace("\n", "")?.trim().orEmpty()
        return label == "消息" || label.equals("Message", ignoreCase = true)
    }
}
