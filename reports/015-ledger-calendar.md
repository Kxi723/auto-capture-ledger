# 任务 015 报告：账本的下拉月历

## 改动的文件

1. **替换** `app/src/main/java/com/itskxi/money/ui/ledger/LedgerCalendar.kt`
   - 保留 `LedgerCalendar` 与 `LedgerCalendarHandle` 原有签名，并将传入的 `modifier` 放在最外层容器的第一个位置。
   - 实现 `LedgerCalendar`：外层留白（上 2dp、下 8dp，随 `calendarReveal()` 一起计入高度和裁切）、`bgSurface` + 1dp `borderHairline` + `MoneyRadius.Tile` 卡片、`Sun`–`Sat` 星期行、普通 `Column` + `Row` 的 7 列日历网格（格高 `MoneySize.CalendarCell` 58dp、间距 3dp、圆角 11dp，前后用空格补齐整行）、日期与紧凑金额对齐、热力色与高热力 `onAccent` 文字、今天 / 选中边框（同时命中时以选中为准）、右上角 6.5dp `pendingAccent` 待确认圆点（带 1.5dp `bgSurface` 外圈）、底部热力图例及按当月是否有待确认动态显示的 `Pending` 图例。
   - 使用 `remember(calendar, hideAmounts, resources)` 预计算网格分组、日期/金额文本、无障碍描述和 `hasAnyPending`，下拉拖动时只触发外层布局不触发重组。
   - 实现 `LedgerCalendarHandle`：18dp 高居中可点行（`indication = null` 无整行波纹）、30×3.5dp `borderStrong` 与 36×3.5dp `accent` 之间的 `MoneyMotion.FAST_MILLIS` 过渡动画、未展开且 `showHint` 时右侧显示 `Pull down for calendar`、以及 `Open calendar` / `Close calendar` 无障碍描述。
   - 为 `LedgerCalendar` 和 `LedgerCalendarHandle` 补充 KDoc 和 `@Preview`。
2. **修改** `app/src/main/java/com/itskxi/money/ui/ledger/LedgerHeader.kt`
   - 在 `LedgerHeader` 的 `calendar` 参数前新增 `selectedDay: LocalDate? = null`，仅用于驱动筛选芯片行中的日期芯片，其余布局和样式保持不变。
   - 在 `FilterChipRow` 中：`selectedDay != null` 时在 `All` 前展示 `DayFilterChip`（`EEE, d MMM` + 13dp `MoneyIcons.X`，样式同 `AccountFilterPill`，点击调用 `actions.onSelectDay(null)`，`contentDescription` 为 `Show the whole month`），并在 `selectedDay` 变为非空时通过 `LaunchedEffect(selectedDay)` 将芯片行平滑滚回最左侧（`scrollState.animateScrollTo(0)`）。
3. **修改** `app/src/main/java/com/itskxi/money/ui/ledger/LedgerScreen.kt`
   - 仅在调用 `LedgerHeader` 时新增一行 `selectedDay = state.selectedDay,`。
4. **修改** `app/src/main/res/values/strings.xml`
   - 仅在 `<!-- Ledger (task 010). -->` 段落末尾追加 17 条以 `ledger_cal_` 开头的英文文案。
5. **修改** `app/src/test/java/com/itskxi/money/ui/ledger/LedgerScreenshotTest.kt`
   - 保留原有 6 个截图测试，追加 4 个新截图测试：`ledger-calendar`、`ledger-calendar-hidden`、`ledger-day`、`ledger-calendar-hint`。
6. **新建** `reports/015-ledger-calendar.md`（本报告）。

## 假设与取舍

1. **卡片宽度与阴影**
   - 原型 CSS 的 `.cal-drawer` 使用了 `margin: 0 -8px` 来贴近屏幕边缘，但任务文档未要求负外边距；为与下方 `SummaryStrip` 在 `LedgerHeader` 的 12dp 水平内边距内对齐且避免被 `calendarReveal()` 的 `clipToBounds()` 裁切，日历卡片直接 `fillMaxWidth()` 与 `SummaryStrip` 同宽，并使用与 `SummaryStrip` 一致的 1dp 轻阴影。
2. **金额隐藏时的格子无障碍描述**
   - `hideAmounts = true` 时，格子 `contentDescription` 省略金额和消费说明（只念日期，有待确认时追加 `, pending`，例如 `20 December, pending`），避免读出金额或 `****`。
3. **日历格子的币种**
   - `LedgerCalendar` 固定签名未传入 `currency`，因此无障碍描述里的 `formatMoney(day.spentSen)` 使用默认 `"MYR"`。如果未来筛选到 SGD 账户时需要让朗读显示 `S$`，可在 `LedgerCalendarUi` 或 `LedgerCalendar` 参数中补充 `currency`（本任务未改动只读文件）。
4. **待确认圆点绘制方式**
   - 原型使用 `6.5px` 圆点加 `1.5px` 外扩 `box-shadow`（总直径 9.5px，内圆距离右上角 5px）。为避免 Compose `border` 向内挤压导致紫点过小，用 `Canvas` 绘制 9.5dp `bgSurface` 外圆 + 6.5dp `pendingAccent` 内圆，右上内边距 3.5dp，视觉尺寸和位置与原型一致。
5. **日期芯片与提示文字的字号令牌**
   - `DayFilterChip` 使用 `MoneyTheme.type.dayHeader`（11.5sp SemiBold，带等宽数字）与同行其他筛选芯片保持统一基线和高度（`AccountFilterPill` 原本是 12sp SemiBold）。
   - `LedgerCalendarHandle` 的提示文字和图例文字复用 `MoneyTheme.type.navLabel`（10.5sp），并直接使用 `colors.inkMuted`（未额外叠加透明度），与任务文档描述一致。
6. **语义合并保留子节点文字**
   - 日历格子与把手未在内部文字上加 `clearAndSetSemantics {}`，以便 UI 测试既可按 `contentDescription` 定位（如 `"Open calendar"`、`"20 December, spent RM 57.70, pending"`），也可按可见文字断言（如 `"Pull down for calendar"`）。如果希望 TalkBack 不重复朗读格子内的日期和缩写金额数字，可在内部 `Column` 上加 `clearAndSetSemantics {}`。

## 风险与需 Claude 留意的地方

1. **未执行编译与测试**
   - 按规则未运行 Gradle，需由 Claude 编译验证所有导入（特别是 `LocalResources.current` 在测试环境中的行为、`animateDpAsState` / `animateColorAsState`、`onNodeWithContentDescription`）并执行单元测试与 Roborazzi 截图。
2. **截图测试动画与热力检查**
   - `ledger-calendar` 与 `ledger-calendar-hidden` 通过 `onNodeWithContentDescription("Open calendar").performClick()` 展开日历并 `waitForIdle()`，请确认截图里日历已完全展开（`progress == 1f`）、小横条已过渡为 36dp `accent`，且 1–5 级热力、无支出日、今天（Dec 20）边框与待确认圆点（Dec 15 深色格和 Dec 20 浅色格）视觉清晰。
   - `LedgerScreen` 中 `DayStickyHeader` 仍使用 `LocalDate.now()`（本任务未改动该逻辑），在不同日期跑 `ledger-day` / `ledger-calendar` 截图时，列表吸顶日期标题会随系统日期在 `Today` 与 `Sun, 20 Dec` 之间变化（与原有 `ledger-month` 测试一致）。
3. **日历卡片左右轻阴影裁切**
   - `calendarReveal()` 外层带 `clipToBounds()`，1dp 轻阴影在卡片左右边缘可能被轻微裁切（上下因有 2dp/8dp 留白不受影响）；如截图审查觉得有痕迹，可去掉卡片的 `.shadow(...)` 只保留 `1.dp borderHairline`。
