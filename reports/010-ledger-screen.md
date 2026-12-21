# 任务 010 完成报告：账本（首页）

## 改动的文件
- 替换：`app/src/main/java/com/itskxi/money/ui/ledger/LedgerScreen.kt`
  - 保留签名 `fun LedgerScreen(state: LedgerUiState, actions: LedgerActions, modifier: Modifier = Modifier)`。
  - 实现顶部固定栏 + `LazyColumn`（`stickyHeader` 按天分组）+ 加载态留空 + 极简空状态 + 详情弹窗挂载 + `@Preview`。
- 新建：`app/src/main/java/com/itskxi/money/ui/ledger/LedgerHeader.kt`
  - 月份切换（居中 `‹ December 2026 ›`，非本月时点月份回本月）、账户筛选药丸（`accountFilter != null` 时显示）、三格月汇总条（`Spent` · `Income` · `Net`）、横向可滑筛选芯片（`Pending N` 在 `pendingCount == 0` 时隐藏）、`Confirm all (N)` 栏。
- 新建：`app/src/main/java/com/itskxi/money/ui/ledger/LedgerRow.kt`
  - 连续同账户行分组（`segmentDayRows`）、单卡/合并卡背景、转账双卡扇形背景、水平渐变淡出遮罩、待确认边框卡片与来源图标、`SwipeToDismissBox` 左右滑操作、金额正负号与颜色工具函数。
- 新建：`app/src/main/java/com/itskxi/money/ui/ledger/EntryDetailSheet.kt`
  - `EntryDetailSheet`（`ModalBottomSheet`）与独立可测的 `EntryDetailContent`：分类图标与上级路径、金额、账户（转账拆成 `From` / `To`）、时间、备注、手续费、来源，以及按类型和状态显示的 `Confirm` / `Edit` / `Delete` 按钮。
- 修改：`app/src/main/res/values/strings.xml`
  - 仅在 `<!-- Ledger (task 010). -->` 段落末尾追加英文文案，未改动其他段落。
- 新建：`app/src/test/java/com/itskxi/money/ui/ledger/LedgerScreenshotTest.kt`
  - 使用虚构数据覆盖 6 张截图：`ledger-month`、`ledger-pending`、`ledger-account`、`ledger-empty`、`ledger-hidden`、`ledger-detail`。

所有 Claude 负责的文件（`LedgerViewModel.kt`、`LedgerModel.kt`、`LedgerRoute.kt`、`AccountCard.kt`、`Format.kt`、`MoneyIcons.kt`、`ui/theme/*`、`gradle/libs.versions.toml` 等）均未修改。

---

## 假设与取舍

1. **行背景卡片合并与滑动流畅度**
   - 在 `LedgerScreen` 中通过 `remember(state.days)` 预先把每天的记录切分为 `LedgerSegment`（`Pending`、`Transfer`、`AccountGroup`），滚动时不做任何重算。
   - 同一天内连续同 `account.id` 且非待确认、非转账的记录会合并为一个 `AccountGroup`，共用一张按行数等比放大的倾斜 `AccountCardFace`。为避免极端情况下单组过高影响 `LazyColumn` 回收或离屏缓冲区过大，单组合并上限设为 5 行（`MaxMergedGroupRows = 5`），超过时自动开启下一组。
   - 组内每行仍通过 `key(row.id)` 绑定独立的 `SwipeToDismissBox`，单独左滑删除不会影响同组其他行的状态。

2. **倾斜迷你卡与水平渐变遮罩**
   - 直接复用 `AccountCardFace(name, coverImagePath, balanceText = null, compact = true)`。
   - 为避免父容器 `48.dp` 高度把 `104 × 66dp` 迷你卡压扁，使用 `Modifier.wrapContentSize(align = Alignment.TopStart, unbounded = true)` 配合固定 `size`、`offset` 和 `graphicsLayer(rotationZ, transformOrigin = TransformOrigin(0f, 0f), alpha)` 定位旋转，由外层 `clipToBounds()` 裁切。
   - 渐变淡出在独立 `Modifier.cardHorizontalFade` 上设置 `CompositingStrategy.Offscreen`，再通过 `drawWithContent` + `BlendMode.DstIn` 绘制水平梯度（`0..40dp` 100% → `64dp` 14% → 30% 宽 5% → `60%..100%` 0%）。遮罩色复用 `MoneyTheme.colors.inkPrimary` 的 alpha 通道，不写死任何颜色常量。
   - 行内文字附带极淡的同底色 `Shadow` 光晕（与原型 `.tx-line1` / `.tx-line2` 一致），保证卡片边缘下文字清晰可读且没有竖直分界线。

3. **转账双卡扇形与文字表达**
   - 转出卡在后（旋转 `12°`，不透明度 `0.45`），转入卡在前（旋转 `22°`，不透明度 `0.54`，加 `1.dp` 浅白描边区分层次），共用同一个水平淡出遮罩层。
   - 转账行第二行按任务要求不用 emoji，统一采用 `13:07 · Savings to E-wallet` 格式，与记一笔页面的 `add_transfer_shortcut` 保持一致。
   - 若转账或余额调整带备注，第一行仍拼为 `Transfer · <note>` / `Balance adjustment · <note>`；无备注则只显示类型名。

4. **滑动交互（`SwipeToDismissBox`）**
   - 使用无参 `rememberSwipeToDismissBoxState()` + `LaunchedEffect(dismissState.currentValue)` 处理完成回调，触发 `onDelete` / `onConfirm` 后立即 `snapTo(Settled)`，避免待确认行转为已确认或 Undo 恢复时停在滑出位置。
   - 静止态（`dismissDirection == Settled`）下 `backgroundContent` 不绘制内容，行前景保持透明让底层迷你卡透出；仅在实际左右拖拽时渲染红色删除 / 蓝紫确认底色，并给滑出的行前景切为不透明底色，防止文字透底。

5. **币种、日期与详情编辑权限**
   - 月汇总条和日期标题的「Spent」默认用 `MYR`，若当前处于账户筛选（`accountFilter != null`）则改用该账户的 `currency`。
   - 日期标题用 `remember { LocalDate.now() }` 判断 `Today` / `Yesterday`，其余格式化为 `EEE, d MMM`（`Locale.ENGLISH`）；列表滚动过程中不重复取系统时间。
   - 详情页的 `Edit` 按钮依据 `row.type in ADD_SHEET_TYPES`（`EXPENSE`、`INCOME`、`TRANSFER`）显示，自动隐藏 `ADJUST_UP` / `ADJUST_DOWN` 和借还款类型的编辑入口。
   - 详情页中上级分类采用 `Food & Drinks › Meals`（Unicode `›`，非 emoji）显示在分类名下方小字行。

---

## 需要 Claude 留意的风险点

1. **未执行编译与测试**
   - 按规则未运行 Gradle，请 Claude 编译并跑 `testDebugUnitTest` 及 `recordRoborazziDebug` 确认无导入或 API 签名问题。
   - 特别留意 Compose BOM `2026.09.00` 下 `SwipeToDismissBox` / `stickyHeader` 的注解（已加上 `@OptIn(ExperimentalMaterial3Api::class)` 与 `@OptIn(ExperimentalFoundationApi::class)`，若新版本已转正可能会有冗余 opt-in 提示但不影响编译）。

2. **迷你卡上 `AccountCardFace(compact = true)` 的实际观感**
   - `AccountCardFace(compact = true)` 内部有 `14.dp × 12.dp` 内边距和 `14.dp` 圆角（`MoneyRadius.Tile`），放在 `104 × 66dp` 倾斜 `22°` 区域里时，账户名胶囊会落在行左侧约 `12–55dp` 区间。请通过 `ledger-month.png` 和 `ledger-pending.png` 截图实际确认账户名是否清晰、裁切是否自然，以及多行合并后的放大比例是否美观；如果需要更贴合迷你卡的字号或内边距，后续可考虑给 `AccountCardFace` 增加 `mini` 样式或独立绘制迷你卡头。

3. **单测时间相关显示**
   - `LedgerScreenshotTest` 使用 2026-12-20 / 19 / 18 的固定虚构日期；`LedgerScreen` 用 `LocalDate.now()` 判断 `Today` / `Yesterday`。如果在不同日期录制或比对 Roborazzi 基线，12 月 20 日的标题文字可能会在 `Yesterday` 和 `Sun, 20 Dec` 之间变化。若希望截图基线完全与运行日期无关，建议后续给 `LedgerUiState` 或 `LedgerScreen` 提供 `today: LocalDate`（当前因不能修改 `LedgerUiState` 和 `LedgerScreen` 签名而未加）。

4. **筛选 `Pending` 后确认完最后一笔**
   - 当用户选中 `Pending` 芯片并点 `Confirm all` 后，`pendingCount` 变为 0 时 `Pending` 芯片按规格隐藏，但 `state.filter` 若仍为 `LedgerFilter.Pending` 则列表会显示 `Nothing matches this filter`（用户点 `All` 即可返回）。若希望在 `pendingCount == 0` 时自动切回 `All`，可在 `LedgerViewModel` 侧处理。
