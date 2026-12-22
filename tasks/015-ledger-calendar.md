# 任务 015：账本的下拉月历

## 背景
规格见 `docs/DESIGN.md` 第 1 至 5 节，样式参考定稿原型 `design/prototypes/i-blue.html`（CSS 第 177 至 228 行，绘制逻辑在 `renderPullCalendar()`，约第 1625 行）。**本文件和原型不同的地方，以本文件为准。**

**数据、下拉手势、展开收起动画已经由 Claude 写好并测试过**。你只负责把日历、小把手和日期芯片画好看。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰。
- 只用蓝色系设计令牌。界面只有英文，不用 emoji。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/ledger/LedgerCalendarModel.kt` | `LedgerCalendarUi`（`leadingBlanks`、`days`）、`LedgerCalendarDayUi`（`date`、`spentSen`、`heat` 0 至 5、`hasPending`、`isToday`）、`calendarAmountText(sen, hide)`（格子里的金额一律用它） |
| `ui/ledger/LedgerCalendarState.kt` | 手势和高度动画。**不要在日历里另外加拖动、滚动或高度动画** |
| `ui/ledger/LedgerScreen.kt` | 已经接好 `LedgerCalendar` 和 `LedgerCalendarHandle` |
| `ui/ledger/LedgerRoute.kt`、`LedgerViewModel.kt` | `LedgerActions.onSelectDay(day 或 null)`、`LedgerUiState.selectedDay` |
| `ui/theme/*`、`ui/icons/MoneyIcons.kt` | 热力颜色是 `MoneyTheme.colors.heat`（下标 = `heat - 1`） |

这些 API 不够用时，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`ui/ledger/LedgerCalendar.kt`（现在是临时占位）。**保留 `LedgerCalendar` 和 `LedgerCalendarHandle` 的签名**，并把传入的 `modifier` 用在最外层的第一个位置。
2. 修改：`ui/ledger/LedgerHeader.kt`，**只为加入日期芯片**（给 `LedgerHeader` 增加参数 `selectedDay: LocalDate? = null`，放在 `calendar` 参数之前），其他保持原样。
3. 修改：`ui/ledger/LedgerScreen.kt`，**只加一行** `selectedDay = state.selectedDay,` 传给 `LedgerHeader`。
4. 修改：`app/src/main/res/values/strings.xml`，只在 `<!-- Ledger (task 010). -->` 段落里追加，名称以 `ledger_cal_` 开头。
5. 修改：`app/src/test/java/com/itskxi/money/ui/ledger/LedgerScreenshotTest.kt`，追加截图；已有的测试保留。
6. 新建：`reports/015-ledger-calendar.md`。

---

## 画面

### A. `LedgerCalendar`
- 外层上下留白：上 2dp、下 8dp（留白也算在日历高度里）。卡片：`bgSurface` 底、1dp `borderHairline` 边框、圆角 `MoneyRadius.Tile`、内边距左右 4dp、上 8dp、下 10dp。
- 星期行：`Sun` 到 `Sat`，11.5sp SemiBold `inkMuted`，居中，下留 6dp。
- 7 列格子，间距 3dp，格高 58dp，圆角 11dp。第一行前面有 `leadingBlanks` 个空格，最后一行用空格补满。**不要用 LazyVerticalGrid**，用普通的 `Column` 加 `Row`。
- 每格：日期 15sp Bold，下面金额 12sp SemiBold（`calendarAmountText`，不透明度约 0.88，一行，不换行）。金额为空时日期仍与其他格子的日期对齐（保留那一行的高度）。
- 颜色：`heat` 0 没有底色；1 至 5 用 `colors.heat`；4 和 5 的文字用 `onAccent`，其他用 `inkPrimary`。
- 今天：1.5dp `accent` 边框。`selectedDay`：1.5dp `inkPrimary` 边框（同时是今天时，以选中为准）。
- `hasPending`：右上角 6.5dp 的 `pendingAccent` 小圆点，外圈 1.5dp `bgSurface`。
- 图例：左边 `Low`、5 个 11dp 小方块、`High`；右边只有当月有待确认记录时才显示小圆点加 `Pending`。10.5sp `inkMuted`。
- 点格子调用 `onSelectDay(date)`，点击波纹裁成圆角。每格有 `contentDescription`，例如 `20 December, spent RM 57.70, pending`（金额用 `formatMoney`，`hideAmounts` 时不念金额；没有支出时写 `no spending`），并设置 `selected` 语义。

### B. `LedgerCalendarHandle`
- 居中一行，整行可点（`onToggle`），高度约 18dp（这里不要求 40dp，因为整个顶部都能往下拉）。
- 小横条：收起时 30 × 3.5dp `borderStrong`，展开时 36 × 3.5dp `accent`，用 `MoneyMotion.FAST_MILLIS` 过渡。
- `showHint` 且没有展开时，横条右边写 `Pull down for calendar`，10.5sp `inkMuted`。
- `contentDescription`：`Open calendar` 或 `Close calendar`。点击不要有灰色波纹铺满整行（`indication = null`）。

### C. 日期芯片（`LedgerHeader` 的筛选芯片行）
- `selectedDay` 不为 null 时，在 `All` 前面加一个芯片：`Sun, 20 Dec` 加 13dp 的 `X` 图标，样式和 `AccountFilterPill` 一样（`bgAccentSoft` 底、`borderStrong` 边框、`accentInk` 字）。
- 点了调用 `actions.onSelectDay(null)`。`contentDescription`：`Show the whole month`。
- 芯片出现时，芯片行滚回最左边，确保看得见。

## 通用要求
- 所有文字写进 `strings.xml`，日期用 `DateTimeFormatter` 加 `Locale.ENGLISH`。没有写死的颜色。
- 日历在下拉时每一帧都会重新布局，但不应该重组：不要在日历里读取会随拖动变化的状态，格子的文字和颜色尽量提前算好。
- `LedgerCalendar` 和 `LedgerCalendarHandle` 都写 KDoc 和 `@Preview`（虚构数据）。不新增依赖。

## 截图测试（追加到 `LedgerScreenshotTest.kt`）
假数据用 `ledgerCalendar(month, rows, today)` 生成，`today` 固定为 2026-12-20；为了让热力有深浅，可以另外直接构造 `LedgerCalendarUi`。
1. `ledger-calendar`：用完整的 `LedgerScreen`，点小把手（按 `contentDescription` 找到并 `performClick`）展开后截图，五种热力颜色、今天、待确认都要看得到。
2. `ledger-calendar-hidden`：同上，`hideAmounts = true`。
3. `ledger-day`：选中 `2026-12-20`，日历收起，显示日期芯片，列表只有那一天。
4. `ledger-calendar-hint`：收起，`showCalendarHint = true`。

图片存到 `build/outputs/roborazzi/<名称>.png`。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 所有操作通过传入的回调。
3. 有 KDoc、`@Preview` 和截图测试。
4. 报告 `reports/015-ledger-calendar.md` 写明：改动的文件、取舍、不确定的地方。
