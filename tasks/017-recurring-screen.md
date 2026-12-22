# 任务 017：周期记账（Recurring entries）

## 背景
从 Me 页点 `Recurring entries` 进来，设定每月账单、生活费等会自动记账的规则。规格见 `docs/DESIGN.md` 第 1 至 4 节。**数据和逻辑已经由 Claude 写好并测试过**，你只负责画面：读 `RecurringUiState`，调用 `RecurringActions`。

**注意：另一个 Gemini 任务（016 币种）会同时进行。** 绝对不要改 `res/values/strings.xml`、`ui/add/`、`ui/accounts/`、`ui/ledger/`、`ui/me/`。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰，同一个信息不要重复出现。
- 只用蓝色系设计令牌。界面只有英文，不用 emoji。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/recurring/RecurringViewModel.kt` | `RecurringUiState`（`running`、`stopped`、`accounts`、`expenseCategories`、`incomeCategories`、`today`、`hideAmounts`）、`RecurringRuleUi`（`draft`、`categoryName`、`categoryIconKey`、`accountName`、`toAccountName`、`currency`、`nextOn`、`paused`） |
| `ui/recurring/RecurringRoute.kt` | `RecurringActions`：`onBack`、`onSave(ruleId 或 null, draft)`、`onSetPaused`、`onDelete`。系统返回键已处理 |
| `domain/Recurring.kt` | `RecurringDraft`、`problems()`、`RepeatUnit`、`REPEAT_EVERY_MAX`、`nextRepeat(...)` |
| `ui/ious/` | **样式参考**：`IouPeopleList.kt`（顶栏、列表卡片、折叠区、空状态）和 `IouFormSheet.kt`（表单、分段切换、选择行、键盘处理）。新画面要和它们看起来是同一套。里面的 private 函数请在自己的文件里另写 |
| `ui/add/EntryPickers.kt` | 直接复用 `AccountPickerSheet` |
| `ui/add/CategoryGrid.kt` | 直接复用 `CategoryGrid` 选分类 |
| `domain/AmountInput.kt`、`ui/Format.kt` | `parseAmountSen`、`amountInputText`、`formatMoney`（遵守 `hideAmounts`） |

这些 API 不够用时，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`ui/recurring/RecurringScreen.kt`（现在是占位）。**保留签名** `fun RecurringScreen(state: RecurringUiState, actions: RecurringActions, modifier: Modifier = Modifier)`。
2. 新建（放在 `ui/recurring/` 下）：例如 `RecurringFormSheet.kt`。
3. 修改：`app/src/main/res/values/strings_recurring.xml`，只追加，名称以 `recurring_` 开头。
4. 新建：`app/src/test/java/com/itskxi/money/ui/recurring/RecurringScreenshotTest.kt`、`reports/017-recurring-screen.md`。

---

## 画面

### A. 列表
- 顶栏：返回箭头、标题 `Recurring entries`、右侧 `Plus`（打开表单）。
- `running` 每条一张小卡片：
  - 左边 38dp 圆形图标（分类图标；转账用 `Transfer`）。
  - 中间第一行是标题：备注；没有备注时用分类名；转账没有备注时写 `Savings to E-wallet`。第二行小字：`Every month · 1 Jan`，也就是重复方式加下一次日期（和 `today` 不同年时加年份）。
  - 右边金额：支出 `−RM 800.00`，收入 `+RM 1,200.00`（`accentInk`），转账中性色、不带正负号。按 `currency` 显示。
- 重复方式的文字：`Every week`、`Every 2 weeks`、`Every month`、`Every 3 months`、`Every year`（用 `plurals`）。
- `stopped` 不为空时，最下面有 `Stopped (2)` 折叠区，默认收起。第二行小字写 `Paused` 或 `Ended`。
- 完全没有规则：居中 `No recurring entries yet`，小字 `Bills, rent or allowance can add themselves.`，按钮 `Add one`。
- 点卡片打开表单（编辑）。

### B. 表单（`ModalBottomSheet`，正文拆成可单独截图的 `RecurringFormContent`）
内容保存在本地 `rememberSaveable`，保存时组成 `RecurringDraft` 交给 `onSave`，然后关闭。
1. 标题 `New recurring entry` 或 `Edit recurring entry`。
2. 类型分段切换：`Expense | Income | Transfer`。切换时清掉分类。
3. 金额：前缀跟着所选账户的币种（`RM` 或 `S$`），`KeyboardType.Decimal`。
4. 分类行（转账不显示）：点了用第二层 `ModalBottomSheet` 显示 `CategoryGrid`，可选大类或子分类，按 `Done` 关闭。没选时写 `Choose a category`。
5. 账户行：支出、收入是 `Account`；转账是 `From` 和 `To` 两行，互相排除对方。新增时默认第一个账户。编辑的账户已封存时，仍保留并显示原来的名字。
6. 重复：一行 `Every`，右边是减号、数字、加号（1 至 `REPEAT_EVERY_MAX`，按钮至少 40dp），下面分段切换 `Weeks | Months | Years`。
7. 开始日期行 `Starts`（默认 `today`）：用 Material 3 `DatePickerDialog`，**可以选过去和未来的日期**。
8. 结束日期行 `Ends`：默认 `Never`，可选日期，也可以清除回 `Never`。
9. 备注：单行，最多 60 字，标签 `Note`。
10. 开关 `Ask me to confirm`，小字 `Adds it as pending, for bills that change.`
11. 小字预览（`problems()` 为空时）：`Next: 25 Dec 2026`，用 `nextRepeat(startOn, unit, every, endOn, today)`；为 null 时写 `No dates left`。
12. 主按钮 `Save`，`problems()` 为空才可按。编辑时下面有两个文字按钮：`Pause` 或 `Resume`（已经结束的规则不显示）和 `Delete`（`swipeDelete` 色，直接调用 `onDelete`，有 Undo）。按了都关闭表单。
13. 键盘弹出时，`Save` 要能滚动到：`imePadding()` 放在 `verticalScroll` **之前**。

## 通用要求
- 所有文字写进 `strings_recurring.xml`，日期用 `DateTimeFormatter` 加 `Locale.ENGLISH`。没有写死的颜色。
- `DatePicker` 的毫秒值按 UTC 换算成 `LocalDate`，不要差一天。
- 可点击的地方至少 40dp 高，图标按钮要有 `contentDescription`；列表用 `LazyColumn` 加稳定的 `key`。
- 画面级 Composable 写 KDoc 和 `@Preview`（虚构数据）。不新增依赖。

## 截图测试
参考 `ui/ious/IousScreenshotTest.kt`，虚构数据（`Rent`、`Phone bill`、`Allowance`、每月存钱转账）。截：`recurring-list`、`recurring-empty`、`recurring-hidden`、`recurring-form-new`、`recurring-form-edit`、`recurring-form-transfer`。图片存到 `build/outputs/roborazzi/<名称>.png`。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 所有操作通过 `RecurringActions` 回调。
3. 有 KDoc、`@Preview` 和截图测试。
4. 报告写明：改动的文件、取舍、不确定的地方。
