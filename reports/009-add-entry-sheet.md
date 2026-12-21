# 任务 009 报告：记一笔（＋ 弹出的全屏表单）

## 改动的文件

### 新建
- `app/src/main/java/com/itskxi/money/ui/add/AmountKeypadPad.kt`：底部固定 4×4 自绘数字键盘（`7–9 / ⌫`、`4–6 / +`、`1–3 / Save`、`. / 0 / C / Save`），支持按键缩放 0.95 反馈、长按 `⌫` 清空、`canSave == false` 时拦截保存并通知外层提示缺失项，以及无账户时的禁用态。
- `app/src/main/java/com/itskxi/money/ui/add/CategoryGrid.kt`：4 列一级分类网格（22dp 图标 + 11sp 单行省略名称）与选中一级分类后展开的横向子分类芯片行。
- `app/src/main/java/com/itskxi/money/ui/add/TransferPanel.kt`：转账页签的 `From · Swap · To` 账户卡片（交换图标每次点击旋转 180°）和常用转账快捷芯片行（格式 `<from> to <to> RM 50.00`）。
- `app/src/main/java/com/itskxi/money/ui/add/EntryPickers.kt`：账户选择 `ModalBottomSheet`、两步式日期时间选择器（`DatePickerDialog` → 24 小时制 `TimePicker` 对话框）、转账手续费输入弹窗，以及时间药丸的英文格式化函数 `entryDateTimeLabel`。
- `app/src/test/java/com/itskxi/money/ui/add/AddEntryScreenshotTest.kt`：覆盖 `add-empty`、`add-expense`、`add-income`、`add-transfer`、`add-no-accounts` 五个状态的 Roborazzi 截图测试。
- `reports/009-add-entry-sheet.md`：本报告。

### 修改
- `app/src/main/java/com/itskxi/money/ui/add/AddEntryScreen.kt`：替换临时占位为完整全屏表单，保留原有函数签名 `fun AddEntryScreen(state: AddEntryUiState, actions: AddEntryActions, modifier: Modifier = Modifier)`。
- `app/src/main/res/values/strings.xml`：仅在 `<!-- Add entry (task 009). -->` 段落追加本任务所需的英文文案，未改动其他段落。

Claude 负责的所有文件（`AddEntryViewModel.kt`、`AddEntryRoute.kt`、`AmountKeypad.kt`、`AmountInput.kt`、`Format.kt`、`MoneyIcons.kt`、`MoneyApp.kt`、`ui/theme/*`、`gradle/libs.versions.toml` 等）均未修改。

---

## 实现细节与取舍

1. **严格去除本期不做项与冗余元素**
   - 未绘制 `Scan receipt`、`Hold to talk` 和 `MYR ⇄ SGD`。
   - 顶栏右侧用与关闭按钮等宽的 `48dp` 占位保持三段页签居中，编辑模式下也不加额外标题。
   - 遵循账户页定下的“能少一行就少一行”原则：在转账页签中，账户药丸隐藏，手续费药丸（`Add fee` / `Fee RM 0.50`）直接与时间药丸并排放在同一 `MetaRow`（`FlowRow`）中，不额外占一整行。

2. **键盘布局对齐**
   - 键盘采用外层 4 等宽列（每列 `Modifier.weight(1f)`，列间距 `7dp`）的 `Row`，第 4 列的 `Save` 高度为 `44dp × 2 + 7dp = 95dp`。这样可以保证 `Save` 与上方的 `⌫`、`+` 严格同宽对齐，避免用 `weight(3f) / weight(1f)` 嵌套时因间距分配导致的宽度偏差。

3. **不可保存时的校验提示**
   - 当 `state.canSave` 为 `false` 且有可用账户时，点击变灰的 `Save` 不会调用 `actions.onSave`，而是在金额卡片正下方显示一行 `inkSecondary` 12sp 提示。
   - 优先级按任务文档顺序取第一个缺失项：`AmountMissing` → `CategoryMissing` → `AccountMissing` → `ToAccountMissing` → `SameAccount`。一旦 `state.type` 或 `state.problems` 变化，提示自动清除，避免页面残留干扰文字。

4. **无账户状态**
   - `state.loading == true` 时只画顶栏和空白，防止闪出空状态。
   - `!state.loading && state.accounts.isEmpty()` 时，中间区域居中显示 `Add an account on the Accounts tab first.`，底部键盘和 `Save` 全部禁用（不可点击、文字变灰）。

5. **常用转账芯片文案**
   - `MoneyIcons` 中没有单独的右箭头图标，按任务要求使用文字 `to`（`%1$s to %2$s %3$s`，例如 `Savings to E-wallet RM 50.00`），与 `TransferShortcutUi` 的 KDoc 一致，无 emoji 或特殊符号。

---

## 风险与需 Claude 重点留意的地方

1. **滑入与滑出动画（重点）**
   - `AddEntryScreen` 内部使用 `MutableTransitionState` + `AnimatedVisibility` + `slideInVertically` / `slideOutVertically`（`MoneyMotion.MEDIUM_MILLIS`、`MoneyMotion.Standard`）：
     - 在 `@Preview`（`LocalInspectionMode.current == true`）下直接以可见状态初始化，避免静态预览停在屏外首帧。
     - 运行时和 Roborazzi 测试中首次组合从底部滑入；点击左上角关闭按钮时先播放滑出动画，动画结束后再回调 `actions.onClose()`。
   - **注意**：因为不能改动 `AddEntryRoute.kt` 和 `MoneyApp.kt`，系统返回手势（`BackHandler`）和保存成功事件（`AddEntryEvent.Saved`）会直接触发 `MoneyApp` 中的 `addSession = null`，组件会立即卸载而跳过 `AddEntryScreen` 内部的滑出动画。如果希望所有关闭路径（点 X、系统返回、保存后关闭）都有统一的滑出动画，建议 Claude 后续在 `MoneyApp.kt` 层用 `AnimatedVisibility` 包裹 `AddEntryRoute`。
   - Roborazzi 截图测试中已在 `captureRoboImage` 前调用 `compose.waitForIdle()`，请验证主时钟是否将 `MutableTransitionState` 推进到动画结束（完整显示在屏幕内）。

2. **日期时间选择器（重点）**
   - Material 3 `DatePicker` 以 UTC 零点毫秒传递所选日期。为遵守“不写时区代码”的规则，代码使用 `LocalDate.toEpochDay() * 86_400_000L` 与 `Math.floorDiv(millis, 86_400_000L)` 做日期往返转换，并通过 `SelectableDates` 屏蔽今天之后的日期和年份（允许选择今天的任意时间）。
   - 第二步使用标准 `AlertDialog` 包裹 Material 3 `TimePicker(is24Hour = true)`。请在实际编译和真机（384dp 宽度）上核对 `TimePicker` 在 `AlertDialog` 内的宽度和边距是否充裕，以及 `DatePickerDialog` 在 Compose BOM `2026.09.00` 中的默认主题色是否与 Dusty Blue 协调。

3. **系统输入法（IME）弹出时的布局（重点）**
   - 写备注唤起系统输入法时，如果底部同时保留约 214dp 的自绘数字键盘，再叠加上约 300dp 的系统软键盘，中间可滚动区域会被严重挤压。
   - 因此当前做法是：外层 `Column` 挂 `imePadding()`，同时通过 `WindowInsets.ime.getBottom(density) > 0` 判断系统键盘是否弹出；系统键盘弹出时临时隐藏自绘数字键盘，让备注输入框紧贴系统输入法上方，按输入法 `Done`（或点击页签/分类/药丸）清除焦点后自动恢复自绘数字键盘。
   - 请在真机上确认 `WindowInsets.ime` 切换时画面过渡是否顺手；如果项目主人更希望输入法弹出时保留数字键盘或加平滑高度过渡，可以微调 `imeVisible` 分支。

4. **编译与 OptIn 注解检查**
   - 按规则未执行任何 Gradle 命令，以下两点请编译时重点核对：
     - `AmountKeypadPad.kt` 中 `combinedClickable` 使用了 `@OptIn(ExperimentalFoundationApi::class)`，`AddEntryScreen.kt` 中 `FlowRow` 使用了 `@OptIn(ExperimentalLayoutApi::class)`（沿用 `AccountEditorSheet.kt` 的写法）。
     - `AddEntryScreenshotTest.kt` 使用 `LocalDateTime.of(LocalDate.now(), LocalTime.of(13, 7))` 来稳定呈现 `Today 13:07`，以及固定过去日期 `2026-12-19 13:07` 来稳定呈现 `Sat, 19 Dec 13:07`（前提是测试运行日期不在 2026-12-19 或 2026-12-20）。
