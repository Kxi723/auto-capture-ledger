# 任务 014：借还款（IOUs）

## 背景
规格见 `docs/DESIGN.md` 第 1 至 4 节、第 7 节和 `docs/PLAN.md` 第 9 节，样式参考定稿原型 `design/prototypes/i-blue.html`（CSS 约在第 527 至 610 行，绘制逻辑在 `renderIouCompact()` 和 `renderIouSubpage()`，约第 2330 至 2420 行）。**本文件和原型不同的地方，以本文件为准。**

**数据和逻辑已经由 Claude 写好并测试过**。你只负责画面：读 `IousUiState`，调用 `IousActions` 里的回调。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰，同一个信息不要重复出现。
- 只用蓝色系设计令牌，不用红色和绿色表示欠款（删除类按钮的文字可用 `swipeDelete`）。界面只有英文，不用 emoji。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/ious/IousViewModel.kt` | `IousUiState`：`loading`、`totals`、`open`、`settled`、`selected`、`accounts`、`defaultAccountId`、`hideAmounts`、`people` |
| `ui/ious/IousModel.kt` | `IouPersonUi`（`name`、`initial`、`balanceSen`、`entries`、`lastEntry`）、`IouEntryUi`（`type`、`isOut`、`amountSen`、`accountName`、`note`、`isPending`） |
| `ui/ious/IousRoute.kt` | `IousActions`：`onBack`、`onOpenPerson`、`onSave(entryId 或 null, draft)`、`onDeleteEntry`、`onRename`、`onMerge(fromId, intoId)`、`onDeletePerson`。系统返回键已在这里处理 |
| `domain/Iou.kt` | `IouDraft`、`IouDraft.problems()`、`iouTypeOptions(balance)`、`settlingAmount(balance, type)`、`iouDelta(type, amount)`、`IOU_TYPES`、`PERSON_NAME_MAX` |
| `ui/accounts/AccountsViewModel.kt`、`AccountsRoute.kt` | `AccountsUiState.iouTotals`、`AccountsActions.onOpenIous` |
| `ui/add/EntryPickers.kt` | 直接复用 `AccountPickerSheet`、`EntryDateTimePicker`、`entryDateTimeLabel` |
| `domain/AmountInput.kt`、`ui/Format.kt` | `parseAmountSen`、`amountInputText`、`formatMoney`（一律遵守 `state.hideAmounts`） |

这些 API 不够用时，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`ui/ious/IousScreen.kt`（现在是临时占位）。**保留签名** `fun IousScreen(state: IousUiState, actions: IousActions, modifier: Modifier = Modifier)`。
2. 新建（都放在 `ui/ious/` 下）：例如 `IouPeopleList.kt`、`IouTimeline.kt`、`IouFormSheet.kt`、`IouPersonSheet.kt`。
3. 修改：`ui/accounts/AccountsScreen.kt` 和 `ui/accounts/AccountCardList.kt`，**只为加入底部的 IOUs 细栏**，其他保持原样。
4. 修改：`app/src/main/res/values/strings.xml`，只在 `<!-- IOUs (task 014). -->` 段落里追加，名称以 `ious_` 开头；已有的字串不要改。
5. 新建：`app/src/test/java/com/itskxi/money/ui/ious/IousScreenshotTest.kt`。
6. 修改：`app/src/test/java/com/itskxi/money/ui/accounts/AccountsScreenshotTest.kt`，只给假数据加上 `iouTotals`。
7. 新建：`reports/014-ious-screen.md`。

---

## 画面

### A. 账户页底部的 IOUs 细栏
- 固定在账户页底部（底部导航栏上方），左右边距 16dp，高 48dp，样子和 `TotalAssetsBlock` 成对：半透明 `bgSurface`、细边框、圆角、淡阴影。卡片列表在它下面滚动，列表底部留白要加大，让最后的 Add account 能完全滚出来。
- 左边 `IOUs`；右边 `Owed RM 25.76 · Owe RM 20.00`（为 0 的一边不显示；两边都是 0 时只显示 `IOUs`）；最右是向右的箭头（没有 `ChevronRight`，把 `ChevronLeft` 水平翻转）。
- 点整条直接调用 `onOpenIous`。**不要做原型里的展开面板。** `loading` 时不显示。

### B. 人员列表（`state.selected == null`）
- 顶栏：返回箭头（`onBack`）、标题 `IOUs`、右侧 `Plus` 图标按钮（打开 D 表单，没有预选的人）。
- 汇总条：`Owed to you` 和 `You owe` 两格，和统计页汇总条同样风格。
- `open` 的每个人一张小卡片（约 64dp 高，圆角 `MoneyRadius.Card`）：42dp 圆形首字母头像（`bgAccentSoft` 底、`accentInk` 字）；中间是名字，下面一行小字是最后一笔（`20 Dec 2026 · Lent`）；右边是金额，上面小字 `Owes you`（金额 `accentInk`）或 `You owe`（金额 `inkPrimary`），金额不带正负号。点卡片调用 `onOpenPerson`。
- `settled` 不为空时，最下面一行 `Settled (3)` 加箭头，默认收起，点开后列出，右边只写 `Settled`。没有 `open` 时默认展开。
- 完全没有人：居中 `No IOUs yet`，下面一个按钮 `Add an IOU`。

### C. 一个人的时间线（`state.selected != null`）
- 顶栏：返回箭头、名字（一行，省略号），下面小字 `Owes you RM 5.76`、`You owe RM 20.00` 或 `Settled`；右侧 `Edit` 图标按钮（打开 E）。
- 中间是聊天记录式的气泡，`entries` 从旧到新，**打开时停在最底部**，新增一笔后滚到底部。`isOut` 靠右（`accent` 底、`onAccent` 字），其余靠左（`bgSurface` 底、细边框）。气泡最宽约 78%，内容是：小字 `Lent`、`Paid back`、`Borrowed`；金额；备注（有才显示）；最后小字 `20 Dec 2026 · Savings`。
- 点气泡：用 `ModalBottomSheet` 打开 D 表单，进入编辑模式。
- 底部固定两个并排按钮，来自 `iouTypeOptions(balanceSen)`：第一个是主按钮（`accent` 底），第二个是次按钮。文字：COLLECT `They paid back`、REPAY `I paid back`、LEND `Lend`、BORROW `Borrow`。点了打开 D，预选这个人和类型。
- `entries` 为空时居中 `No entries yet`。

### D. 表单（`ModalBottomSheet`，正文拆成可单独截图的 `IouFormContent`）
表单里的文字保存在本地 `rememberSaveable`，保存时组成 `IouDraft` 交给 `onSave`，然后关闭表单。
1. 标题：`New IOU`；从某个人打开时 `IOU with Alex`；编辑时 `Edit IOU`。
2. 类型分段切换：新的 IOU 用 `Lend | Borrow`；从某个人打开时用 `iouTypeOptions`；编辑时四种都列出（两行两列）。
3. 人（只在没有预选时显示）：单行输入框 `Name`，下面是已有的人的小标签（按输入过滤，忽略大小写，最多 6 个），点了就填入名字。`personId` 传 null，由仓库按名字找到同一个人。编辑时不显示这一项，用原来的 `personId`。
4. 金额：带 `RM` 前缀的输入框，`KeyboardType.Decimal`。`settlingAmount` 不为 null 时，旁边有 `Full amount` 小标签，点了填入全部欠款。从 `They paid back` 或 `I paid back` 打开时预先填好全额；`hideAmounts` 时留空，也不显示这个标签（避免泄露金额）。
5. 账户行和时间行：点了打开 `AccountPickerSheet` 和 `EntryDateTimePicker`。账户标签随类型变化：LEND、REPAY 是 `From`，COLLECT、BORROW 是 `To`。默认账户 `state.defaultAccountId`，默认时间是现在。没有账户时写 `Add an account first`，不能保存。编辑的那笔账户已经封存时，仍保留原账户和名字（用 `IouEntryUi.accountId`、`accountName`）。
6. 备注：单行，最多 60 字。
7. 主按钮 `Save`：`problems()` 为空才可按。编辑时下面另有文字按钮 `Delete`，直接调用 `onDeleteEntry`（有 Undo，不用再确认）。
8. 键盘弹出时，输入框和 `Save` 不能被挡住（可滚动加 `imePadding`）。

### E. 编辑一个人（`ModalBottomSheet`）
- 名字输入框（最多 `PERSON_NAME_MAX`）加 `Save name`（名字没变或为空时不可按）。
- `Merge into another person`：点了列出其他人（名字和余额），选一个后弹出确认框：标题 `Merge Ben (work) into Ben?`，正文 `Every entry moves to Ben. This cannot be undone.`，按钮 `Merge`、`Cancel`。没有其他人时不显示这一项。
- `Remove person`：只在 `entries` 为空时显示，调用 `onDeletePerson`。

## 通用要求
- 所有文字写进 `strings.xml`，日期用 `DateTimeFormatter` 加 `Locale.ENGLISH`（`d MMM yyyy`）。没有写死的颜色。
- 可点击的地方至少 40dp 高，图标按钮要有 `contentDescription`。列表和时间线用 `LazyColumn` 加稳定的 `key`。
- 从列表进入时间线用短的淡入加横移（`MoneyMotion`），返回时相反。动画期间，离开的画面不能变成空白（`selected` 变 null 时保留上一个人的内容）。
- 每个画面级 Composable 写 KDoc 和 `@Preview`（虚构数据）。不新增依赖。

## 截图测试（`IousScreenshotTest.kt`）
参考 `ui/accounts/AccountsScreenshotTest.kt`，用假的 `IousUiState`（虚构名字 `Alex`、`Mei`、`Sam`、`Jordan`；账户 `Savings`、`E-wallet`）。截：`ious-list`、`ious-empty`、`ious-person`（欠你，含借出、部分收回、备注）、`ious-person-owe`（你欠对方）、`ious-form-new`、`ious-form-repay`、`ious-form-edit`、`ious-person-edit`、`ious-hidden`。弹出表单直接渲染 Content。图片存到 `build/outputs/roborazzi/<名称>.png`。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 所有操作通过 `IousActions` 和 `AccountsActions` 回调。
3. 有 KDoc、`@Preview` 和截图测试。
4. 报告 `reports/014-ious-screen.md` 写明：改动的文件、取舍、不确定的地方。
