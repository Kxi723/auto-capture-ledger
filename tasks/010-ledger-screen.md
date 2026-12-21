# 任务 010：账本（首页）

## 背景
阶段 1 第一批的最后一个画面，也是 App 打开后看到的第一个画面。规格见 `docs/DESIGN.md` 第 5 节，样式参考定稿原型 `design/prototypes/i-blue.html`（账本相关 CSS 约在第 160 至 420 行：`.month-switcher`、`.summary-strip`、`.filter-chip`、`.confirm-all-bar`、`.tx-row` 等）。

**数据和逻辑已经由 Claude 写好并测试过**。你只负责画面：读 `LedgerUiState`，调用 `LedgerActions` 里的回调。

### 项目主人的风格要求（务必遵守）
项目主人在手机上试用账户页后，否决了原型里卡片互相遮挡、多余提示文字的做法，要的是**干净、顺滑、不拥挤**。所以：
- 不要加原型以外的提示文字、角标或装饰。
- 列表必须滑动顺畅：**不要在滚动时每帧重新计算布局或层级**，行背景的卡片用固定的 `graphicsLayer` 和 `drawWithContent` 画，不要用会随滚动变化的状态。
- 账户卡的样子已经改了：卡面一律是深蓝到浅蓝的 Bank 渐变（`ui/accounts/DefaultCardSkin`），用户上传过照片就用照片；卡上**只有账户名称**的大写小标签，没有类型图标。

## 这次不做
- **下拉日历**（DESIGN.md 第 5 节第 2 点）：会单独开一个任务。这次不要画日历、把手或 `Pull down for calendar` 提示。
- 语音播放、收据缩略图（阶段 2）。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/ledger/LedgerViewModel.kt` | `LedgerUiState`：`loading`、`month`、`isCurrentMonth`、`filter`、`accountFilter`、`summary`（`spentSen`、`incomeSen`、`netSen`）、`pendingCount`、`days`、`hideAmounts` |
| `ui/ledger/LedgerModel.kt` | `LedgerFilter`（All、Expense、Income、Transfer、Pending）、`LedgerDayUi`（`date`、`spentSen`、`rows`）、`LedgerRowUi`（类型、状态、来源、时间、金额、手续费、分类名、上级分类名、分类图标、备注、`account`、`toAccount`、`isPending`）、`LedgerAccountUi`（id、名称、照片路径、币种） |
| `ui/ledger/LedgerRoute.kt` | `LedgerActions`：`onPreviousMonth`、`onNextMonth`、`onThisMonth`、`onSetFilter`、`onClearAccountFilter`、`onEdit(id)`、`onDelete(id)`、`onConfirm(id)`、`onConfirmAll`。删除后的 Undo 提示已经由 Route 处理 |
| `ui/accounts/AccountCard.kt` | `AccountCardFace(name, coverImagePath, balanceText = null, compact = true)`：可以直接用来画行背景里的迷你卡 |
| `ui/Format.kt` | `formatMoney(sen, currency, hide, signed)`：所有金额一律用它，遵守 `state.hideAmounts` |
| `ui/icons/MoneyIcons.kt`、`ui/theme/*` | 图标（`ChevronLeft`、`X`、`Bell`、`Receipt`、`Mic`、`Link`、`Check` 等）和设计令牌（包括 `pending*` 颜色、`MoneySize.LedgerRow`、`LedgerTextStart`、`DayHeader`、`ROW_CARD_TILT_DEGREES`、`MoneyRadius.Pending`） |

这些 API 不够用时，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`app/src/main/java/com/itskxi/money/ui/ledger/LedgerScreen.kt`（现在是临时占位）。**保留签名** `fun LedgerScreen(state: LedgerUiState, actions: LedgerActions, modifier: Modifier = Modifier)`。
2. 新建（都放在 `ui/ledger/` 下）：例如 `LedgerHeader.kt`（月份、汇总、芯片）、`LedgerRow.kt`（行和行背景的卡片）、`EntryDetailSheet.kt`（详情）。
3. 修改：`app/src/main/res/values/strings.xml`，只在 `<!-- Ledger (task 010). -->` 段落里追加。
4. 新建：`app/src/test/java/com/itskxi/money/ui/ledger/LedgerScreenshotTest.kt`。
5. 新建：`reports/010-ledger-screen.md`。

---

## 1. 顶部（不随列表滚动）
1. **月份切换**（原型 `.month-switcher`）：`‹  December 2026  ›`，居中。左右箭头调用 `onPreviousMonth` / `onNextMonth`（箭头用 `MoneyIcons.ChevronLeft`，右箭头水平翻转），月份文字用 `MoneyTheme.type.pageTitle`。不是当月时，点月份文字调用 `onThisMonth` 回到本月。
2. **账户筛选**（只在 `accountFilter` 不为 null 时出现）：月份下方一个小药丸 `<账户名>  ✕`（`bgAccentSoft` 底、`accentInk` 字、`MoneyIcons.X`），点它调用 `onClearAccountFilter`。
3. **月汇总条**（原型 `.summary-strip`）：一行三格 `Spent` · `Income` · `Net`，格间有细竖线；标签 10.5sp `inkMuted`，数值 13sp Bold 等宽数字；Income 用 `accentInk`；Net 为负时前面是 `−`（`formatMoney` 已处理）。
4. **筛选芯片**（原型 `.filter-chip`）：`All` · `Expense` · `Income` · `Transfer` · `Pending N`，一行可横向滑动。选中的为 `accent` 底、`onAccent` 字。`Pending` 芯片用 `pending*` 颜色（原型 `.pending-chip`），`pendingCount` 为 0 时不显示这个芯片。点击调用 `onSetFilter`。
5. 选中 `Pending` 且列表有记录时，列表上方出现一条 `Confirm all (N)` 栏（原型 `.confirm-all-bar`），按钮调用 `onConfirmAll`。

## 2. 列表（`LazyColumn` ＋ `stickyHeader`）
- **日期标题**（吸顶，高 `MoneySize.DayHeader`）：左边 `Sun, 20 Dec`（今天显示 `Today`，昨天 `Yesterday`），右边 `Spent RM 57.70`（`day.spentSen` 为 0 时不显示右边）。`MoneyTheme.type.dayHeader`，`bgCanvas` 底。
- **账本行**（高 `MoneySize.LedgerRow` = 48dp，按 DESIGN.md 第 5 节「账本行」）：
  - 文字从 `MoneySize.LedgerTextStart`（64dp）开始。第一行：`分类名 · 备注`（没有备注只写分类名；转账写 `Transfer`；`ADJUST_UP` / `ADJUST_DOWN` 写 `Balance adjustment`；其他类型写类型的英文名），`MoneyTheme.type.rowTitle`，单行省略。第二行：`13:07 · 账户名`（转账写 `13:07 · Savings → E-wallet`，箭头请用文字 `to` 或已有图标，**不要用 emoji**），`MoneyTheme.type.rowMeta`，`inkSecondary`。
  - 右侧金额（`MoneyTheme.type.rowAmount`）：支出 `−RM 13.20`（`inkPrimary`）；收入 `+RM 5,000.00`（`accentInk`）；转账无正负号（`inkSecondary`）；调整：`ADJUST_UP` 加 `+`、`ADJUST_DOWN` 加 `−`，颜色 `inkSecondary`。
  - **行背景的迷你账户卡**：左侧一张约 104 × 66dp 的迷你卡（用 `AccountCardFace`，`compact = true`），顺时针旋转 `MoneySize.ROW_CARD_TILT_DEGREES`（22°），以左上角为旋转中心，不透明度 0.5；用水平渐变遮罩让卡片向右淡出：0 到 40dp 完全显示，64dp 处约 14%，行宽 30% 处约 5%，60% 处完全透明。卡片和文字之间不能有竖直分界线。文字要清楚可读。
  - **合并**：同一天里连续几行是同一个账户（看 `account.id`）且都不是待确认，只画一张卡，卡片高度按这几行的总高度放大（宽高比不变也可以，只要覆盖整组左侧）。如果实现起来会影响滑动顺畅，**可以先不合并**，在报告里说明。
  - **转账行**：转出账户的卡在后（旋转 12°，不透明度 0.45），转入账户的卡在前（22°）。
  - **待确认行**：和普通行左右对齐（不缩进）；0.8dp `pendingBorder` 边框、圆角 `MoneyRadius.Pending`、`pendingBg` 底；金额下方有来源小图标（`NOTIFICATION` 用 `Bell`、`SCREENSHOT` 用 `Image`、`RECEIPT` 用 `Receipt`、`VOICE` 用 `Mic`、其他用 `Link`）和 `Pending` 小字。相邻两条待确认之间间距 2dp。待确认行不参与卡片合并。
- **滑动**（`SwipeToDismissBox`）：普通行左滑露出删除（`swipeDelete` 色底），松手即调用 `onDelete`；待确认行右滑确认（`onConfirm`，`swipeIgnore` 以外的确认色可用 `pendingAccent`），左滑删除。
- **点一行**：打开详情（第 3 节）。
- **空状态**：`days` 为空且不在 loading 时，列表区域居中显示一行 `inkMuted` 小字：没有筛选时 `No entries in December` （月份英文名），有筛选时 `Nothing matches this filter`。不要加插图。
- `state.loading` 时列表区域留空。

## 3. 详情（`ModalBottomSheet`）
- 顶部：分类图标（`MoneyIcons.byKey(categoryIconKey)`，转账用 `Transfer`，调整用 `Repeat`）＋ 分类名（有上级分类时小字写 `Food & Drinks › Meals` 的形式，`›` 可换成文字分隔，不用 emoji），右侧金额（同列表行的正负号和颜色，字号更大）。
- 下面几行「标签 — 值」：`Account`（转账写 `From` 和 `To` 两行）、`Time`（`Sun, 20 Dec 2026, 13:07`）、`Note`（没有就不显示这行）、`Fee`（转账且手续费大于 0 才显示）、`Source`（不是 `MANUAL` 才显示，例如 `Notification`）。
- 底部按钮：待确认时先有 `Confirm`（`accent` 底）；然后 `Edit`（外框按钮，调用 `onEdit`，关闭详情）和 `Delete`（文字按钮，`swipeDelete` 色字，调用 `onDelete`，关闭详情；不需要再弹确认框，因为有 Undo）。`ADJUST_UP` / `ADJUST_DOWN` 和借还款类型不能在加一笔表单里编辑，这时不显示 `Edit`。

## 4. 通用要求
- 所有界面文字写进 `strings.xml`（英文），日期用 `DateTimeFormatter` 加 `Locale.ENGLISH`，24 小时制。不用 emoji。
- 颜色、字号、尺寸、动画用设计令牌；原型里写明的数值可以作为文件顶部的 private 常量。
- 每个画面级 Composable 写 KDoc 和 `@Preview`（虚构数据）。
- 不新增依赖。**不要**修改 ViewModel、Route、Model、仓库、数据库或任何 Claude 的文件。

## 5. 截图测试（`LedgerScreenshotTest.kt`）
参考 `ui/accounts/AccountsScreenshotTest.kt`，直接用假的 `LedgerUiState` 调用 `LedgerScreen`（`@Config(qualifiers = "w384dp-h832dp-xxhdpi")`）。虚构数据：账户 `Savings`、`E-wallet`、`Cash`；两三天的记录，包括几笔连续同账户的支出、一笔收入、一笔转账、一笔待确认（来源 NOTIFICATION）、一笔余额调整。至少截：
1. `ledger-month`：全部记录。
2. `ledger-pending`：选中 Pending 芯片，有 `Confirm all (1)`。
3. `ledger-account`：`accountFilter` 为 E-wallet（有账户药丸）。
4. `ledger-empty`：没有记录。
5. `ledger-hidden`：`hideAmounts = true`。
6. `ledger-detail`：详情的内容（ModalBottomSheet 截不到的话，把详情内容抽成独立的 `EntryDetailContent` 单独截）。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 画面符合 DESIGN.md 第 5 节（不含日历），干净、滑动顺畅。
3. 所有操作通过 `LedgerActions` 回调。
4. 所有文字在 `strings.xml`，英文，无 emoji；没有写死的颜色。
5. 有 KDoc、`@Preview`，以及第 5 节的截图测试。
6. 报告 `reports/010-ledger-screen.md` 写明：改动的文件、取舍（尤其是卡片合并和渐变遮罩的做法）、不确定的地方。
