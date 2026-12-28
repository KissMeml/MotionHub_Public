package com.haifeng.motionhub.core.proxy

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.AssetManager
import android.content.res.Resources
import com.haifeng.motionhub.core.HookEnv

/** 把模块 APK 资源追加到宿主 Resources 中，让模块 UI 能在快手进程里取到自己的资源。 */
@SuppressLint("DiscouragedPrivateApi")
object ResInjector {
    private val addAssetPath by lazy {
        AssetManager::class.java.getDeclaredMethod("addAssetPath", String::class.java)
            .apply { isAccessible = true }
    }

    fun inject(context: Context) = inject(context.resources)

    fun inject(res: Resources) {
        try {
            addAssetPath.invoke(res.assets, HookEnv.moduleApkPath)
        } catch (t: Throwable) {
            HookEnv.log("inject module resources failed", t)
        }
    }
}
