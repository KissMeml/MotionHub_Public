package com.haifeng.motionhub.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.haifeng.motionhub.R
import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.config.DisclaimerGate
import com.haifeng.motionhub.core.hook.FeatureManager
import com.haifeng.motionhub.core.hook.base.BaseSwitchFunctionHookItem
import com.haifeng.motionhub.core.hook.item.home.FakeProfileCountsConfig
import com.haifeng.motionhub.core.hook.item.home.FakeProfileCountsItem
import com.haifeng.motionhub.core.hook.item.purify.BottomBarCleanItem
import com.haifeng.motionhub.core.hook.item.spark.AutoSparkItem
import com.haifeng.motionhub.core.hook.item.purify.BottomBarCleaner
import com.haifeng.motionhub.core.hook.item.purify.BottomBarConfig
import com.haifeng.motionhub.core.hook.item.spark.AutoSparkEngine
import com.haifeng.motionhub.core.hook.item.spark.HostSparkApi
import com.haifeng.motionhub.core.hook.item.spark.SparkConfig
import com.haifeng.motionhub.core.hook.item.spark.SparkTarget
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

internal sealed interface SettingsPage {
    data object Root : SettingsPage
    data class CategoryPage(val parentTitle: String, val title: String) : SettingsPage
    data class FeaturePage(
        val parentTitle: String,
        val category: String,
        val item: BaseSwitchFunctionHookItem,
    ) : SettingsPage
}

internal class SettingsController {
    var page by mutableStateOf<SettingsPage>(SettingsPage.Root)
        private set
    var forward by mutableStateOf(true)
        private set
    var searchQuery by mutableStateOf("")

    fun openCategory(parentTitle: String, title: String) {
        forward = true
        page = SettingsPage.CategoryPage(parentTitle, title)
    }

    fun openFeature(parentTitle: String, category: String, item: BaseSwitchFunctionHookItem) {
        forward = true
        page = SettingsPage.FeaturePage(parentTitle, category, item)
    }

    /** true 表示关闭整个设置页。 */
    fun back(): Boolean = when (val current = page) {
        SettingsPage.Root -> true
        is SettingsPage.FeaturePage -> {
            forward = false
            page = SettingsPage.CategoryPage(current.parentTitle, current.category)
            false
        }
        is SettingsPage.CategoryPage -> {
            forward = false
            page = SettingsPage.Root
            false
        }
    }
}

private data class SearchResult(
    val parentTitle: String,
    val categoryTitle: String,
    val item: BaseSwitchFunctionHookItem,
)

private val PreferredParentOrder = listOf("辅助功能", "净化")

private const val DISCLAIMER_TEXT = """MotionHub 模块仅供学习交流使用，请于下载后24小时内进行删除，使用者必须自行承担使用该模块所带来的风险和责任。
MotionHub 可以修改快手APP的行为，使用者应该仔细审查模块的操作并自行决定是否使用。
使用MotionHub可能导致快手APP不稳定、崩溃和数据丢失等问题。作者不对任何因使用该模块而导致的问题承担责任。
开发者保留对MotionHub模块的更新、修改、暂停、终止等权利，使用者应该自行确认其使用版本的安全性和稳定性。
任何人因使用MotionHub模块而导致的任何问题，作者不承担任何责任，一切后果由使用者自行承担。
对于使用MotionHub模块所产生的任何问题，作者不提供任何形式的技术支持和解决方案。
MotionHub模块禁止在国内平台传播，如果你想模块长久稳定的更新下去那么就不要在国内平台发布本模块截图/视频/安装包。"""

@Composable
private fun DisclaimerScreen(onDismiss: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf(false) }

    MiuixSettingsScaffold(
        title = "免责声明",
        onBack = onDismiss,
        isRoot = true,
    ) {
        item(key = "disclaimer-tip") {
            SettingsCard {
                BasicComponent(
                    summary = "使用前请仔细阅读以下声明，输入「我知道了」并确认后模块将自动重启快手并生效功能",
                )
            }
        }
        item(key = "disclaimer-text") {
            SettingsCard {
                Text(
                    text = DISCLAIMER_TEXT,
                    style = MiuixTheme.textStyles.body2,
                    color = colors.onBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
        item(key = "disclaimer-input") {
            SettingsCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    TextField(
                        value = input,
                        onValueChange = { value ->
                            input = value
                            error = null
                        },
                        label = "请输入「我知道了」",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        Text(
                            text = error!!,
                            style = MiuixTheme.textStyles.footnote1,
                            color = colors.error,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            text = "取消",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = "确定",
                            onClick = {
                                if (confirming) return@TextButton
                                if (input.trim() != "我知道了") {
                                    error = "请输入「我知道了」后点确定"
                                    return@TextButton
                                }
                                confirming = true
                                val result = runCatching { DisclaimerGate.accept() }
                                if (result.isFailure) {
                                    error = "保存失败：${result.exceptionOrNull()?.message ?: "未知错误"}"
                                    confirming = false
                                } else {
                                    ToastManager.show("已同意免责声明，正在重启快手")
                                    HookEnv.postDelayed(800) {
                                        runCatching { FeatureManager.restartHost(HookEnv.hostContext) }
                                            .onFailure { confirming = false }
                                    }
                                }
                            },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        item(key = "disclaimer-bottom-space") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
internal fun MotionSettingsScreen(controller: SettingsController, onDismiss: () -> Unit) {
    if (!DisclaimerGate.accepted()) {
        DisclaimerScreen(onDismiss)
        return
    }
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = controller.page,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val enter = tween<IntOffset>(durationMillis = 320, easing = FastOutSlowInEasing)
                val exit = tween<IntOffset>(durationMillis = 280, easing = FastOutSlowInEasing)
                if (controller.forward) {
                    (slideInHorizontally(animationSpec = enter) { it / 4 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(animationSpec = exit) { -it / 4 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(animationSpec = enter) { -it / 4 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(animationSpec = exit) { it / 4 } + fadeOut(tween(180)))
                }
            },
            contentKey = { page ->
                when (page) {
                    SettingsPage.Root -> "root"
                    is SettingsPage.CategoryPage -> "category:${page.parentTitle}/${page.title}"
                    is SettingsPage.FeaturePage -> "feature:${page.item.key}"
                }
            },
            label = "miuix-settings-pages",
        ) { page ->
            when (page) {
                SettingsPage.Root -> RootSettingsPage(controller, onDismiss)
                is SettingsPage.CategoryPage -> CategorySettingsPage(controller, page, onDismiss)
                is SettingsPage.FeaturePage -> FeatureSettingsPage(controller, page, onDismiss)
            }
        }
        FullScreenWatermark()
    }
}

/**
 * miuix 设置页骨架：固定居中标题 SmallTopAppBar + 渐进顶栏模糊（API 33+）+ 可滚动 LazyColumn。
 * 内容通过 contentPadding 为顶栏留出初始空间，滚动时穿过顶栏下方触发模糊。
 */
@Composable
private fun MiuixSettingsScaffold(
    title: String,
    onBack: (() -> Unit)?,
    isRoot: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val backdrop = rememberMotionBlurBackdrop()
    val blurActive = backdrop != null
    val barColor = if (blurActive) Color.Transparent else colors.surface
    val listState = rememberLazyListState()

    Scaffold(
        containerColor = colors.surface,
        topBar = {
            MotionBlurredTopBar(
                backdrop = backdrop,
                blurEnabled = blurActive,
            ) {
                SmallTopAppBar(
                    title = title,
                    color = barColor,
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = if (isRoot) {
                                        Icons.Rounded.Close
                                    } else {
                                        Icons.AutoMirrored.Rounded.ArrowBack
                                    },
                                    contentDescription = if (isRoot) "关闭" else "返回",
                                    tint = colors.onBackground,
                                )
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                ),
                content = content,
            )
        }
    }
}

@Composable
private fun GroupHeading(title: String, detail: String? = null) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.title3,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (!detail.isNullOrBlank()) {
            Text(
                text = detail,
                style = MiuixTheme.textStyles.footnote1,
                color = colors.onBackgroundVariant,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        content = content,
    )
}

@Composable
private fun SettingsSearchField(
    value: String,
    onValueChange: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp, bottom = 4.dp),
        label = stringResource(R.string.settings_search_hint),
        useLabelAsPlaceholder = true,
        singleLine = true,
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 14.dp, end = 6.dp),
            )
        },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.settings_search_clear),
                        tint = colors.onSurfaceVariantSummary,
                    )
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun RootSettingsPage(controller: SettingsController, onDismiss: () -> Unit) {
    val parentGroups = FeatureManager.parentGroups
    val orderedGroups = remember(parentGroups) { orderParentGroups(parentGroups) }
    val query = controller.searchQuery.trim()
    val searchResults = remember(query, parentGroups) {
        if (query.isBlank()) {
            emptyList()
        } else {
            parentGroups.flatMap { (parentTitle, categories) ->
                categories.flatMap { category ->
                    category.items.filter { item ->
                        item.itemName.contains(query, ignoreCase = true) ||
                            (item.getTips()?.contains(query, ignoreCase = true) == true) ||
                            category.title.contains(query, ignoreCase = true) ||
                            parentTitle.contains(query, ignoreCase = true)
                    }.map { SearchResult(parentTitle, category.title, it) }
                }
            }
        }
    }

    MiuixSettingsScaffold(
        title = stringResource(R.string.app_name),
        onBack = onDismiss,
        isRoot = true,
    ) {
        item(key = "search") {
            SettingsSearchField(
                value = controller.searchQuery,
                onValueChange = { controller.searchQuery = it },
            )
        }
        if (FeatureManager.safeMode && query.isBlank()) {
            item(key = "safe-mode-banner") {
                SettingsCard {
                    BasicComponent(
                        title = "安全模式中",
                        summary = "仅保留模块设置入口，功能暂未加载；可在下方「安全模式」中关闭并重启快手恢复功能",
                        summaryColor = BasicComponentDefaults.summaryColor(color = MiuixTheme.colorScheme.error),
                    )
                }
            }
        }
        if (query.isBlank()) {
            orderedGroups.forEach { (parentTitle, categories) ->
                item(key = "heading-$parentTitle") {
                    GroupHeading(title = parentTitle)
                }
                item(key = "group-$parentTitle") {
                    SettingsCard {
                        categories.forEachIndexed { index, category ->
                            ArrowPreference(
                                title = category.title,
                                summary = "${category.items.size} 项功能",
                                onClick = { controller.openCategory(parentTitle, category.title) },
                            )
                            if (index != categories.lastIndex) {
                                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }
            }
            item(key = "heading-safe-mode") { GroupHeading(title = "安全模式") }
            item(key = "card-safe-mode") {
                SafeModeSettingsCard()
            }
            item(key = "heading-tools") { GroupHeading(title = "工具") }
            item(key = "card-tools") {
                SettingsCard {
                    ArrowPreference(
                        title = "重新查找 DexKit 方法",
                        summary = "清除 DexKit 缓存并重启快手，重启后自动重新查找混淆方法",
                        onClick = { FeatureManager.rescanDexkit() },
                    )
                }
            }
            item(key = "heading-about") { GroupHeading(title = "关于") }
            item(key = "card-about") {
                SettingsCard {
                    AboutLinkPreference(
                        title = "Telegram 频道",
                        url = "https://t.me/MotionHub_CI",
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    AboutLinkPreference(
                        title = "Telegram 群组",
                        url = "https://t.me/MotionHub_Chat",
                    )
                }
            }
        } else if (searchResults.isEmpty()) {
            item(key = "search-empty") {
                Text(
                    text = stringResource(R.string.settings_search_empty),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 24.dp),
                )
            }
        } else {
            item(key = "heading-results") {
                GroupHeading(
                    title = stringResource(R.string.settings_search_results),
                    detail = "${searchResults.size} 项",
                )
            }
            item(key = "card-results") {
                SettingsCard {
                    searchResults.forEachIndexed { index, result ->
                        FeatureRow(
                            controller = controller,
                            parentTitle = result.parentTitle,
                            categoryTitle = result.categoryTitle,
                            hookItem = result.item,
                        )
                        if (index != searchResults.lastIndex) {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySettingsPage(
    controller: SettingsController,
    page: SettingsPage.CategoryPage,
    onDismiss: () -> Unit,
) {
    val items = FeatureManager.parentGroups
        .firstOrNull { it.first == page.parentTitle }
        ?.second
        ?.firstOrNull { it.title == page.title }
        ?.items
        .orEmpty()

    MiuixSettingsScaffold(
        title = page.title,
        onBack = { if (controller.back()) onDismiss() },
    ) {
        item(key = "card") {
            SettingsCard {
                if (items.isEmpty()) {
                    BasicComponent(summary = "暂无功能")
                } else {
                    items.forEachIndexed { index, item ->
                        FeatureRow(
                            controller = controller,
                            parentTitle = page.parentTitle,
                            categoryTitle = page.title,
                            hookItem = item,
                        )
                        if (index != items.lastIndex) {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeModeSettingsCard() {
    var safeMode by remember { mutableStateOf(FeatureManager.userSafeMode) }
    val crashTriggered = FeatureManager.crashSafeMode
    SettingsCard {
        SwitchPreference(
            checked = safeMode,
            onCheckedChange = { enabled ->
                if (safeMode == enabled) return@SwitchPreference
                safeMode = enabled
                FeatureManager.setUserSafeMode(enabled)
                ToastManager.show(
                    if (enabled) "已开启安全模式，3 秒后重启快手" else "已关闭安全模式，3 秒后重启快手",
                )
                HookEnv.postDelayed(3_000) {
                    runCatching { FeatureManager.restartHost(HookEnv.hostContext) }
                }
            },
            title = "安全模式",
            summary = if (crashTriggered) {
                "检测到快手连续启动失败，本次已自动进入安全模式；开启时仅加载模块设置入口，不加载任何功能，开关设置会保留"
            } else {
                "开启后重启快手仅加载模块设置入口，不加载任何功能；原有开关设置会保留，用于排查功能导致的闪退"
            },
        )
    }
}

@Composable
private fun AboutLinkPreference(title: String, url: String) {
    ArrowPreference(
        title = title,
        summary = url,
        onClick = { openExternalUrl(url) },
    )
}

@Composable
private fun FeatureRow(
    controller: SettingsController,
    parentTitle: String,
    categoryTitle: String,
    hookItem: BaseSwitchFunctionHookItem,
) {
    var checked by remember(hookItem) { mutableStateOf(hookItem.isEnabled) }
    val errorText = when {
        hookItem.hasError -> "加载失败：${hookItem.errors.lastOrNull()?.message ?: "未知错误"}"
        FeatureManager.isWaitingForScan(hookItem) -> "等待适配当前快手版本"
        else -> null
    }
    val safeModeText = if (FeatureManager.safeMode) "安全模式中，功能暂未加载" else null
    val summary = listOfNotNull(hookItem.getTips(), errorText, safeModeText)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifBlank { null }
    val summaryColor = if (hookItem.hasError) {
        BasicComponentDefaults.summaryColor(color = MiuixTheme.colorScheme.error)
    } else {
        BasicComponentDefaults.summaryColor()
    }

    fun onToggle(enabled: Boolean) {
        checked = enabled
        hookItem.isEnabled = enabled
        FeatureManager.onItemToggled(hookItem)
        ToastManager.show(if (enabled) "${hookItem.itemName} 已开启" else "${hookItem.itemName} 已关闭")
    }

    if (hookItem.isActionItem) {
        ArrowPreference(
            title = hookItem.itemName,
            summary = summary,
            summaryColor = summaryColor,
            onClick = { hookItem.invokeAction() },
        )
        return
    }
    if (hookItem.hasSettingsPage) {
        BasicComponent(
            title = hookItem.itemName,
            summary = summary,
            summaryColor = summaryColor,
            onClick = { controller.openFeature(parentTitle, categoryTitle, hookItem) },
            endActions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Switch(
                        checked = checked,
                        onCheckedChange = { enabled -> onToggle(enabled) },
                    )
                }
            },
        )
    } else {
        SwitchPreference(
            checked = checked,
            onCheckedChange = { enabled -> onToggle(enabled) },
            title = hookItem.itemName,
            summary = summary,
            summaryColor = summaryColor,
        )
    }
}

@Composable
private fun FeatureSettingsPage(
    controller: SettingsController,
    page: SettingsPage.FeaturePage,
    onDismiss: () -> Unit,
) {
    MiuixSettingsScaffold(
        title = page.item.itemName,
        onBack = { if (controller.back()) onDismiss() },
    ) {
        item(key = "content") {
            when (val item = page.item) {
                is AutoSparkItem -> AutoSparkSettings()
                is BottomBarCleanItem -> BottomBarCleanSettings()
                is FakeProfileCountsItem -> FakeProfileCountsSettings()
                else -> DefaultFeatureSettings(item)
            }
        }
    }
}

@Composable
private fun DefaultFeatureSettings(item: BaseSwitchFunctionHookItem) {
    Column(Modifier.fillMaxWidth()) {
        SmallTitle(text = "说明")
        SettingsCard {
            BasicComponent(
                summary = item.getTips()?.takeIf { it.isNotBlank() } ?: "该功能没有额外设置",
            )
        }
    }
}

private enum class PickerKind { FRIEND, GROUP }

@Composable
private fun AutoSparkSettings() {
    var friends by remember { mutableStateOf(SparkConfig.getFriends()) }
    var groups by remember { mutableStateOf(SparkConfig.getGroups()) }
    var picker by remember { mutableStateOf<PickerKind?>(null) }
    var pickerRows by remember { mutableStateOf<List<SparkTarget>>(emptyList()) }
    var pickerLoading by remember { mutableStateOf(false) }
    var pickerError by remember { mutableStateOf<String?>(null) }
    var pickerSelectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var toastEnabled by remember { mutableStateOf(SparkConfig.isToastEnabled()) }
    var emojiCountText by remember { mutableStateOf(SparkConfig.getEmojiCount().toString()) }

    fun loadPicker(kind: PickerKind) {
        pickerLoading = true
        pickerError = null
        Thread({
            val loaded = runCatching {
                if (kind == PickerKind.FRIEND) HostSparkApi.loadMyFriends() else HostSparkApi.loadMyGroups()
            }.onFailure { HookEnv.log("load picker list failed", it) }.getOrDefault(emptyList())
            val existing = if (kind == PickerKind.FRIEND) SparkConfig.getFriends() else SparkConfig.getGroups()
            val merged = loaded + existing.filter { old -> loaded.none { it.id == old.id } }
            HookEnv.runOnUi {
                if (picker != kind) return@runOnUi
                pickerRows = merged
                pickerLoading = false
                pickerError = if (merged.isEmpty()) "读取失败或列表为空，请稍后重试" else null
            }
        }, "MotionHub-Picker").start()
    }

    fun openPicker(kind: PickerKind) {
        val existing = if (kind == PickerKind.FRIEND) friends else groups
        picker = kind
        pickerRows = emptyList()
        pickerSelectedIds = existing.map { it.id }.toSet()
        loadPicker(kind)
    }

    Column(Modifier.fillMaxWidth()) {
        SmallTitle(text = "说明")
        SettingsCard {
            BasicComponent(
                summary = "每天打开快手后自动检查并续火花；已点亮火花的好友/群会自动跳过，切到后台仍会继续执行",
            )
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            ArrowPreference(
                title = "立即续火",
                onClick = { AutoSparkEngine.schedule(true) },
            )
        }
        SmallTitle(text = "续火完成提示")
        SettingsCard {
            SwitchPreference(
                checked = toastEnabled,
                onCheckedChange = { enabled ->
                    toastEnabled = enabled
                    SparkConfig.setToastEnabled(enabled)
                },
                title = "续火完成提示",
                summary = "续火完成后在后台弹出 Toast：续火完成 共xx个好友，xx个群",
            )
        }
        SmallTitle(text = "一次性表情包数量")
        SettingsCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                TextField(
                    value = emojiCountText,
                    onValueChange = { value ->
                        val filtered = value.filter(Char::isDigit).take(2)
                        emojiCountText = filtered
                        SparkConfig.setEmojiCount(filtered.toIntOrNull() ?: 1)
                    },
                    label = "每个好友/群聊一次性发送表情包数量",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        SmallTitle(text = "好友列表")
        SettingsCard {
            ArrowPreference(
                title = "选择续火好友",
                summary = if (friends.isEmpty()) {
                    "未选择好友，点击从好友列表中勾选"
                } else {
                    "已选 ${friends.size} 位好友：${friends.take(5).joinToString("、") { it.name }}${if (friends.size > 5) " 等" else ""}"
                },
                onClick = { openPicker(PickerKind.FRIEND) },
            )
        }
        SmallTitle(text = "群聊列表")
        SettingsCard {
            ArrowPreference(
                title = "选择续火群聊",
                summary = if (groups.isEmpty()) {
                    "未选择群聊，点击从群聊列表中勾选"
                } else {
                    "已选 ${groups.size} 个群聊：${groups.take(5).joinToString("、") { it.name }}${if (groups.size > 5) " 等" else ""}"
                },
                onClick = { openPicker(PickerKind.GROUP) },
            )
        }
    }

    picker?.let { kind ->
        MiuixSelectionDialog(
            title = if (kind == PickerKind.FRIEND) "选择续火好友" else "选择续火群聊",
            rows = pickerRows,
            loading = pickerLoading,
            error = pickerError,
            initialSelectedIds = pickerSelectedIds,
            onRetry = { loadPicker(kind) },
            onDismiss = { picker = null },
            onConfirm = { selected ->
                if (kind == PickerKind.FRIEND) {
                    SparkConfig.setFriends(selected)
                    friends = SparkConfig.getFriends()
                } else {
                    SparkConfig.setGroups(selected)
                    groups = SparkConfig.getGroups()
                }
                picker = null
                ToastManager.show(
                    if (kind == PickerKind.FRIEND) "已保存 ${selected.size} 位好友" else "已保存 ${selected.size} 个群聊",
                )
            },
        )
    }
}

@Composable
private fun BottomBarCleanSettings() {
    var hideHome by remember { mutableStateOf(BottomBarConfig.isHideHome()) }
    var hideFeature by remember { mutableStateOf(BottomBarConfig.isHideFeature()) }
    var hidePublish by remember { mutableStateOf(BottomBarConfig.isHidePublish()) }
    var hideMsg by remember { mutableStateOf(BottomBarConfig.isHideMsg()) }

    Column(Modifier.fillMaxWidth()) {
        SettingsCard {
            SwitchPreference(
                checked = hideHome,
                onCheckedChange = { value ->
                    hideHome = value
                    BottomBarConfig.setHideHome(value)
                    BottomBarCleaner.refreshTopActivity()
                },
                title = "首页",
                summary = "隐藏底栏「首页」入口，重启或返回首页后生效",
            )
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(
                checked = hideFeature,
                onCheckedChange = { value ->
                    hideFeature = value
                    BottomBarConfig.setHideFeature(value)
                    BottomBarCleaner.refreshTopActivity()
                },
                title = "精选",
                summary = "隐藏底栏「精选」入口",
            )
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(
                checked = hidePublish,
                onCheckedChange = { value ->
                    hidePublish = value
                    BottomBarConfig.setHidePublish(value)
                    BottomBarCleaner.refreshTopActivity()
                },
                title = "加号",
                summary = "隐藏底栏中间「加号」发布入口",
            )
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(
                checked = hideMsg,
                onCheckedChange = { value ->
                    hideMsg = value
                    BottomBarConfig.setHideMsg(value)
                    BottomBarCleaner.refreshTopActivity()
                },
                title = "消息",
                summary = "隐藏底栏「消息」入口",
            )
        }
        SmallTitle(text = "固定保留")
        SettingsCard {
            BasicComponent(
                title = "我",
                summary = "「我」为固定入口，不可精简",
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}


@Composable
private fun FakeProfileCountsSettings() {
    var fans by remember { mutableStateOf(FakeProfileCountsConfig.getFans()) }
    var following by remember { mutableStateOf(FakeProfileCountsConfig.getFollowing()) }
    var likes by remember { mutableStateOf(FakeProfileCountsConfig.getLikes()) }

    Column(Modifier.fillMaxWidth()) {
        SmallTitle(text = "说明")
        SettingsCard {
            BasicComponent(
                summary = "自定义个人主页的粉丝、关注、获赞，需要重启生效",
            )
        }
        SmallTitle(text = "伪装数值")
        SettingsCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                TextField(
                    value = fans,
                    onValueChange = { value ->
                        val filtered = value.filter(Char::isDigit).take(12)
                        fans = filtered
                        FakeProfileCountsConfig.setFans(filtered)
                    },
                    label = "粉丝数量",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                TextField(
                    value = following,
                    onValueChange = { value ->
                        val filtered = value.filter(Char::isDigit).take(12)
                        following = filtered
                        FakeProfileCountsConfig.setFollowing(filtered)
                    },
                    label = "关注数量",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                TextField(
                    value = likes,
                    onValueChange = { value ->
                        val filtered = value.filter(Char::isDigit).take(15)
                        likes = filtered
                        FakeProfileCountsConfig.setLikes(filtered)
                    },
                    label = "获赞数量",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** 根页面按父分类分组展示，优先「辅助功能」「净化」，其余父分类追加在后。 */
private fun orderParentGroups(
    groups: List<Pair<String, List<FeatureManager.CategoryGroup>>>,
): List<Pair<String, List<FeatureManager.CategoryGroup>>> {
    if (groups.size <= 1) return groups
    val preferred = PreferredParentOrder.mapNotNull { name -> groups.firstOrNull { it.first == name } }
    val others = groups.filter { it.first !in PreferredParentOrder }
    return preferred + others
}

private fun openExternalUrl(url: String) {
    val context: Context = HookEnv.topActivity ?: HookEnv.hostContext
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("MotionHub", url))
            ToastManager.show("已复制链接：$url")
        }.onFailure { HookEnv.log("open url failed", it) }
    }
}
