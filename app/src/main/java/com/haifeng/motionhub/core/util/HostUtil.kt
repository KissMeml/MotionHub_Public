package com.haifeng.motionhub.core.util

import android.content.Context
import android.content.Intent
import android.os.Process

object HostUtil {
    /** 拉起启动页后结束当前进程 */
    fun restart(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        Process.killProcess(Process.myPid())
    }
}
