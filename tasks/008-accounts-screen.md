# 任务 008：账户页（Compose 正式画面）

## 背景
阶段 1 的第一个画面。UI 已在原型阶段定稿，规格见 `docs/DESIGN.md` 第 7 节，定稿原型是 `design/prototypes/i-blue.html`（账户页的 CSS 约在第 431 至 525 行，转轮和卡面的 JS 约在第 2204 至 2330 行）。

**数据和逻辑已经由 Claude 写好并测试过**，你只负责画面：读 `AccountsUiState`，调用 `AccountsActions` 里的回调。不要自己访问数据库或仓库。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 你会用到的内容 |
|---|---|
| `ui/accounts/AccountsViewModel.kt` | `AccountsUiState`（`loading`、`hideAmounts`、`totalAssetsSen`、`cards`）和 `AccountCardUi`（每张卡的名称、类型、卡面、照片路径、末四位、币种、余额、本月流入流出） |
| `ui/accounts/AccountsRoute.kt` | `AccountsActions`：`onToggleHideAmounts`、`onCreate(draft, openingBalanceSen, coverUri)`、`onUpdate(id, draft)`、`onArchive(id)`、`onAdjust(id, actualSen)`、`onChangeCover(id, uri)`、`onRemoveCover(id)`、`onAddEntry(id)`、`onTransfer(id)`。`AccountsRoute` 负责把 ViewModel 接到你的画面上 |
| `ui/accounts/AccountTypeUi.kt` | `AccountType.labelRes`（类型名称）、`AccountType.icon`（线条图标）、`AccountType.defaultSkin`（新账户默认卡面） |
| `ui/accounts/CoverImage.kt` | `rememberCoverBitmap(path)`：在后台读取卡面照片，返回 null 时画预设渐变 |
| `ui/Format.kt` | `formatMoney(sen, currency, hide, signed)`：显示金额一律用它（`RM 1,234.50`、`−RM 12.00`、隐藏时 `****`） |
| `domain/AccountDraft.kt` | `AccountDraft`、`problems()`（表单检查）、`ACCOUNT_NAME_MAX` |
| `domain/AmountInput.kt` | `parseAmountSen(text)`（输入框文字转成分，非法返回 null）、`amountInputText(sen)`（预填用） |
| `ui/theme/*`、`ui/icons/MoneyIcons.kt` | 设计令牌、`CardSkin.brush(w, h)`、图标 |

如果这些 API 不够用，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`app/src/main/java/com/itskxi/money/ui/accounts/AccountsScreen.kt`（现在是临时占位）。**保留签名** `fun AccountsScreen(state: AccountsUiState, actions: AccountsActions, modifier: Modifier = Modifier)`。
2. 新建（可按需要拆分，但都放在 `ui/accounts/` 下）：`CardWheel.kt`（转轮和位置指示点）、`AccountCard.kt`（卡片正面、背面、新增卡）、`AccountEditorSheet.kt`（新增和编辑账户）、`AdjustBalanceDialog.kt`（调整余额）。
3. 修改：`app/src/main/res/values/strings.xml`，只在 `<!-- Accounts (task 008). -->` 这一段里追加，不要改已有的字符串。
4. 新建：`app/src/test/java/com/itskxi/money/ui/accounts/AccountsScreenshotTest.kt`。
5. 新建：`reports/008-accounts-screen.md`。

---

## 1. 页面布局
- **没有页面标题**。从上到下只有：Total assets 区块、卡片舞台。
- 这个任务**不做** IOUs 细栏（人情功能在后面的任务），卡片舞台直接占满 Total assets 下方到底部导航之间的全部高度，页面本身不滚动。
- `state.loading` 为 true 时：Total assets 金额和舞台都留空（不要闪一下空状态）。

## 2. Total assets 区块（高 `MoneySize.AssetsBlock`）
- 第一行：`Total assets`（12sp SemiBold，`inkMuted`）＋ 右侧眼睛按钮（`MoneyIcons.Eye`，隐藏时显示 `MoneyIcons.EyeOff`，颜色 `inkSecondary`，触控区域至少 48dp，`contentDescription` 分别为 `Hide amounts` / `Show amounts`），点击调用 `actions.onToggleHideAmounts()`。
- 第二行：`formatMoney(state.totalAssetsSen, hide = state.hideAmounts)`，样式 `MoneyTheme.type.assetsAmount`。
- 原型里右侧的 `Incl. S$ … @ 3.30` 这次**不做**（马币 ⇄ 新币是后面的任务）。
- 左右内边距 16dp，上 12dp，下 8dp（对应原型 `.assets-wrap`）。

## 3. 卡片转轮（DESIGN.md 第 7 节第 2 点）
- **转轮项目** = `state.cards` 依次排列，最后加一张「Add account」卡。
  - 有 1 张以上账户时**循环**：最后一项之后回到第一张。用 `VerticalPager` 加很大的虚拟页数实现，起始页对准第一张账户。
  - 没有账户时只显示「Add account」卡，居中，不循环，不显示指示点。
- **几何**（数值写成 `CardWheel.kt` 顶部的 private 常量并注明出处）：
  - 卡宽 = 舞台宽 − 32dp，比例 `MoneySize.CARD_ASPECT_RATIO`，水平居中；当前卡在最上层，阴影比旁边的卡明显。
  - 相邻卡正面朝前、不倾斜：距离 1 张的卡位移 ±135dp、缩放 0.92、不透明度约 0.75；距离 2 张的位移 ±204dp、缩放 0.82、不透明度约 0.40；更远的不显示。中间位置按拖动进度连续插值，拖动时跟手。
  - 实现提示：根据 `pagerState.currentPage`、`currentPageOffsetFraction` 算出每页的相对位置 o，用 `graphicsLayer` 设置 `translationY / scaleX / scaleY / alpha`，用 `Modifier.zIndex` 让越靠近中间的越在上层。**请实际确认方向**：往上滑时下一张从下方上来。
- **位置指示点**：舞台右边缘、竖直居中，一个账户一个点（Add account 卡没有点）。点宽 4dp，普通高 4dp、颜色为 `inkPrimary` 24% 不透明度；当前点高 15dp、颜色 `accent`，高度变化用 `MoneyMotion.MEDIUM_MILLIS` 左右的动画。点击某个点滚动到那张卡。点的 `contentDescription` 为 `Show <账户名>`。
- **翻面**：点当前卡 → 由下往上翻面（`graphicsLayer { rotationX }` 从 0 到 180，下边缘先朝屏幕外抬起，`MoneyMotion.FLIP_MILLIS`，缓动 `MoneyMotion.Decelerate`，`cameraDistance = 12f * density`）。转过 90° 后改为显示背面，并把背面额外旋转 180° 摆正，**背面文字不能上下颠倒**。再点翻回。滑到别的卡时自动翻回正面。点旁边的卡 = 滚动到那张卡。
- **卡片正面**（对应原型 `.card-front`，圆角 `MoneyRadius.Hero`，内边距上下 18dp、左右 20dp）：
  - 背景：有照片时画 `rememberCoverBitmap(card.coverImagePath)`（`ContentScale.Crop`），并在上面加一层由上到下的淡黑渐变保证白字可读；没有照片（或照片还在读取）时画 `card.skin.brush(w, h)`。文字颜色用 `card.skin.content`，有照片时用白色。
  - 左上：账户标记 = 类型图标（13dp）＋ 账户名大写（11sp Bold，字距略宽，单行省略）。
  - 右上：有照片时显示白色小药丸按钮 `Change cover`（打开系统照片选择器，选好后调用 `onChangeCover`）。
  - 中间：账户名（`MoneyTheme.type.cardName`，单行省略）和类型名称（`stringResource(card.type.labelRes)`，12.5sp，不透明度 0.86）。
  - 底部左：有末四位时显示 `•••• 2048`（15sp SemiBold，等宽数字），没有时显示 `MYR account`（用 `card.currency` 拼出）。
  - 底部右：半透明白底小药丸 `Tap to flip`。
- **卡片背面**（对应原型 `.card-back`）：`bgSurface` 底、1.5dp `borderStrong` 边框、同样的圆角和内边距。
  - 顶行：类型图标 ＋ `<账户名> · Balance`（14.5sp Bold，`inkSecondary`）；右侧依次是编辑按钮（`MoneyIcons.Edit`，`contentDescription` 为 `Edit account`，打开编辑表单）和 `Flip back` 小药丸（`bgAccentSoft` 底、`accentInk` 字）。
  - 余额：`formatMoney(card.balanceSen, card.currency, state.hideAmounts)`，样式 `MoneyTheme.type.cardBalance`。
  - 流入流出：`bgCanvas` 底、圆角 13dp 的两栏：`This month in`（值用 `accentInk`）和 `This month out`，值用 `formatMoney`（同样遵守隐藏）。
  - 三个按钮 `Add` · `Transfer` · `Adjust`（高 42dp、圆角 12dp、`bgAccentSoft` 底、`accentInk` 字）：`Add` 调用 `onAddEntry(card.id)`，`Transfer` 调用 `onTransfer(card.id)`，`Adjust` 打开调整余额对话框。
  - 卡片很矮（约 200dp），注意所有内容在 360dp 宽的手机上也要放得下，不能被裁掉。
- **Add account 卡**：和账户卡同样大小，`bgSurface` 底，1.5dp `borderStrong` **虚线**边框，中间是 `bgAccentSoft` 圆形里的 `MoneyIcons.Plus`、标题 `Add account`、副标题 `Bank, e-wallet, cash or card`。点击（当它是当前卡时）打开新增表单；它不能翻面。

## 4. 新增 / 编辑账户（`ModalBottomSheet`）
同一个表单两种模式：新增（从 Add account 卡打开）和编辑（从卡片背面的编辑按钮打开，预填 `AccountCardUi` 的值）。
- 顶部：表单标题 `New account` / `Edit account`，以及一张按当前选择实时更新的**小卡片预览**（约 60% 宽，样式同卡片正面，不需要翻面）。
- `Name`：单行输入框，最多 `ACCOUNT_NAME_MAX` 个字；为空时提示 `Enter a name`。
- `Type`：6 个可选芯片（图标 ＋ 类型名称），可以换行排列。新增模式下，如果用户还没有手动选过卡面，换类型时卡面自动换成 `type.defaultSkin`。
- `Card face`：6 个预设卡面色块（用 `CardSkin.brush` 画，选中的加 `accent` 外框和勾）＋ 一个 `Photo` 格子（`MoneyIcons.Image`），点它打开系统照片选择器：`rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia())`，请求 `PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)`。
  - 编辑模式：选好照片立即调用 `onChangeCover(id, uri)`；账户已有照片时显示 `Remove photo` 文字按钮，调用 `onRemoveCover(id)`。
  - 新增模式：先记住选到的 uri，`Photo` 格子显示为选中，保存时随 `onCreate` 一起传出（预览卡可以继续显示预设卡面）。
- `Last 4 digits (optional)`：数字键盘，最多 4 位；填了但不是 4 位数字时提示 `Use 4 digits`。
- `Opening balance`（**只在新增模式**）：前缀 `RM`，小数键盘，可以输入负号；说明文字 `Use a minus sign for money owed, such as a credit card`。空白当作 0；`parseAmountSen` 返回 null 时提示 `Enter an amount like 120.50`。
- `Count in Total assets`：开关，对应 `includeInTotal`，默认开。
- `Save` 按钮（`accent` 底、`onAccent` 字）：`AccountDraft(...).problems()` 为空且金额合法时才可点。新增调用 `onCreate(draft, openingSen, coverUri)`，编辑调用 `onUpdate(id, draft)`，然后关闭表单。
- 编辑模式最底部：`Archive account` 文字按钮（`inkSecondary`）→ 确认对话框，标题 `Archive <账户名>?`，内容 `It leaves the wheel. Its entries stay in the ledger.`，按钮 `Cancel` / `Archive`，确认后调用 `onArchive(id)` 并关闭表单。
- 表单内容要能滚动，键盘弹出时输入框不能被挡住（`imePadding`）。

## 5. 调整余额对话框
- 标题 `Adjust balance`；说明 `Enter what <账户名> shows now. The difference is recorded as an adjustment.`
- 输入框：前缀 `RM`，小数键盘，可负号，预填 `amountInputText(card.balanceSen)`（如果 `state.hideAmounts` 为 true 则留空）。
- 输入框下方实时显示差额：`Adjustment +RM 12.00`（用 `formatMoney(差额, signed = true)`）；差额为 0 时显示 `No change`；输入不合法时显示 `Enter an amount like 120.50`。
- 按钮 `Cancel` / `Save`；`Save` 在输入合法时可点，调用 `onAdjust(card.id, actualSen)`。

## 6. 通用要求
- 所有界面文字写进 `strings.xml`（英文），带参数的用 `%1$s`。不用 emoji。
- 颜色、字号、圆角、动画用设计令牌；DESIGN.md 里写明的几何数值（135dp、204dp、0.92、0.82 等）可以作为常量。
- 无障碍：图形按钮都要有 `contentDescription`；卡片当前项要能用无障碍操作翻面（`Modifier.semantics` / `onClickLabel` 例如 `Flip card`）。
- 每个画面级 Composable 写 KDoc 和 `@Preview`（预览数据用虚构账户，见第 7 节）。
- 不新增依赖；`VerticalPager` 在 Compose Foundation 里，照片选择器在 `activity-compose` 里，都已经有了。
- **不要**修改 ViewModel、Route、仓库、数据库或任何 Claude 已准备好的文件。

## 7. 截图测试（`AccountsScreenshotTest.kt`）
参考 `ui/ScreenshotTest.kt` 的写法（Robolectric ＋ Roborazzi，`GraphicsMode.NATIVE`，`@Config(qualifiers = "w384dp-h832dp")`），直接用假的 `AccountsUiState` 调用 `AccountsScreen`，不要接 ViewModel。虚构数据：
- `Savings`（BANK，`CardSkin.Bank`，末四位 2048，余额 4,812.55，本月流入 2,500.00、流出 1,187.30）
- `E-wallet`（EWALLET，余额 236.40）、`Cash`（CASH，余额 58.00）、`Transit card`（TRANSIT_CARD，末四位 7731，余额 23.10）

至少截这几张：
1. `accounts-wheel`：4 张卡，当前是 Savings。
2. `accounts-flipped`：点当前卡后推进动画时钟到翻面完成，看到背面。
3. `accounts-hidden`：`hideAmounts = true` 并翻到背面，金额都是 `****`。
4. `accounts-empty`：没有账户，只有 Add account 卡。
5. `accounts-editor`：新增表单。ModalBottomSheet 在 Robolectric 里可能截不到；如果截不到，把表单内容抽成一个独立的 `AccountEditorContent` Composable 单独截图，并在报告里说明。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 画面符合 DESIGN.md 第 7 节和原型：没有标题、转轮循环、相邻卡正面不倾斜、由下往上翻面且背面文字是正的、切换卡片自动翻回、位置指示点、眼睛按钮隐藏所有金额。
3. 新增、编辑、归档、调整余额、换照片都通过 `AccountsActions` 的回调完成；表单检查用 `problems()` 和 `parseAmountSen`。
4. 所有文字在 `strings.xml`，英文，无 emoji；没有写死的颜色。
5. 有 KDoc、`@Preview`，以及第 7 节的截图测试。
6. 报告 `reports/008-accounts-screen.md` 写明：改动的文件、做过的取舍、你不确定的地方（尤其是转轮方向、翻面方向、截图测试能否截到表单）。
