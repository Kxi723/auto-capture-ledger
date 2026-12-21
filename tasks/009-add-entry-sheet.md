# 任务 009：记一笔（＋ 弹出的全屏表单）

## 背景
阶段 1 的第二个画面。点底部凸起的 ＋，从下往上滑出一个全屏表单，用来记一笔支出、收入或转账。规格见 `docs/DESIGN.md` 第 6 节，样式参考定稿原型 `design/prototypes/i-blue.html`（CSS 约第 663 至 713 行，HTML 约第 1015 至 1085 行）。

**数据和逻辑已经由 Claude 写好并测试过**，整个表单的状态（键盘输入、选中的分类、账户、时间、备注、转账）都在 ViewModel 里。你只负责画面：读 `AddEntryUiState`，调用 `AddEntryActions` 里的回调。

### 项目主人在账户页定下的风格（这次也要遵守）
项目主人在手机上试用后，否决了原型里卡片互相遮挡、多余提示文字的做法。请保持**干净、不拥挤、不遮挡**：不要加原型以外的提示文字、角标或装饰；能少一行就少一行。

## 这次不做（原型里有，但不要画）
- `Scan receipt` 和 `Hold to talk` 两个 AI 入口（阶段 2 才做）。
- `MYR ⇄ SGD` 切换（后面的任务）。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/add/AddEntryViewModel.kt` | `AddEntryUiState`（见下）、`CategoryOption`（id、name、iconKey、children）、`AccountOption`（id、name）、`TransferShortcutUi` |
| `ui/add/AddEntryRoute.kt` | `AddEntryActions`：`onClose`、`onSelectType`、`onKey(Char)`、`onSelectCategory(id)`、`onSelectAccount(id)`、`onSelectToAccount(id)`、`onSwapAccounts`、`onApplyShortcut`、`onSetFee(sen)`、`onSetOccurredAt(LocalDateTime)`、`onSetNote(String)`、`onSave`。`AddEntryRoute` 已经接好 ViewModel、返回键和保存后关闭 |
| `domain/AmountKeypad.kt` | 键盘按键常量：`BACKSPACE`、`CLEAR`、`PLUS`、`DOT`；`display(text)` 把 `12.5+3` 显示成 `12.5 + 3` |
| `domain/AmountInput.kt` | `parseAmountSen`（手续费输入框用） |
| `ui/Format.kt` | `formatMoney`：所有金额一律用它显示 |
| `ui/icons/MoneyIcons.kt` | `MoneyIcons.byKey(category.iconKey)` 取分类图标；还有 `X`、`Repeat`（交换）、`Backspace`、`Card`、`Clock`、`Plus` |
| `ui/MoneyApp.kt` | 已经在 ＋ 被点时显示 `AddEntryRoute`（盖在整个 App 上面） |

`AddEntryUiState` 的重点字段：`loading`、`isEdit`、`type`（EXPENSE / INCOME / TRANSFER）、`keypadText`、`amountSen`、`showSum`、`categories`（当前页签的一级分类，转账时为空）、`selectedTopCategoryId`、`selectedCategoryId`、`accounts`、`accountId`、`toAccountId`、`feeSen`、`occurredAt`、`note`、`transferShortcuts`、`problems`、`canSave`。

这些 API 不够用时，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`app/src/main/java/com/itskxi/money/ui/add/AddEntryScreen.kt`（现在是临时占位）。**保留签名** `fun AddEntryScreen(state: AddEntryUiState, actions: AddEntryActions, modifier: Modifier = Modifier)`。
2. 新建（都放在 `ui/add/` 下，可按需要拆分）：例如 `AmountKeypadPad.kt`（键盘）、`CategoryGrid.kt`（分类网格和子分类芯片）、`TransferPanel.kt`（转账区）、`EntryPickers.kt`（账户选择、日期时间、手续费）。
3. 修改：`app/src/main/res/values/strings.xml`，只在 `<!-- Add entry (task 009). -->` 段落里追加。
4. 新建：`app/src/test/java/com/itskxi/money/ui/add/AddEntryScreenshotTest.kt`。
5. 新建：`reports/009-add-entry-sheet.md`。

---

## 1. 整体
- 全屏，`bgCanvas` 底色，出现时从下往上滑入（`MoneyMotion.MEDIUM_MILLIS`，`MoneyMotion.Standard`），关闭时滑出。用 `AnimatedVisibility` 或 `slideInVertically` 都可以；`AddEntryScreen` 第一次组合时就播放滑入动画。
- 顶部留出状态栏高度（`statusBarsPadding`），底部键盘留出导航栏高度（`navigationBarsPadding`）。
- `state.loading` 为 true 时只画顶栏和空白，不要闪出空状态。
- `state.accounts` 为空时：中间显示一句 `Add an account on the Accounts tab first.`，键盘和 Save 不可用。
- 从上到下：顶栏 → 金额区 → 中间区（可滚动）→ 键盘（固定在底部）。键盘弹出系统输入法（写备注）时，用 `imePadding` 让备注框不被挡住。

## 2. 顶栏（原型 `.add-header`）
- 左：关闭按钮（`MoneyIcons.X`，触控 48dp，`contentDescription` 为 `Close`），调用 `onClose`。
- 中：三段式页签 `Expense` · `Income` · `Transfer`（原型 `.type-tabs`：`bgSubtle` 底的胶囊，选中的一段为 `bgSurface` 底、`accentInk` 字、轻阴影）。点击调用 `onSelectType`。
- 右：与左侧等宽的空位，让页签居中。编辑模式（`isEdit`）时这里不放东西，顶栏也不需要标题。

## 3. 金额区（原型 `.amount-panel`）
- `bgSurface` 底、1dp `borderHairline` 边框、圆角 16dp 的卡片，左右边距 14dp。
- 大字金额：`formatMoney(state.amountSen)`，26sp Bold，等宽数字，单行省略。没输入时显示 `RM 0.00`，颜色 `inkMuted`；有金额时 `inkPrimary`。
- `showSum` 为 true 时，金额下方一行小字显示算式 `AmountKeypad.display(keypadText)`（例如 `12.5 + 3`），12sp，`inkMuted`。

## 4. 中间区（可上下滚动）
### 支出 / 收入页签
- **分类网格**（原型 `.cat-grid` 与 `.cat-tile`）：4 列，间距 7dp。每格是图标（`MoneyIcons.byKey(iconKey)`，22dp）在上、英文名在下（11sp，单行省略），`bgSurface` 底、圆角 `MoneyRadius.Tile`、1dp `borderHairline` 边框。选中的格（`id == selectedTopCategoryId`）为 `bgAccentSoft` 底、1.5dp `accent` 边框、`accentInk` 图标和文字。支出 12 格（3 行），收入 7 格。
- **子分类芯片**（原型 `.subcat-row`）：选中一级分类后，网格下方出现一行可以横向滑动的芯片，内容是 `children`。选中的芯片（`id == selectedCategoryId`）为 `accent` 底、`onAccent` 字。点任何格子或芯片都调用 `onSelectCategory(id)`（ViewModel 会处理「再点一次取消子分类」）。没有选一级分类时不显示这一行。
### 转账页签（原型 `.transfer-box` 与 `.quick-chips`）
- 一个卡片里横排：`From` 账户按钮 · 交换按钮（`MoneyIcons.Repeat`，44dp 圆形，`bgAccentSoft` 底，点一次调用 `onSwapAccounts`，图标旋转 180°）· `To` 账户按钮。账户按钮上面一行小字 `From` / `To`，下面一行账户名（14sp Bold）；点击打开账户选择（见第 5 节），选好后调用 `onSelectAccount` / `onSelectToAccount`。
- 下方一行可横向滑动的常用转账芯片：`<from> → <to> RM 50.00`（箭头用 `MoneyIcons`里没有的话就用文字 `to`，**不要用 emoji 或特殊符号图标**），点击调用 `onApplyShortcut`。`transferShortcuts` 为空时不显示这一行。
- 手续费：一个小药丸 `Fee RM 0.50`（为 0 时显示 `Add fee`），点击弹出输入框（前缀 `RM`、小数键盘、用 `parseAmountSen` 检查，空白当 0），确认后调用 `onSetFee`。
### 所有页签共用（原型 `.meta-row` 与 `.note-input`）
- 一行药丸：
  - 账户药丸（支出和收入页签才有）：`MoneyIcons.Card` ＋ 账户名，点击打开账户选择，调用 `onSelectAccount`。
  - 时间药丸：`MoneyIcons.Clock` ＋ 时间。今天显示 `Today 13:07`，昨天 `Yesterday 13:07`，其他日子 `Sat, 19 Dec 13:07`（英文，24 小时制）。点击先弹出 Material 3 `DatePickerDialog`，再弹出 `TimePicker` 对话框，两步都确认后调用 `onSetOccurredAt`。时间不能选到未来日期以后（可以选今天的任何时间）。
- 备注输入框：单行，占位文字 `Add a note`，高 40dp 左右，圆角 12dp，`bgSurface` 底、1dp `borderHairline` 边框，聚焦时边框 `accent`。每次输入调用 `onSetNote`。不要用 Material 的 OutlinedTextField 大标签样式，要和原型一样矮。

## 5. 账户选择
- 用 `ModalBottomSheet` 列出 `state.accounts`：每行账户名（14sp SemiBold），当前选中的一行右侧有 `MoneyIcons.Check`。点一行就选中并关闭。转账时 `To` 的列表里不显示当前的 `From` 账户（反之亦然）。

## 6. 键盘（原型 `.keypad` 与 `.key-btn`，固定在底部）
- `bgSurface` 底、上方 1dp `borderHairline` 分隔线，内边距 8dp × 12dp，4 列 4 行，每行高 44dp，间距 7dp。
- 排列（与原型一致）：
  ```
  7  8  9  ⌫
  4  5  6  +
  1  2  3  Save
  .  0  C  Save
  ```
  `Save` 占第 4 列的最后两行。
- 数字键：`bgCanvas` 底、圆角 12dp、19sp SemiBold、`inkPrimary`。`⌫`（`MoneyIcons.Backspace`）、`+`、`C`：`bgSubtle` 底、`inkSecondary`。按下时有缩放到 0.95 的反馈。
- 按键调用 `onKey`：数字传 `'0'..'9'`，`.` 传 `AmountKeypad.DOT`，`+` 传 `AmountKeypad.PLUS`，`⌫` 传 `AmountKeypad.BACKSPACE`，`C` 传 `AmountKeypad.CLEAR`。长按 `⌫` 等同 `C`。
- `Save`：`accent` 底、`onAccent` 字、14.5sp Bold。`state.canSave` 为 false 时变灰（`bgSubtle` 底、`inkMuted` 字）；这时点它**不要保存**，而是在金额区下方显示一行 `inkSecondary` 小字说明缺什么：`problems` 里有 `AmountMissing` 显示 `Enter an amount`，`CategoryMissing` 显示 `Pick a category`，`AccountMissing` 显示 `Pick an account`，`ToAccountMissing` 显示 `Pick where the money goes`，`SameAccount` 显示 `From and To must be different accounts`（只显示第一个）。可以保存时调用 `onSave`，关闭由 Route 处理。
- 按键要有 `contentDescription`（例如 `Backspace`、`Clear`、`Plus`）。

## 7. 通用要求
- 所有界面文字写进 `strings.xml`（英文），日期格式用 `java.time.format.DateTimeFormatter` 加 `Locale.ENGLISH`。不用 emoji。
- 颜色、字号、圆角、动画用设计令牌；原型里写明的尺寸可以作为文件顶部的 private 常量。
- 每个画面级 Composable 写 KDoc 和 `@Preview`（虚构数据）。
- 不新增依赖。**不要**修改 ViewModel、Route、仓库、数据库或任何 Claude 的文件。

## 8. 截图测试（`AddEntryScreenshotTest.kt`）
参考 `ui/accounts/AccountsScreenshotTest.kt`，直接用假的 `AddEntryUiState` 调用 `AddEntryScreen`（`@Config(qualifiers = "w384dp-h832dp-xxhdpi")`）。分类请用和 `domain/DefaultCategories.kt` 一致的虚构数据（例如 Food & Drinks 带 Meals、Drinks 等子分类；可以只放前 12 个一级分类）。账户用虚构的 `Savings`、`E-wallet`、`Cash`。至少截：
1. `add-empty`：支出页签，什么都没输入。
2. `add-expense`：金额 `12.5+3`（`showSum` 为 true），选中 Food & Drinks 和它的一个子分类，有备注。
3. `add-income`：收入页签，选中一个收入分类。
4. `add-transfer`：转账页签，From / To 已选，有 2 个常用转账芯片，手续费 RM 0.50。
5. `add-no-accounts`：`accounts` 为空。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 画面符合 DESIGN.md 第 6 节和原型（去掉 AI 入口和币种切换），干净、不拥挤。
3. 所有输入都通过 `AddEntryActions` 回调；按键字符用 `AmountKeypad` 的常量。
4. 所有文字在 `strings.xml`，英文，无 emoji；没有写死的颜色。
5. 有 KDoc、`@Preview`，以及第 8 节的截图测试。
6. 报告 `reports/009-add-entry-sheet.md` 写明：改动的文件、取舍、不确定的地方（尤其是滑入动画、日期时间选择器、键盘弹出时的布局）。
