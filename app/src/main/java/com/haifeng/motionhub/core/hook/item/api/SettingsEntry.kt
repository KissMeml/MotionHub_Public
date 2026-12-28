package com.haifeng.motionhub.core.hook.item.api

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.RelativeLayout
import android.widget.TextView
import com.haifeng.motionhub.R
import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.hook.FeatureManager
import com.haifeng.motionhub.core.hook.annotation.API
import com.haifeng.motionhub.core.hook.base.BaseHookItem
import com.haifeng.motionhub.core.hook.hookAfter
import com.haifeng.motionhub.core.util.HostVersion
import com.haifeng.motionhub.core.util.callMethod
import com.haifeng.motionhub.core.util.findMethodOrNull
import com.haifeng.motionhub.core.util.getFieldValueOrNull
import com.haifeng.motionhub.core.util.toHostClassOrNull

/**
 * 快手「设置」页的模块入口，强制开启，不显示在模块设置页。
 *
 * 参考 WeChatXposed 在新版设置页右上角注入文字入口的思路：
 * 快手设置页使用 SettingItemListFragment 自带的 KwaiActionBar，这里在页面创建/resume 时
 * 把「MotionHub」放到顶栏右上角，点击打开 miuix 全屏设置页。
 * 不依赖设置列表项的具体实现，因此后续快手改版设置列表时入口理论上仍然保留。
 * 版本不支持时不注入任何入口。
 */
@API("注入快手设置")
object SettingsEntry : BaseHookItem() {
    override val loadInSafeMode: Boolean get() = true

    private const val FRAGMENT_CLASS = "com.yxcorp.gifshow.settings.page.SettingItemListFragment"
    private const val ENTRY_TITLE = "MotionHub"
    // Android 要求 View.setTag(int, Object) 的 key 必须是应用资源 id，不能使用自定义常量
    private val TAG_KEY = R.id.motionhub_settings_entry_tag

    override fun loadHook(classLoader: ClassLoader) {
        if (!HostVersion.isSupported()) {
            HookEnv.log("settings entry: unsupported host version")
            return
        }
        val fragClass = FRAGMENT_CLASS.toHostClassOrNull()
        if (fragClass == null) {
            HookEnv.log("settings entry: $FRAGMENT_CLASS not found")
            return
        }
        val onViewCreated = fragClass.findMethodOrNull {
            it.name == "onViewCreated" && it.parameterCount == 2 &&
                it.parameterTypes[0] == View::class.java &&
                it.parameterTypes[1] == Bundle::class.java
        }
        onViewCreated?.hookAfter { p -> inject(p.thisObject) }
        val onResume = fragClass.findMethodOrNull { it.name == "onResume" && it.parameterCount == 0 }
        onResume?.hookAfter { p -> inject(p.thisObject) }
        val doBindView = fragClass.findMethodOrNull {
            it.name == "doBindView" && it.parameterCount == 1 &&
                it.parameterTypes[0] == View::class.java
        }
        doBindView?.hookAfter { p -> inject(p.thisObject) }
        HookEnv.log("settings entry hooks registered: onViewCreated=${onViewCreated != null} onResume=${onResume != null} doBindView=${doBindView != null}")
    }

    private fun inject(fragment: Any?) {
        fragment ?: return
        if (!HostVersion.isSupported()) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { injectOnUi(fragment) }.onFailure { HookEnv.log("inject settings entry failed", it) }
            HookEnv.postDelayed(300) {
                runCatching { injectOnUi(fragment) }.onFailure { HookEnv.log("inject settings entry failed", it) }
            }
        } else {
            HookEnv.runOnUi {
                runCatching { injectOnUi(fragment) }.onFailure { HookEnv.log("inject settings entry failed", it) }
            }
        }
    }

    private fun injectOnUi(fragment: Any) {
        val activity = (runCatching { fragment.javaClass.getMethod("getActivity").invoke(fragment) }.getOrNull() as? Activity)
        if (activity == null) {
            HookEnv.log("settings entry: fragment activity is null (${fragment.javaClass.name})")
            return
        }
        if (activity.isFinishing || activity.isDestroyed) return
        val actionBar = fragment.getFieldValueOrNull("b") as? ViewGroup
        if (actionBar == null) {
            HookEnv.log("settings entry: actionBar field b missing (${fragment.javaClass.name})")
            return
        }
        injectActionBar(actionBar, activity)
    }

    private fun injectActionBar(actionBar: ViewGroup, activity: Activity) {
        if (actionBar.getTag(TAG_KEY) == true) return
        if (actionBar !is RelativeLayout) {
            HookEnv.log("inject settings entry skipped: actionBar is ${actionBar.javaClass.name}")
            return
        }
        val ctx = actionBar.context
        val titleView = runCatching { actionBar.callMethod("getTitleTextView") as? TextView }.getOrNull()
        val textColor = titleView?.currentTextColor?.takeIf { it != 0 } ?: Color.DKGRAY

        // 始终自行添加右上角入口，不占用宿主自带按钮（设置页会重置/隐藏自带右侧按钮）
        val entry = TextView(ctx).apply {
            text = ENTRY_TITLE
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            isSingleLine = true
            includeFontPadding = false
            setPadding(dp(ctx, 12), 0, dp(ctx, 12), 0)
            isClickable = true
            contentDescription = "打开 MotionHub 设置"
            setOnClickListener {
                runCatching { FeatureManager.openSettings(activity) }
                    .onFailure { HookEnv.log("open MotionHub settings failed", it) }
            }
        }
        val lp = RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ).apply {
            addRule(RelativeLayout.ALIGN_PARENT_RIGHT)
            addRule(RelativeLayout.CENTER_VERTICAL)
            rightMargin = dp(ctx, 6)
        }
        actionBar.addView(entry, lp)
        entry.bringToFront()
        actionBar.setTag(TAG_KEY, true)
        HookEnv.log("settings entry injected into ${activity.javaClass.name}")
    }

    private fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
}
