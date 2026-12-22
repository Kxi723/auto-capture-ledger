# 任务 017 报告：周期记账界面（Recurring entries）

## 改动的文件
1. 替换：[RecurringScreen.kt](file:///C:/Code/money-manager/app/src/main/java/com/itskxi/money/ui/recurring/RecurringScreen.kt)
   - 保留签名 `fun RecurringScreen(state: RecurringUiState, actions: RecurringActions, modifier: Modifier = Modifier)`。
   - 实现顶栏（返回箭头、`Recurring entries`、`Plus`）、加载态、空状态（`No recurring entries yet`、`Bills, rent or allowance can add themselves.`、`Add one`）、运行中规则列表（38dp 圆形图标、标题/分类或转账兜底、重复方式加下一次日期、按币种与类型着色的金额）、默认收起的 `Stopped (N)` 折叠区（显示 `Paused` 或 `Ended`），以及表单弹窗接线。
2. 新建：[RecurringFormSheet.kt](file:///C:/Code/money-manager/app/src/main/java/com/itskxi/money/ui/recurring/RecurringFormSheet.kt)
   - 实现 `RecurringFormSheet` 与可单独截图的 `RecurringFormContent`。
   - 包含类型分段切换（`Expense | Income | Transfer`，切换时清空分类）、跟随账户币种前缀（`RM` / `S$`）的金额输入、二级 `ModalBottomSheet` 分类选择器（复用 `CategoryGrid`，支持选大类/子分类并按 `Done` 关闭）、账户选择行（复用 `AccountPickerSheet`，转账模式下 `From` / `To` 互相排除并保留已封存账户名与币种）、重复步长步进器（`1..REPEAT_EVERY_MAX`）与周期分段切换（`Weeks | Months | Years`）、`Starts` / `Ends` 的 Material 3 `DatePickerDialog`（UTC 整天换算、`Ends` 支持一键清除回 `Never`）、单行 60 字备注、`Ask me to confirm` 开关、`nextRepeat` 预览、`Save` 与编辑态的 `Pause` / `Resume` / `Delete` 按钮。
   - `imePadding()` 置于 `verticalScroll` 之前，确保键盘弹出时可滚动到 `Save`。
3. 修改：[strings_recurring.xml](file:///C:/Code/money-manager/app/src/main/res/values/strings_recurring.xml)
   - 仅在原有 3 条字符串之后追加了 `recurring_` 开头的字符串与 3 组 `plurals`（`recurring_every_week`、`recurring_every_month`、`recurring_every_year`），未触碰 `res/values/strings.xml`。
4. 新建：[RecurringScreenshotTest.kt](file:///C:/Code/money-manager/app/src/test/java/com/itskxi/money/ui/recurring/RecurringScreenshotTest.kt)
   - 参照 `IousScreenshotTest.kt`，使用虚构数据覆盖 6 张截图：`recurring-list`、`recurring-empty`、`recurring-hidden`、`recurring-form-new`、`recurring-form-edit`、`recurring-form-transfer`。

未改动任何 Claude 已准备好的文件或任务范围之外的文件，未执行任何命令。

## 假设与取舍
1. **减号图标**：`MoneyIcons` 中没有 `Minus` 图标（按规则不手改 `MoneyIcons.kt`）。为了让步进器左右按钮视觉粗细一致，左右按钮均使用等重排版字符 `−`（`\u2212`）与 `+`（外层 40dp 按钮带 `contentDescription`，内层字符使用 `clearAndSetSemantics` 避免读屏重复朗读）。如果后续想改为矢量图标，可在 `MoneyIcons` 中补充 `Minus`。
2. **`Stopped` 状态判断与 `Pause / Resume` 显示**：结合 `RecurringRepository.setPaused` 的行为（暂停时保留 `nextOn`，结束时 `nextOn == null`），当 `nextOn == null` 时列表小字显示 `Ended`，否则显示 `Paused`；编辑表单中也仅在 `editing.nextOn != null` 时显示 `Pause` / `Resume` 按钮。已停止规则的金额采用 `inkMuted`、左侧圆形图标采用 `bgSubtle` / `inkSecondary`，与 `IouPeopleList` 中已结清项的视觉层级保持一致。
3. **切换到 Transfer 时的默认目标账户**：新建规则从 `Expense` / `Income` 切到 `Transfer` 时，若 `To` 尚未选择或恰好与 `From` 相同，会自动选第一个非 `From` 的活跃账户，减少一次点击；若只有一个账户则保持未选，由 `problems()` 禁用 `Save`。
4. **结束日期的 `DatePickerDialog`**：`Starts` 不限制可选日期（过去与未来皆可选）；`Ends` 将 `selectableDates` 限制为不早于 `startOn`（若 `endOn` 因修改 `startOn` 而早于 `startOn`，打开选择器时初始定位在 `startOn`），同时在 `Ends` 行右侧提供 40dp 的清除按钮（`MoneyIcons.X`），一键恢复为 `Never`。
5. **已封存分类与账户兜底**：编辑规则时，若原 `accountId`、`toAccountId` 或 `categoryId` 不在当前活跃列表内，仍保留原 ID、名称（以及原账户币种与分类图标），避免未修改该项就无法保存或丢失显示名称。
6. **`recurring-form-transfer` 截图数据**：使用已存在的月度储蓄转账规则（`Savings` → `E-wallet`，RM 300.00）渲染 `RecurringFormContent`，可完整展示 `Transfer` 选中态、`From` / `To` 两行、隐藏分类行以及 `Next:` 预览。

## 需要 Claude 留意的风险点
1. **未执行编译与截图录制**：按规则未运行 Gradle，请运行编译、单测和 `recordRoborazziDebug`，检查 `RecurringFormContent` 在 `w384dp-h832dp` 下是否有元素被裁切（特别是编辑态下 `Save` 与下方 `Pause` / `Delete` 行是否完整可见，以及顶部间距是否与 `IouFormContent` 一致）。
2. **`Stopped` 展开态与全部规则均已停止时的体验**：按任务要求 `Stopped (N)` 默认收起；若所有规则都在 `stopped`（`running` 为空），画面顶部会直接显示收起的 `Stopped (N)` 栏，用户点击即可展开。如需在 `running` 为空时默认展开（类似 `IouPeopleList`），可后续微调 `rememberSaveable`。
3. **日期选择器视觉核对**：Material 3 `DatePickerDialog` 直接使用 `MoneyTheme` 映射的 `colorScheme`（与 `EntryPickers.kt` 一致），真机上可顺手确认 Dusty Blue 配色下的选中圆圈和按钮对比度。
