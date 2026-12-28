package com.haifeng.motionhub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.haifeng.motionhub.core.hook.item.spark.SparkTarget
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** 使用 miuix 组件实现的好友/群聊多选对话框 */
@Composable
fun MiuixSelectionDialog(
    title: String,
    rows: List<SparkTarget>,
    loading: Boolean,
    error: String?,
    initialSelectedIds: Set<String>,
    onRetry: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (List<SparkTarget>) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        MiuixTheme(colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
            val colors = MiuixTheme.colorScheme
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .padding(horizontal = 18.dp, vertical = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surface,
                    ) {
                        SelectContent(
                            title = title,
                            rows = rows,
                            loading = loading,
                            error = error,
                            initialSelectedIds = initialSelectedIds,
                            onRetry = onRetry,
                            onDismiss = onDismiss,
                            onConfirm = onConfirm,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectContent(
    title: String,
    rows: List<SparkTarget>,
    loading: Boolean,
    error: String?,
    initialSelectedIds: Set<String>,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
    onConfirm: (List<SparkTarget>) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var selected by remember(rows) { mutableStateOf(initialSelectedIds) }
    val q = query.trim().lowercase()
    val visible = if (q.isEmpty()) rows else rows.filter {
        it.name.lowercase().contains(q) || it.id.lowercase().contains(q)
    }
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val height = minOf(screenHeight * 0.78f, screenHeight - 120.dp).coerceAtLeast(240.dp)

    Column(Modifier.fillMaxWidth().height(height).padding(horizontal = 18.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "已选 ${selected.size}",
                fontSize = 13.sp,
                color = colors.primary,
            )
        }
        Spacer(Modifier.height(10.dp))

        when {
            loading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    InfiniteProgressIndicator(size = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(text = "正在读取列表…", fontSize = 14.sp, color = colors.onSurface)
                }
            }

            error != null && rows.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = error, fontSize = 14.sp, color = colors.onSurface)
                    if (onRetry != null) {
                        Spacer(Modifier.height(12.dp))
                        TextButton(
                            text = "重试",
                            onClick = onRetry,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }

            rows.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "没有可选择的项目", fontSize = 14.sp, color = colors.onSurfaceVariantSummary)
                }
            }

            else -> {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    label = "搜索名称或 ID",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    val visibleIds = visible.map { it.id }.toSet()
                    items(visible, key = { it.id }) { item ->
                        val checked = item.id in selected
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = checked,
                                    role = Role.Checkbox,
                                    onValueChange = { on ->
                                        selected = if (on) selected + item.id else selected - item.id
                                    },
                                )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        fontSize = 15.sp,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "ID：${item.id}",
                                        fontSize = 12.sp,
                                        color = colors.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Checkbox(
                                    state = ToggleableState(checked),
                                    onClick = null,
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(colors.outline.copy(alpha = 0.15f))
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val allOn = visible.isNotEmpty() && visible.all { it.id in selected }
                    TextButton(
                        text = if (allOn) "取消全选" else "全选",
                        onClick = {
                            selected = if (allOn) selected - visibleIds(visible) else selected + visibleIds(visible)
                        },
                        enabled = visible.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        text = "取消",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        text = "确定",
                        onClick = { onConfirm(rows.filter { it.id in selected }) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
                return
            }
        }

        Spacer(Modifier.height(12.dp))
        TextButton(
            text = "取消",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun visibleIds(list: List<SparkTarget>): Set<String> = list.map { it.id }.toSet()
