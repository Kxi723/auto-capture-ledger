# 报告 013：统计页（Stats）

## 改动的文件
仅修改或创建了任务文件允许的范围（未改动任何 Claude 负责的文件，未执行任何命令）：

1. 替换：`app/src/main/java/com/itskxi/money/ui/stats/StatsScreen.kt`
   - 保留签名 `fun StatsScreen(state: StatsUiState, actions: StatsActions, modifier: Modifier = Modifier)`。
   - 顶部固定月份切换栏（视觉与 `LedgerHeader.kt` 一致，点击非当月标题调用 `actions.onThisMonth`），`state.loading` 时下方留空；加载完成后使用 `LazyColumn`（左右 16dp 边距、`bgCanvas` 底）依次呈现汇总条、分类卡片、6 个月趋势卡片、余额走势卡片和脚注。
2. 新建：`app/src/main/java/com/itskxi/money/ui/stats/CategoryRing.kt`
   - `CategoryBreakdownCard` 与 `CategoryRing`：顶部 `Spending` / `Income` 两格切换（40dp 触控高度）、居中 168dp 交互圆环（18dp / 选中 22dp，段间 1.5° 空隙，12 点方向顺时针）、圆环中央总计或选中分类信息、分类排行与 5dp 进度条，以及选中项的 `bgAccentSoft` 高亮与 `AnimatedVisibility` 子分类展开（`name == null` 显示 `General`）。
   - 圆环角度通过 `remember(categories)` 预计算，使用迭代下限保底算法保证极小份额（如 `<1%`）至少占 `3.5°` 且总弧长加空隙严格不超过 `360°`；圆环绘制使用 `drawWithCache` 缓存 `Stroke` 与矩形边界，避免每帧分配。
   - 触摸点击仅在圆环半径带（线宽 + 8dp 容差）内生效，按顺时针角度定位对应分类并调用 `onToggleCategory`。
3. 新建：`app/src/main/java/com/itskxi/money/ui/stats/MonthBars.kt`
   - `MonthlyTrendCard`：并排支出（`accent`）与收入（`bgAccentTint`）双柱图（高 110dp，按两者共同最大值缩放，柱上无数字），其他月份柱子不透明度 0.55，当前 `state.month` 标签使用 `accentInk` 加粗，整列可点击调用 `onSelectMonth`，右侧附 `Spent` / `Income` 小图例。
4. 新建：`app/src/main/java/com/itskxi/money/ui/stats/BalanceLine.kt`
   - `BalanceTrendCard`：顶部右侧账户选择胶囊 + `DropdownMenu`（`Total assets` + `accounts`），当前余额读数（拖动/按住时切换为对应日期余额并在旁显示 `d MMM yyyy`），120dp 高折线图（2dp `accent` 直线连接各日余额，下方 `accent` 到透明渐变，无平滑曲线；有负数时绘制 `borderStrong` 零线；底部仅显示首尾月份缩写）。
   - 归一化坐标用 `remember(balance)` 预计算，折线/渐变填充 `Path` 与 `Brush` 用 `drawWithCache` 缓存，拖动指示线通过 `scrubbedIndexProvider` 在 `onDrawBehind` 读取状态，拖动时不重建路径。
   - 手势处理使用 `awaitEachGesture`：超过触控阈值的竖向滑动直接让给外层 `LazyColumn`，横向拖动或按住超过 120ms 进入查数模式并消费事件，松手或取消时自动恢复。
5. 修改：`app/src/main/res/values/strings.xml`
   - 仅在 `<!-- Stats (task 013). -->` 段落追加 `stats_` 开头的英文文案与无障碍描述。
6. 新建：`app/src/test/java/com/itskxi/money/ui/stats/StatsScreenshotTest.kt`
   - 使用 `@Config(qualifiers = "w384dp-h1300dp-xxhdpi")` 和纯虚构数据覆盖全部 5 张截图：`stats-month`、`stats-category`、`stats-income`、`stats-empty`、`stats-hidden`。

## 假设与取舍
1. **趋势卡片标题判定（`Last 6 months` vs `6 months to Jun 2026`）**：
   - `StatsUiState` 中没有单独的 `currentMonth` 字段，但根据 `StatsModel.chartEnd(chosen, current)` 的规则：当且仅当 `trend.last().month` 等于本月时，满足 `isCurrentMonth || trend.last().month != state.month`（因为选近 6 个月内较早月份时 `trend.last().month` 仍停留在当月，不等于 `state.month`；只有超出近 6 个月或未来月份时 `trend.last().month == state.month` 且 `!isCurrentMonth`）。据此判定标题无需在 Composable 内调用 `YearMonth.now()`，保证截图测试结果确定。
2. **极小份额进度条与柱子可见性**：
   - 分类排行 5dp 进度条在 `share > 0f` 时保底最小宽度 `3.dp`（其余按 `share` 比例），避免 `<1%` 分类在进度条上完全看不见；柱状图非零柱子同样保底 `3.dp`，零值高度为 `0.dp`。
3. **单一账户余额币种**：
   - `StatsAccountUi` 目前只有 `id` 和 `name`，没有 `currency` 字段；因此 `BalanceTrendCard` 统一调用 `formatMoney(sen, hide = hideAmounts)`（默认 `RM`）。如果后续支持在余额走势中展示非 MYR 账户的原币种，需要给 `StatsAccountUi` 补充 `currency`。
4. **余额全负数时的零线位置**：
   - 当余额跨越正负时，零线按数值比例自然落在图内；若所有点均小于 0 且有波动，将纵轴上限扩展到 `0` 使 `borderStrong` 零线显示在顶部，清楚表达整体处于负余额；若所有点完全相同且为负数，折线画在竖向正中，零线画在顶部内边距处。
5. **截图测试的余额天数**：
   - 使用 2026-07-01 至 2026-12-20 共 173 天（约 180 天），与 6 个月趋势窗口（Jul–Dec 2026）及原型固定演示日期 2026-12-20 对齐。

## 风险与需 Claude 留意的点
1. **未编译验证**：遵循规则未运行 Gradle，需由 Claude 编译并运行 `StatsScreenshotTest` 检查截图效果与全部 5 张 PNG（尤其是 `h1300dp` 下展开子分类的 `stats-category` 是否整页完整容纳无裁切）。
2. **折线图横向拖动与 `LazyColumn` 滚动交互**：
   - `BalanceChartCanvas` 使用 `awaitEachGesture` + `AwaitPointerEventScope.withTimeoutOrNull(120L)` 区分按住查数、横向拖动与竖向滚动。建议在真机上试一下手指落在折线图上快速上下滑动页面、慢速横向拖动和原地按住不动的顺滑度，如有需要可微调 `HoldScrubTimeoutMs`（当前 120ms）。
3. **选中分类的进度条底色对比**：
   - 选中行背景是 `bgAccentSoft`（`#E3EBF5`），与 `bgSubtle`（`#EAEFF5`）非常接近；图标圆底严格按任务说明保留 `bgSubtle`，但进度条轨道在选中行改为 `bgSurface` 以保持可见对比。可在审查 `stats-category.png` 时确认视觉是否自然。
4. **`DropdownMenu` 的 `containerColor` 参数**：
   - `BalanceLine.kt` 使用了 Material 3 的 `DropdownMenu(..., containerColor = colors.bgSurface)`（Compose BOM `2026.09.00` 已支持）。
