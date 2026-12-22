# 任务 020 报告：付款通知（Payment notifications）

## 改动的文件
1. 替换：[CaptureScreen.kt](app/src/main/java/com/itskxi/money/ui/capture/CaptureScreen.kt)
   - 实现付款通知主画面：顶栏（返回箭头、`Payment notifications` 标题、`captures` 非空时右侧 `Clear` 文字按钮及二次确认框）、权限状态卡（未开启 / 正在收集两种形态）、按日期分组的 `LazyColumn`（稳定 `key`，显示 `Today`、`Yesterday`、`Sat, 19 Dec` 与每条通知小卡片）、已开启且列表为空时的居中空状态，以及点击卡片弹出详情底部表单。
   - 保留了原签名 `fun CaptureScreen(state: CaptureUiState, actions: CaptureActions, modifier: Modifier = Modifier)`，附 KDoc 与三种状态的 `@Preview`。
2. 新建：[CaptureDetailSheet.kt](app/src/main/java/com/itskxi/money/ui/capture/CaptureDetailSheet.kt)
   - 实现 `CaptureDetailSheet`（`ModalBottomSheet`）与可独立截图的 `CaptureDetailContent`。
   - 包含 `app.label` 标题、完整时间（`d MMM yyyy, HH:mm`，`Locale.ENGLISH`）、`bgCanvas` 底圆角原文框、可编辑多行 `Sample to share` 输入框（`rememberSaveable(capture.id)` 预填 `capture.sample`，`minLines = 4`）、隐私提示小字、主按钮 `Copy sample`（空白时禁用、点击不关闭）和 `Delete` 文字按钮（`swipeDelete` 色，调用 `onDelete` 并关闭）。
   - `imePadding()` 放在 `verticalScroll(rememberScrollState())` 之前，确保软键盘弹出时可滚动到底部按钮。
3. 修改：[strings_capture.xml](app/src/main/res/values/strings_capture.xml)
   - 在已有 `capture_msg_copied` 后追加 19 条 `capture_` 前缀的英文界面文案。
4. 新建：[CaptureScreenshotTest.kt](app/src/test/java/com/itskxi/money/ui/capture/CaptureScreenshotTest.kt)
   - 参考 `IousScreenshotTest.kt`，新增 `capture-off`、`capture-empty`、`capture-list`、`capture-detail` 四张 Roborazzi 截图测试，样本数据全部虚构。

未触碰 `CaptureViewModel.kt`、`CaptureRoute.kt`、`CaptureRules.kt` 及其他只读文件，未修改依赖，未运行任何命令。

## 假设与取舍
- **可注入参考日期的内部入口（`CaptureScreenContent`）**：`CaptureUiState` 不包含 `today` 字段，为保持 `CaptureScreen` 的公开签名不变，同时让 `capture-list` 截图和 `@Preview` 稳定呈现 `Today`、`Yesterday`、`Sat, 19 Dec`，将主体拆为同包 `internal fun CaptureScreenContent(..., today: LocalDate)`，`CaptureScreen` 默认传入 `remember { LocalDate.now() }`。
- **权限关闭但仍有历史捕获时**：如果用户曾经开启并收集过通知、后来在系统设置中关闭权限，画面依然显示 `Clear`、未开启状态卡和已有的通知列表，方便用户查看、复制或删除旧记录；空状态文案 `Nothing yet. Pay as usual and check back.` 按任务要求仅在 `allowed == true && captures.isEmpty()` 时显示。
- **状态卡与列表的排版一致性**：`captures` 非空时把状态卡作为 `LazyColumn` 的第一个 item（`key = "status-card"`）随列表一起滚动；`captures` 为空时与 `LazyColumn` 使用相同的外边距（`horizontal = 16.dp, vertical = 12.dp`），三种状态切换时状态卡位置不跳动。
- **详情框边界处理**：当 `capture.title` 为空时，列表卡片和详情原文框均不渲染标题行，避免多余空隙；当 `sampleText` 仅剩空白字符（`isBlank()`）时禁用 `Copy sample` 按钮。
- **清空确认框保持极简**：确认框只放任务要求的标题 `Delete all captured notifications?` 与 `Delete` / `Cancel` 两个按钮，未额外增加说明文字。

## 风险与需 Claude 留意的地方
1. **未执行编译与截图**：按 `GEMINI.md` 规则未运行 Gradle / Roborazzi，需 Claude 编译验证并生成四张截图检查视觉效果。
2. **已开启状态卡的单行宽度**：在 `384dp` 宽度下，右侧 `Settings` 按钮与左侧 `Check` 图标 + `Collecting payment notifications` 同行排布，当前标题用 `14.sp` Bold 且未限制 `maxLines = 1`（以防用户放大系统字体时被截断）。请 Claude 在 `capture-empty.png` 和 `capture-list.png` 中确认该行在一倍字号下是否单行舒展、与说明文字（两行）比例协调。
3. **跨年日期显示**：按任务要求，非今天/昨天的日期小标题统一用 `EEE, d MMM`（如 `Sat, 19 Dec`）。由于通知最多保留 30 天，1 月初查看 12 月底通知时同格式依然清晰；如希望跨年时带年份，可在审查时调整 `DayHeaderFormatter`。
4. **`CaptureScreen` 跨午夜停留在前台**：`val today = remember { LocalDate.now() }` 沿用 `LedgerScreen` 的写法；若应用跨午夜保持在同一页面不重建，`Today`/`Yesterday` 标签不会自动刷新，属极低频场景，如有需要可由 ViewModel 提供 `today`。
