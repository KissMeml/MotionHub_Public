package com.haifeng.motionhub.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haifeng.motionhub.R
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

private data class ScanProgress(val current: Int = 0, val total: Int = 0, val done: Boolean = false) {
    val fraction: Float
        get() = when {
            done -> 1f
            total > 0 -> ((current - 1).coerceAtLeast(0).toFloat() / total).coerceIn(0f, 1f)
            else -> 0f
        }
}

/** DexKit 查找进度弹窗（miuix 居中卡片 + 线性进度条）。 */
class HostScanPrompt private constructor(private val activity: Activity) {
    private val dialog = Dialog(activity, R.style.Theme_MotionHub_FullScreenDialog)
    private val progress = mutableStateOf(ScanProgress())
    private val host = DialogComposeHost(dialog.context)
    private var closed = false

    val isShowing: Boolean get() = !closed && dialog.isShowing

    init {
        host.setContent {
            MiuixTheme(colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                ScanDialogContent(progress.value)
            }
        }
        dialog.setContentView(host)
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnShowListener {
            val window = dialog.window ?: return@setOnShowListener
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        }
    }

    fun setProgress(current: Int, total: Int) {
        if (closed) return
        progress.value = ScanProgress(current, total)
    }

    fun setDone() {
        if (closed) return
        progress.value = progress.value.copy(done = true)
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { dialog.dismiss() }
    }

    companion object {
        fun show(activity: Activity): HostScanPrompt {
            val prompt = HostScanPrompt(activity)
            prompt.dialog.show()
            return prompt
        }
    }
}

@Composable
private fun ScanDialogContent(progress: ScanProgress) {
    val colors = MiuixTheme.colorScheme
    val fraction by animateFloatAsState(progress.fraction, label = "scanProgress")
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.32f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text(
                    text = "MotionHub 正在适配当前快手版本",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "首次使用或快手、模块更新后需要查找一次，完成后会自动重启快手…",
                    fontSize = 13.sp,
                    color = colors.onSurface.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (progress.done) "适配完成，正在重启快手…" else "正在查找混淆目标…",
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp,
                        color = colors.onSurface,
                    )
                    if (progress.total > 0) {
                        Text(
                            text = "${progress.current} / ${progress.total}",
                            fontSize = 14.sp,
                            color = colors.primary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = fraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                )
            }
        }
    }
}
