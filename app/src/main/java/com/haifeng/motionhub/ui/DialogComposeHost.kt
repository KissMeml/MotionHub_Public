package com.haifeng.motionhub.ui

import android.content.Context
import android.util.Log
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner

/**
 * Dialog 的窗口不是 ComponentActivity，ComposeView 需要手动补齐
 * Lifecycle / SavedState / ViewModelStore / BackDispatcher 四个 owner。
 */
internal class DialogComposeHost(context: Context) : FrameLayout(context),
    LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner, OnBackPressedDispatcherOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val composeView = ComposeView(context)
    private val backDispatcher = OnBackPressedDispatcher()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry
    override val viewModelStore: ViewModelStore = ViewModelStore()
    override val onBackPressedDispatcher: OnBackPressedDispatcher get() = backDispatcher

    init {
        savedStateRegistryController.performRestore(null)
        val ownersReady =
            setOwnerTag("androidx.lifecycle.ViewTreeLifecycleOwner", LifecycleOwner::class.java) &&
                setOwnerTag(
                    "androidx.savedstate.ViewTreeSavedStateRegistryOwner",
                    SavedStateRegistryOwner::class.java
                ) &&
                setOwnerTag(
                    "androidx.lifecycle.ViewTreeViewModelStoreOwner",
                    ViewModelStoreOwner::class.java
                )
        check(ownersReady) { "ViewTree owners unavailable" }
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        addView(composeView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setContent(content: @Composable () -> Unit) {
        composeView.setContent {
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides this@DialogComposeHost) {
                content()
            }
        }
    }

    private fun setOwnerTag(ownerClassName: String, ownerInterface: Class<*>): Boolean {
        return runCatching {
            val ownerClass = Class.forName(ownerClassName)
            ownerClass.getMethod("set", View::class.java, ownerInterface).invoke(null, this, this)
        }.onFailure {
            Log.e("MotionHubSettings", "Unable to set $ownerClassName", it)
        }.isSuccess
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
            .takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val height = MeasureSpec.getSize(heightMeasureSpec)
            .takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    override fun onDetachedFromWindow() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDetachedFromWindow()
    }
}
