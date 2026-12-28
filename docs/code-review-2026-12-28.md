# MotionHub 代码审查记录（2026-12-28）

## 审查信息

- 审查对象：`XiaoYu2733/MotionHub_Public`，`main` 分支提交 `e52448b`（`chore:更新readme`）
- 审查方式：静态阅读 `app` 与 `annotation-scanner` 全部 Kotlin 源码；未在本地编译、未在真机运行
- 结论：整体架构清晰，已有版本门禁、免责声明门禁、崩溃安全模式、分功能错误日志等保护；下面按严重程度列出发现的问题和修复建议

## 问题汇总

| 编号 | 严重程度 | 位置 | 问题概述 |
| --- | --- | --- | --- |
| 1 | 中高 | `FeatureManager.kt:103,140-145,196-201` | 崩溃安全模式计数在首页 resume 时被提前清零 |
| 2 | 中 | `DexFinder.kt:87-89` | DexKit 扫描失败的项仍被标记为已扫描 |
| 3 | 中 | `ToastManager.kt:153-159` | 悬浮窗 Toast 移除方式错误，可能泄漏窗口 |
| 4 | 中低 | `MotionLog.kt:22-24,43,62` | `SimpleDateFormat` 跨线程并发使用 |
| 5 | 中低 | `AutoSparkItem.kt:716-718` | 群火花状态查询回退到无关群，可能误判 |
| 6 | 低 | `PreventRecallItem.kt:379-391` | 防撤回缓存键在会话信息缺失时可能串会话 |
| 7 | 低 | `ImageSaveDialog.kt:377-398` | 缩略图缓存无上限，可能造成内存增长 |

---

### 1. 崩溃安全模式的计数被提前清零（中高）

**位置**：`app/src/main/java/com/haifeng/motionhub/core/hook/FeatureManager.kt`

- 第 103 行：`HookEnv.postDelayed(15_000) { markBootOk() }`
- 第 140-145 行：`markBootOk()` 将 `failed_boots` 清零
- 第 196-201 行：`onLauncherResumed` 首次触发时立刻调用 `markBootOk()`

**问题**：设计意图是“连续多次启动后很快退出，判定为模块导致闪退”，因此用 15 秒延时确认启动稳定后再清零计数。但 `HomeActivity` 首次 resume 时第 201 行立即清零，相当于刚进首页就认为启动成功。

**失败场景**：某个 hook（例如首页加载后的自动续火逻辑）在进入首页几秒内导致快手闪退。由于 `failed_boots` 已被清零，下次启动不会进入崩溃安全模式，用户会陷入反复闪退且功能未停用的循环。

**修复建议**：删除第 201 行的立即 `markBootOk()` 调用，只保留 15 秒延时调用；或者在延时回调里再检查进程是否仍然健康，避免“刚进首页即崩溃”被漏判。

---

### 2. DexKit 扫描失败的项仍被标记为已扫描（中）

**位置**：`app/src/main/java/com/haifeng/motionhub/core/dexkit/DexFinder.kt:87-89`

```kotlin
runCatching { item.startFind(MethodFinder(key, bridge, scanning = true)) }
    .onFailure { HookEnv.log("scan $key failed", it) }
synchronized(scannedItems) { scannedItems += key }
```

**问题**：`startFind` 抛出异常时只记录日志，随后仍然把该 key 加入 `scannedItems` 并写入 `meta` 的 `scanned_items`。

**失败场景**：首次适配时某个查询临时失败（缓存写入异常、目标方法缺失等）。重启快手后 `isScanned(key)` 返回 `true`，`FeatureManager.load` 走缓存读取并抛出 `DexNotScannedException`，功能显示“加载失败：混淆目标未查找”。同时因为已经被标记为已扫描，`needsScan()` 返回 `false`，不会自动重扫，只能由用户手动点击“重新查找 DexKit 方法”。

**修复建议**：只在 `runCatching` 成功时把 key 加入 `scannedItems`；失败项不写入 `scanned_items`，让下次启动自动重试。必要时记录失败原因，方便在设置页提示。

---

### 3. 悬浮窗 Toast 的移除方式会泄漏窗口（中）

**位置**：`app/src/main/java/com/haifeng/motionhub/ui/ToastManager.kt:153-159`

```kotlin
private fun removeCurrent() {
    val view = current ?: return
    current = null
    runCatching { (view.parent as? ViewGroup)?.removeView(view) }
    val wm = windowManager
    windowManager = null
    if (wm != null) runCatching { wm.removeView(view) }
}
```

**问题**：`attachOverlay` 使用 `WindowManager.addView` 添加悬浮窗。此时 `view.parent` 是内部 `ViewRootImpl`，直接调用 `parent.removeView(view)` 不会按 WindowManager 的流程注销窗口；随后 `wm.removeView(view)` 可能因为视图已脱离而抛异常并被 `runCatching` 吞掉，最终残留一个透明悬浮窗。

**失败场景**：快手在后台、没有可用 Activity 窗口，但已授予悬浮窗权限时展示“续火完成”等 Toast；自动消失时窗口未真正移除，多次触发后累积残留 Window，严重时导致 WindowManager 异常或触摸/焦点异常。

**修复建议**：区分视图挂载方式。若 `windowManager != null`，只调用 `wm.removeView(view)`；否则才通过 `view.parent` 移除。也可以单独记录“当前 Toast 的挂载类型”。

---

### 4. `SimpleDateFormat` 多线程并发使用（中低）

**位置**：`app/src/main/java/com/haifeng/motionhub/core/log/MotionLog.kt:22-24,43,62`

- 第 22-24 行：`timeFmt`、`dayFmt`、`fullFmt` 为全局共享的 `SimpleDateFormat`
- 第 43 行：`write()` 中在进入 `synchronized(lock)` 之前调用 `timeFmt.format(Date())`
- 第 62 行：`featureError()` 中同样在锁外调用 `fullFmt.format(Date())`

**问题**：`SimpleDateFormat` 不是线程安全的。日志会从主线程、自动续火后台线程、下载线程池以及多个 hook 回调线程同时写入，格式化阶段没有加锁，并发时可能输出错乱的日期字符串，甚至抛出 `ArrayIndexOutOfBoundsException` 等内部异常导致调用方日志丢失。

**失败场景**：自动续火执行过程中下载或消息回调同时打日志，出现乱码时间戳，或某条日志写入直接失败（外层被 `runCatching` 吞掉，排查问题更困难）。

**修复建议**：项目 `minSdk = 27`，可直接使用 `java.time.format.DateTimeFormatter`（线程安全）配合 `ZonedDateTime`/`LocalDateTime`；或使用 `ThreadLocal<SimpleDateFormat>` 为每个线程单独创建实例。

---

### 5. 群火花状态回退到了无关的群（中低）

**位置**：`app/src/main/java/com/haifeng/motionhub/core/hook/item/spark/AutoSparkItem.kt:709-721`（关键在 716-718 行）

```kotlin
val groupItem = customList.firstOrNull { item ->
    item != null && (prop(item, "groupId") as? String) == groupId
} ?: customList.firstOrNull { it != null }
```

**问题**：服务端返回的 `customItemList` 中没有匹配当前 `groupId` 的项时，代码直接取列表第一个非空项作为该群的数据。

**失败场景**：用户选择续火多个群，接口只返回了其中部分群。若当前查询的群不在返回里，恰巧第一个返回的群已经点亮，`checkGroupLit` 会返回 `true`，导致当前群被误判为“已点亮”而跳过续火，并且由于没有记为失败，当天任务还会被标记为全部完成，不会再重试。

**修复建议**：按 `groupId` 匹配不到时直接返回 `false`（或者返回“未知状态”让上层计入失败并重试），不要用 `customList.firstOrNull()` 兜底。

---

### 6. 防撤回缓存键在会话信息缺失时可能串会话（低）

**位置**：`app/src/main/java/com/haifeng/motionhub/core/hook/item/chat/PreventRecallItem.kt:379-391`

```kotlin
val target = (value(message, "getTarget") as? String)
    ?: (value(message, "i") as? String) ?: ""
val targetType = (value(message, "getTargetType") as? Int)
    ?: (value(message, "k") as? Int) ?: -1
...
if (seq > 0) keys.add("$target#$targetType#s$seq")
```

**问题**：当 `getTarget`/`getTargetType`（含混淆别名 `i`/`k`）都取不到值时，key 退化为空 target 和 `-1`，只由 `seq` 区分。不同会话中相同服务端 seq 的消息会落到同一个缓存 key 上。

**失败场景**：快手版本更新导致目标字段/方法名变化或反射失败时，A 会话缓存了 `seq=123` 的消息，B 会话收到 `seq=123` 的撤回消息，`OriginalMessageCache.find` 可能命中 A 会话的消息，界面恢复出错误内容。

**修复建议**：target 或 targetType 缺失时不要写入缓存/标记；如果确实需要缓存，将发送者、客户端消息 id 等可用字段加入 key，避免退化成仅按 seq 索引。

---

### 7. 缩略图缓存无上限（低）

**位置**：`app/src/main/java/com/haifeng/motionhub/ui/ImageSaveDialog.kt:377-398`

```kotlin
private val cache = ConcurrentHashMap<String, ImageBitmap>()
```

**问题**：`ImageThumbLoader` 使用无上限的 `ConcurrentHashMap` 缓存缩略图（最长边 360px，一张 ARGB_8888 约 0.5MB），缓存生命周期与宿主进程一致，从未清理。

**失败场景**：用户多次打开图集/单图作品的分享面板，浏览大量不同图片后，缩略图持续驻留内存，可能导致宿主进程内存占用升高甚至 OOM。

**修复建议**：改为按条目数或字节数限制的 `LruCache`（例如 32～64 张），或在图片保存弹窗关闭时调用 `ImageThumbLoader.clear()`。

---

## 补充建议

- 自动续火中 `checkFriendsLit` 在响应缺少 `userInfoList` 时返回空 map（`AutoSparkItem.kt:526`），`execute` 里对 map 中不存在的好友会按“未点亮”直接发送表情（`AutoSparkItem.kt:276-290`）。建议把“请求失败/字段缺失”和“明确未点亮”区分开，避免异常响应导致误发。
- 项目目前没有自动化测试，且大量混淆类名和方法名硬编码在业务代码里；建议至少把版本相关的类名/方法名集中到适配层，并为纯逻辑（配置编解码、URL 解析、缓存键生成等）补充单元测试。
- 多处使用 `runCatching` 吞掉异常，建议对扫描、共享存储、媒体解析等关键路径区分可降级失败与必须记录/上报的失败，降低排障成本。
