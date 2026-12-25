# 任务 024：分账（Split bill）和还钱（Paid back）弹窗

## 背景
从账本的支出明细点 `Split bill`，把一笔付款拆成「我的份」和「别人欠我的」；从收入明细点 `Someone paid me back`，选是谁还的。**数据和逻辑已经由 Claude 写好并测试过**，你只负责画面。规格见 `docs/DESIGN.md` 第 1 至 5 节。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰，同一个信息不要重复出现。
- 只用设计令牌的颜色。界面只有英文，不用 emoji。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/split/SplitViewModel.kt` | `SplitUiState`（`totalSen`、`rows`、`ownSen`、`people`、`wasSplit`、`problems`、`canSave`）、`SplitRowUi`、`SplitPersonUi` |
| `ui/split/SplitRoute.kt` | `SplitActions` |
| `domain/Split.kt` | `SplitProblem` |
| `domain/Iou.kt` | `PERSON_NAME_MAX`、`cleanPersonName` |
| `ui/ious/IouFormSheet.kt`、`ui/budgets/BudgetEditSheet.kt` | **样式参考**：表单、人名输入、芯片、按钮。里面的 private 函数请在自己的文件里另写 |

## 允许修改 / 创建的文件
1. 替换 `ui/split/SplitSheet.kt`，**保留签名** `fun SplitSheet(state: SplitUiState, hideAmounts: Boolean, actions: SplitActions)`。
2. 替换 `ui/split/PaidBackSheet.kt`，**保留签名** `fun PaidBackSheet(people: List<SplitPersonUi>, hideAmounts: Boolean, onPick: (personId: String?, name: String) -> Unit, onDismiss: () -> Unit)`。
3. 新建 `ui/split/PersonAdder.kt`（两个弹窗共用的选人部分）。
4. 修改 `app/src/main/res/values/strings_split.xml`，只追加，名称以 `split_` 开头。
5. 新建 `app/src/test/java/com/itskxi/money/ui/split/SplitScreenshotTest.kt`、`reports/024-split-sheets.md`。

---

## 画面

### A. 选人 `PersonAdder`
- 一行可横向滚动的芯片，来自 `people`，每个是名字，至少 40dp 高，胶囊形，`bgSubtle` 底。最前面是 `Plus` 图标加 `New` 的芯片，点了在下面展开一个名字输入框（自动取得焦点，最多 `PERSON_NAME_MAX` 字，`KeyboardCapitalization.Words`，键盘完成键等于按 `Add`），右边是 `Add` 按钮，`cleanPersonName` 不为 null 才可按，按了收起并清空。
- `people` 为空时直接展开输入框，不显示芯片行。

### B. `SplitSheet`（`ModalBottomSheet`，正文拆成可单独截图的 `SplitContent`；`loading` 时正文留空，保持约 320dp 高，避免弹窗跳动）
1. 标题 `Split bill`，右侧同一行是总额（`formatMoney`，tabular）。
2. 第一行固定是 `Me`：28dp 圆形首字母头像、`Me`、右边 `ownSen` 金额（`problems` 有 `TooMuch` 时显示 `RM 0.00`）。
3. `rows` 每人一行，至少 52dp 高：头像、名字、右边金额输入框（宽约 110dp，前缀 `RM`，右对齐，数字键盘）、最右 `X` 图标按钮移除（`onRemove`）。
   - 输入框没有焦点时显示 `amountSen`；`fixed == false` 时文字用 `inkMuted`，`fixed` 时用 `inkPrimary`。
   - 取得焦点时清成当前数值供修改；输入有效就调用 `onSetAmount(key, sen)`，清空就调用 `onSetAmount(key, null)`。用 `parseAmountSen` 转成分。正在输入时不要被状态更新打断光标。
   - `hideAmounts` 时输入框不可编辑并显示 `****`。
4. 任一行 `fixed` 时，行下面有文字按钮 `Split equally`（`onSplitEqually`）。
5. A 的选人部分。
6. 错误提示只有一种：`TooMuch` 且 `rows` 不为空时，小字 `The others pay more than the bill allows`（`inkSecondary`）。
7. 主按钮 `Save`，`canSave` 才可按。`wasSplit` 时下面有文字按钮 `Undo split`（`onUnsplit`，`inkSecondary`）。
8. `imePadding()` 放在 `verticalScroll` **之前**。关闭由 Route 处理，按 `Save` 时不要自己调用 `onDismiss`。

### C. `PaidBackSheet`（正文拆成 `PaidBackContent`）
1. 标题 `Who paid you back?`。
2. `people` 列表，每行至少 52dp：头像、名字，`balanceSen > 0` 时右边小字 `owes RM 20.00`。点一行调用 `onPick(id, name)`。欠钱的人排在前面（稳定排序）。
3. 最后一行 `Plus` 加 `Someone new`，点了展开名字输入框和 `Add`，按了调用 `onPick(null, name)`。`people` 为空时直接展开。
4. 列表很长时要能滚动。关闭由 Route 处理。

## 通用要求
- 可点击的地方至少 40dp 高，图标按钮要有 `contentDescription`，没有写死的颜色，不新增依赖。写 KDoc 和 `@Preview`（虚构数据）。

## 截图测试
参考 `ui/budgets/BudgetsScreenshotTest.kt`。截：`split-new`（没有人）、`split-equal`（两人平分）、`split-fixed`（一人固定金额，`wasSplit`）、`split-too-much`、`paid-back`、`paid-back-new`。图片存到 `build/outputs/roborazzi/<名称>.png`。

## 验收标准
1. 只改动了上面列出的文件；2. 所有操作通过回调；3. 有 KDoc、`@Preview`、截图测试；4. 报告写明改动的文件、取舍、不确定的地方。
