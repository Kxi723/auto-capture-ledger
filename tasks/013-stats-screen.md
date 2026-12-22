# 任务 013：统计页（Stats）

## 背景
规格见 `docs/DESIGN.md` 第 1 至 4 节和第 8 节，样式参考定稿原型 `design/prototypes/i-blue.html`（统计页 CSS 约在第 383 至 425 行，绘制逻辑在 `renderStats()`，约第 2142 行）。

**数据和逻辑已经由 Claude 写好并测试过**。你只负责画面：读 `StatsUiState`，调用 `StatsActions` 里的回调。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰。
- 只用蓝色系设计令牌。界面只有英文，不用 emoji。
- 同一个信息不要重复出现两次：原型在圆环旁边放了图例、下面又列一次排行。这次**只保留排行**，圆环居中。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/stats/StatsViewModel.kt` | `StatsUiState`：`loading`、`month`、`isCurrentMonth`、`summary`、`kind`、`totalSen`、`categories`、`selectedCategoryId`、`trend`、`accounts`、`balanceAccountId`、`balance`、`hideAmounts` |
| `ui/stats/StatsModel.kt` | `StatsMonthUi`、`StatsCategoryUi`、`StatsSubcategoryUi`、`StatsBalancePoint`、`StatsAccountUi`，以及 `percentText(share)`（所有百分比一律用它） |
| `ui/stats/StatsRoute.kt` | `StatsActions`：`onPreviousMonth`、`onNextMonth`、`onThisMonth`、`onSelectMonth(month)`、`onSetKind(kind)`、`onToggleCategory(id)`、`onSetBalanceAccount(id 或 null)` |
| `ui/Format.kt` | `formatMoney(sen, currency, hide, signed)`：所有金额一律用它，遵守 `state.hideAmounts` |
| `ui/icons/MoneyIcons.kt`、`ui/theme/*` | 图标（`MoneyIcons.byKey(iconKey)`）和设计令牌（圆环颜色用 `MoneyTheme.colors.chart`，按排名循环） |
| `ui/ledger/LedgerHeader.kt` | 只作参考：月份切换和汇总条要和账本页看起来一样（里面的函数是 private，请在自己的文件里另写） |

这些 API 不够用时，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`app/src/main/java/com/itskxi/money/ui/stats/StatsScreen.kt`（现在是临时占位）。**保留签名** `fun StatsScreen(state: StatsUiState, actions: StatsActions, modifier: Modifier = Modifier)`。
2. 新建（都放在 `ui/stats/` 下）：例如 `CategoryRing.kt`、`MonthBars.kt`、`BalanceLine.kt`。
3. 修改：`app/src/main/res/values/strings.xml`，只在 `<!-- Stats (task 013). -->` 段落里追加，名称以 `stats_` 开头。
4. 新建：`app/src/test/java/com/itskxi/money/ui/stats/StatsScreenshotTest.kt`。
5. 新建：`reports/013-stats-screen.md`。

---

## 画面（从上到下，用 `LazyColumn`，左右边距 16dp，`bgCanvas` 底）
顶部的月份切换固定，不随列表滚动。`state.loading` 时下面留空。

1. **月份切换**：和账本页一样，`‹  December 2026  ›` 居中，不是当月时点文字回到本月。
2. **汇总条**：`Spent` · `Income` · `Net`，和账本页一样。
3. **分类卡片**（`bgSurface` 底、1dp `borderHairline` 边框、圆角 `MoneyRadius.Card`、内边距 14dp）
   - 顶部一个两格切换：`Spending` | `Income`（选中为 `accent` 底 `onAccent` 字），调用 `onSetKind`。
   - **圆环**（`Canvas`，居中，约 168dp，线宽 18dp，选中的一段 22dp，段与段之间约 1.5° 空隙，从 12 点方向顺时针）。份额很小的段至少要看得见，但总和不能超过一圈。点圆环的一段调用 `onToggleCategory`（用角度判断点到哪一段，只有点在环上才算）。
   - **圆环中央**：没有选中时，小字 `Total spent` 或 `Total income`，下面是 `state.totalSen`；选中时是分类名（最多两行）、金额、百分比。
   - **排行**：每行是 30dp 圆形图标（`bgSubtle` 底、`accentInk`）、分类名、`percentText`、右侧金额，下面一条 5dp 的进度条（颜色和圆环对应的段相同，长度等于 `share`）。点一行调用 `onToggleCategory`。
   - **展开**：选中的那一行底色 `bgAccentSoft`，下面用 `AnimatedVisibility` 展开 `children`：缩进对齐分类名，每行是子分类名（`name` 为 null 时写 `General`）、`percentText`、金额，字号比上级小一点。`children` 为空时只高亮，不展开。
   - 没有数据（`categories` 为空）：圆环画成一圈 `bgSubtle`，下面居中一行 `inkMuted` 小字 `No spending in December` 或 `No income in December`（月份英文名）。
4. **每月趋势卡片**：标题 `Last 6 months`（`trend` 的最后一个月不是本月时写 `6 months to Jun 2026` 的形式）。`trend` 每个月两根并排的柱：支出（`accent`）和收入（`accentTint` 类的浅色 `bgAccentTint`），高度按两者共同的最大值计算，图高约 110dp；下面是月份缩写（`Jul`）。`state.month` 那个月的缩写用 `accentInk` 加粗，其他用 `inkMuted`，其他月份的柱子不透明度约 0.55。标题右侧是小图例 `Spent`、`Income`。点一个月的整列调用 `onSelectMonth`。柱子上不要写数字。
5. **余额走势卡片**：标题 `Balance`，标题右侧是选择器（当前账户名或 `Total assets`，加 `ChevronDown`），点开 `DropdownMenu`：`Total assets` 和 `accounts` 里的每个账户，调用 `onSetBalanceAccount`。
   - 标题下是大一点的数字：平常是最后一点的余额；手指按住或横向拖动图时，改成手指位置那天的余额，并在旁边显示日期（`20 Dec 2026`），图上画一条细竖线和一个小圆点；松手恢复。横向拖动不能影响页面上下滚动。
   - 折线（`Canvas`，约 120dp 高，2dp `accent` 线，下面是 `accent` 到透明的淡渐变）。**余额按天是阶梯变化，直接用直线连接各点即可，不要用平滑曲线**（会画出不存在的数字）。纵轴按最小值到最大值缩放，上下留一点空间；全部相同时画在中间；有负数时画一条 `borderStrong` 的零线。下面只写第一天和最后一天的月份缩写（`Jul`、`Dec`）。
   - `balance` 为空时卡片内写 `No balance to show yet`；`hideAmounts` 时数字显示 `****`，折线照画。
6. **脚注**：居中 11sp `inkMuted`，`Transfers, balance adjustments and IOUs are not counted`。

## 通用要求
- 所有文字写进 `strings.xml`，日期用 `DateTimeFormatter` 加 `Locale.ENGLISH`。不用 emoji，没有写死的颜色。
- 画图时，路径和角度用 `remember(数据)` 或 `drawWithCache` 准备好，不要每帧重新计算。
- 可点击的地方至少 40dp 高；圆环和图表要有 `contentDescription`。
- 每个画面级 Composable 写 KDoc 和 `@Preview`（虚构数据）。
- 不新增依赖，不修改 Claude 的文件。

## 截图测试（`StatsScreenshotTest.kt`）
参考 `ui/accounts/AccountsScreenshotTest.kt`，直接用假的 `StatsUiState` 调用 `StatsScreen`（`@Config(qualifiers = "w384dp-h1300dp-xxhdpi")`，让整页都能看到）。虚构数据：7 个支出分类（其中一个份额不到 1%）、账户 `Savings` 和 `E-wallet`、6 个月趋势、约 180 天的余额。截：
1. `stats-month`：没有选中分类。
2. `stats-category`：选中第一个分类并展开子分类（其中一个 `name` 为 null）。
3. `stats-income`：`kind = INCOME`。
4. `stats-empty`：没有记录的月份，`balance` 为空。
5. `stats-hidden`：`hideAmounts = true`。

图片存到 `build/outputs/roborazzi/<名称>.png`。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 所有操作通过 `StatsActions` 回调。
3. 有 KDoc、`@Preview` 和截图测试。
4. 报告 `reports/013-stats-screen.md` 写明：改动的文件、取舍、不确定的地方。
