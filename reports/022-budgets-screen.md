# 任务 022 实现报告：预算画面（Budgets）

## 改动的文件
- `app/src/main/java/com/itskxi/money/ui/budgets/BudgetBar.kt`（新建）：实现 `BudgetBar(progress, modifier)` 及包内共用的 `budgetRemainingText` 和 `@Preview`。
- `app/src/main/java/com/itskxi/money/ui/budgets/BudgetEditSheet.kt`（新建）：实现 `BudgetEditSheet` 与可单独截图的 `BudgetEditContent` 及新增/编辑 `@Preview`。
- `app/src/main/java/com/itskxi/money/ui/budgets/BudgetsScreen.kt`（替换）：保留 `BudgetsScreen(state, actions, modifier)` 签名，实现顶栏、加载态、空状态、总预算卡、分类预算卡、提醒开关卡与底部弹窗接入，附 `@Preview`。
- `app/src/main/java/com/itskxi/money/ui/budgets/BudgetStatsCard.kt`（替换）：保留 `BudgetStatsCard(budget, hideAmounts, onOpen, modifier)` 签名，实现统计页窄预算卡及 `@Preview`。
- `app/src/main/res/values/strings_budgets.xml`（追加）：追加 18 条 `budgets_` 前缀字符串，原有条目未动。
- `app/src/test/java/com/itskxi/money/ui/budgets/BudgetsScreenshotTest.kt`（新建）：6 个 Roborazzi 截图测试（`budgets-list`、`budgets-empty`、`budgets-hidden`、`budgets-new`、`budgets-edit`、`budgets-stats-card`），均使用 `domain.budgetProgress(...)` 生成虚构数据。

未改动上述列表之外的任何文件，未修改版本配置或新增依赖，未执行任何命令行工具。

## 假设与取舍
1. **进度条高度与虚线对齐**：`BudgetBar` 的 `Canvas` 总高设为 `14.dp`（进度条本身 `8.dp` 居中，上下各留 `3.dp` 给按进度虚线），这样虚线上下各超出进度条 `3.dp` 且不会被裁剪、也不会压到邻近文字。总预算卡与分类预算行都采用 `16.dp` 水平内边距，并让 `BudgetBar` 铺满行宽，使同一页里所有预算的按进度虚线在同一条竖线上对齐，视觉更整洁。
2. **超支文字与进度条配色**：严格只使用蓝色系令牌；超支（`BudgetStatus.Over`）时，进度条填充与 `RM xx.xx over` 文字统一用 `accentPressed`（`#3C5A89`），正常状态文字用 `inkPrimary`，不出现任何红色。
3. **金额隐藏（`hideAmounts`）**：所有金额统一经 `formatMoney(..., hide = hideAmounts)` 输出，隐藏态下显示 `**** left` / `**** over` / `**** of ****` / `**** a day`；新增弹窗中 `hideAmounts` 为 true 时不显示最近 3 个月平均提示行。
4. **编辑态的 3 个月平均提示**：`BudgetUi` 不含 `averageSen`，且 `budgetChoices` 已排除已设预算的对象，因此 `Last 3 months: ... a month` 仅在新增模式（且 `averageSen > 0`、`!hideAmounts`）下显示。
5. **编辑态的对象展示**：按“修改时只显示名称，不能换”的要求，编辑弹窗标题下方仅用次级文字显示 `All spending` 或分类名，不加多余图标或装饰。
6. **统计页预算卡圆角**：`BudgetStatsCard` 采用与其他卡片一致的 `MoneyRadius.Card`（18dp）、`bgSurface` 底色、`1.dp` `borderHairline` 边框和 `1.dp` 轻阴影；如统计页其他内容卡片使用的是 `MoneyRadius.Tile`（14dp），审查时可顺手统一。

## 需要 Claude 留意的风险点
1. **未编译验证**：遵循规则未运行 Gradle，建议先跑编译与 `recordRoborazziDebug`，核对 `budgets-list`、`budgets-empty`、`budgets-hidden`、`budgets-new`、`budgets-edit`、`budgets-stats-card` 6 张截图的排版间距与虚线视觉效果。
2. **`BudgetBar` 虚线节奏**：在 `14.dp` 高度内用 `StrokeCap.Round` 配合 `dash = 2.dp, gap = 3.25.dp`（1.5dp 线宽）画出 3 段圆头虚线；在不同 DPI 上如果显得偏粗或偏密，可微调 dash/gap 或改为 `StrokeCap.Butt`。
3. **新增弹窗切换芯片时的输入值**：用户在新增弹窗中切换目标芯片时，保留已输入的金额文字不清空，仅更新下方的 3 个月平均提示；点击提示后会覆盖填入输入框。
4. **统计页单卡截图布局**：`budgets-stats-card` 测试中把 `BudgetStatsCard` 放在 `bgCanvas` + `16.dp` 内边距的 `Box` 中渲染，方便查看卡片阴影和边框在统计页底色上的实际表现。
