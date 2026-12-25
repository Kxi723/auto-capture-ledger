# 任务 022：预算（Budgets）

## 背景
每月预算：一个总预算（All spending），加上任意大类各一个。规格见 `docs/DESIGN.md` 第 1 至 4 节和第 8 节。**数据和逻辑已经由 Claude 写好并测试过**，你只负责画面。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰，同一个信息不要重复出现。
- 只用蓝色系设计令牌，超支也不用红色。界面只有英文，不用 emoji。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `domain/Budget.kt` | `BudgetProgress`（`limitSen`、`spentSen`、`expectedSen`、`perDaySen`、`leftSen`、`usedShare`、`expectedShare`、`status`）、`BudgetStatus`（`OnTrack`、`Ahead`、`Over`） |
| `ui/budgets/BudgetsModel.kt` | `MonthBudgets`（`total`、`categories`）、`BudgetUi`、`BudgetChoiceUi`（`averageSen` 是最近三个月平均） |
| `ui/budgets/BudgetsViewModel.kt` | `BudgetsUiState` |
| `ui/budgets/BudgetsRoute.kt` | `BudgetsActions`：`onBack`、`onSetBudget(categoryId 或 null, amountSen)`、`onRemoveBudget`、`onSetAlerts` |
| `ui/categories/`、`ui/recurring/` | **样式参考**：顶栏、卡片、表单、底部弹窗。里面的 private 函数请在自己的文件里另写 |

## 允许修改 / 创建的文件
1. 替换 `ui/budgets/BudgetsScreen.kt`，**保留签名** `fun BudgetsScreen(state: BudgetsUiState, actions: BudgetsActions, modifier: Modifier = Modifier)`。
2. 替换 `ui/budgets/BudgetStatsCard.kt`，**保留签名** `fun BudgetStatsCard(budget: BudgetUi, hideAmounts: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier)`。
3. 新建 `ui/budgets/BudgetBar.kt`、`ui/budgets/BudgetEditSheet.kt`。
4. 修改 `app/src/main/res/values/strings_budgets.xml`，只追加，名称以 `budgets_` 开头。
5. 新建 `app/src/test/java/com/itskxi/money/ui/budgets/BudgetsScreenshotTest.kt`、`reports/022-budgets-screen.md`。

---

## 画面

### A. 进度条 `BudgetBar(progress, modifier)`
- 高 8dp 圆角，底色 `bgSubtle`，已用部分 `accent`，最多画满。`Over` 时用 `accentPressed`。
- 「按进度应花多少」：在 `expectedShare` 的位置画一条竖的虚线（`inkSecondary`，1.5dp 宽，上下各超出进度条 3dp）。用 `Canvas` 画。`expectedShare` 是 0 或 1 时不画。
- 进度条设 `progressBarRangeInfo` 语义。

### B. 预算页
- 顶栏：返回箭头、标题 `Budgets`、右侧 `Plus`（打开 C 新增，`choices` 为空时不显示）。
- 总预算卡片（`budgets.total` 不为空时）：小标题 `All spending`，大字 `leftSen` 金额加 `left`（超支时写 `RM 40.50 over`），`BudgetBar`，下面一行左边 `RM 1,240.50 of RM 2,000.00`，右边 `RM 63.29 a day`（`perDaySen` 为 null 时不写）。
- 分类预算放在一张大卡片里，行之间细线。每行：34dp 圆形图标、分类名、右边 `RM 180.00 left` 或 `RM 12.00 over`，下面是 `BudgetBar`，再下面小字 `RM 420.00 of RM 600.00`。
- 点总预算或任一行打开 C 修改。
- 最下面一张卡片是开关 `Budget alerts`，小字 `At 80% and when a budget is used up`。没有任何预算时不显示。
- 空状态（`total` 为空且 `categories` 为空）：居中一句 `Set a budget to see how your month is going.` 和主按钮 `Add budget`。
- 金额一律用 `formatMoney(..., hide = state.hideAmounts)`。

### C. 新增或修改（`ModalBottomSheet`，正文拆成可单独截图的 `BudgetEditContent`）
1. 标题 `New budget` 或 `Edit budget`。
2. 新增时先选对象：可横向滚动的芯片，来自 `choices`（`categoryId == null` 显示 `All spending`），默认选第一个。修改时只显示名称，不能换。
3. 金额输入框：前缀 `RM`，数字键盘，用 `parseAmountSen` 转成分。`averageSen > 0` 时下面有可点的小字 `Last 3 months: RM 420.00 a month`，点了填进输入框；`hideAmounts` 时不显示这一行。
4. 主按钮 `Save`，金额大于 0 才可按，按了关闭。
5. 修改时下面有文字按钮 `Remove budget`（`inkSecondary`），按了关闭。
6. `imePadding()` 放在 `verticalScroll` **之前**。

### D. 统计页的预算卡 `BudgetStatsCard`
- 一张和统计页其他卡片同样式的窄卡片，整张可点（`onOpen`）：第一行左 `Budget`，右 `RM 759.50 left` 或 `RM 40.50 over`；第二行 `BudgetBar`。没有其他内容。

## 通用要求
- 可点击的地方至少 40dp 高，图标按钮要有 `contentDescription`，没有写死的颜色，不新增依赖。
- 画面级 Composable 写 KDoc 和 `@Preview`（虚构数据）。

## 截图测试
参考 `ui/categories/CategoriesScreenshotTest.kt`。截：`budgets-list`（含一个 Ahead、一个 Over）、`budgets-empty`、`budgets-hidden`、`budgets-new`、`budgets-edit`、`budgets-stats-card`。图片存到 `build/outputs/roborazzi/<名称>.png`。用 `domain.budgetProgress(...)` 生成假数据。

## 验收标准
1. 只改动了上面列出的文件；2. 所有操作通过 `BudgetsActions`；3. 有 KDoc、`@Preview`、截图测试；4. 报告写明改动的文件、取舍、不确定的地方。
