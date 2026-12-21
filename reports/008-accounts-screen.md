# 任务 008 执行报告：账户页（Compose 正式画面）

## 1. 改动与新建的文件
仅改动或创建了任务 008 允许范围内的文件，所有 Claude 已准备好的文件均未修改，未增改任何依赖或版本号，未执行任何命令。

- 替换：`app/src/main/java/com/itskxi/money/ui/accounts/AccountsScreen.kt`
  - 保留签名 `fun AccountsScreen(state: AccountsUiState, actions: AccountsActions, modifier: Modifier = Modifier)`。
  - 实现无标题页面布局：顶部 Total assets 卡片（高度下限 `MoneySize.AssetsBlock`，48dp 触控区眼睛按钮）＋ 占满剩余高度的卡片舞台；`state.loading` 为 true 时金额文本和舞台保持空白，不闪烁空状态。
  - 管理新增/编辑表单、调整余额对话框及卡面 `Change cover` 照片选择器的状态，全部通过 `AccountsActions` 回调驱动。
- 新建：`app/src/main/java/com/itskxi/money/ui/accounts/CardWheel.kt`
  - 顶部以 private 常量记录了 `DESIGN.md` 第 7 节与 `design/prototypes/i-blue.html` 的转轮几何参数（±135dp / ±204dp、缩放 0.92 / 0.82、不透明度 0.75 / 0.40 等）。
  - 使用 `VerticalPager`（20,000 虚拟页、`PageSize.Fixed(cardHeight)`、`beyondViewportPageCount = 3`）实现循环转轮；无账户时仅居中显示 `AddAccountCard`，不循环也不显示位置点。
  - 右边缘位置指示点（仅对应账户，不含 Add account 卡），4dp → 15dp 高度及颜色用 `MoneyMotion.MEDIUM_MILLIS` 动画过渡，点击按最短环形路径滚动到对应卡。
  - 账户增删时通过跟踪 `cards.map { it.id }` 重新对齐虚拟页码，避免取模跳到错误卡片；切换页面时自动翻回正面。
- 新建：`app/src/main/java/com/itskxi/money/ui/accounts/AccountCard.kt`
  - `FlippableAccountCard`：3D 翻面容器（`rotationX` 0° → 180°，`MoneyMotion.FLIP_MILLIS` + `MoneyMotion.Decelerate`，`cameraDistance = 12f * density`），过 90° 切换背面并额外绕 X 轴旋转 180° 摆正；当前卡阴影比旁边卡明显。
  - `AccountCardFront`：优先使用 `rememberCoverBitmap` 绘制照片并叠加暗色竖向渐变遮罩（使用 `inkPrimary` 透明色与 `onAccent` 白字，无写死色值），否则绘制 `CardSkin.brush`；支持 `compact = true` 供编辑表单里的 60% 宽预览卡复用。
  - `AccountCardBack`：`bgSurface` 底、`1.5.dp` `borderStrong` 边框，紧凑纵向排布（顶行图标/标题/编辑/Flip back、32sp 余额、本月流入流出两栏、`Add / Transfer / Adjust` 三个 42dp 高按钮），按 360dp 宽机型的约 206dp 卡高核算了内容高度（约 151dp）。
  - `AddAccountCard`：`1.5.dp` 虚线边框、`bgAccentSoft` 圆形加号、`Add account` 标题与副标题，不可翻面。
- 新建：`app/src/main/java/com/itskxi/money/ui/accounts/AccountEditorSheet.kt`
  - `AccountEditorSheet`（`ModalBottomSheet`）与可复用的 `AccountEditorContent`（供预览与截图测试直接渲染）。
  - 支持新增与编辑两种模式：60% 宽实时预览卡、名称输入（限 `ACCOUNT_NAME_MAX`）、6 个类型芯片（新增模式下未手选卡面时跟随 `type.defaultSkin`）、6 个预设卡面色块＋`Photo` 格子（`PickVisualMedia(ImageOnly)`）、末四位、期初余额（仅新增）、`Count in Total assets` 开关、`Save`（受 `AccountDraft.problems()` 和 `parseAmountSen` 控制）、编辑模式底部的 `Archive account`＋二次确认对话框。
  - 封装了 `rememberImagePickerLauncher`：在 `@Preview` 无 `LocalActivityResultRegistryOwner` 时安全降级为空操作，避免预览报错。
- 新建：`app/src/main/java/com/itskxi/money/ui/accounts/AdjustBalanceDialog.kt`
  - 调整余额对话框：预填 `amountInputText(card.balanceSen)`（`hideAmounts == true` 时留空），按账户币种显示 `RM` 或 `S$` 前缀，实时显示 `Adjustment +RM ...` / `No change` / `Enter an amount like 120.50`。
- 修改：`app/src/main/res/values/strings.xml`
  - 仅在 `<!-- Accounts (task 008). -->` 段落末尾追加本任务所需英文字符串，未改动任何已有条目。
- 新建：`app/src/test/java/com/itskxi/money/ui/accounts/AccountsScreenshotTest.kt`
  - 使用 `createComposeRule()`（`v2`）＋ Robolectric NATIVE ＋ Roborazzi，使用任务第 7 节指定的虚构数据，截取 `accounts-wheel`、`accounts-flipped`、`accounts-hidden`、`accounts-empty`、`accounts-editor` 共 5 张图。

## 2. 做过的假设与取舍
1. **无写死颜色的暗色遮罩与浅色卡面药丸**：照片卡面的暗色可读性遮罩使用 `colors.inkPrimary`（不同透明度）而非写死 `Color.Black`，白字/半透明白底药丸使用 `colors.onAccent`；浅色卡面（`CardSkin.Gold`、`CardSkin.Silver`）仿照原型适当提高药丸背景不透明度（0.45 / 0.50）以保证对比度。
2. **Total assets 卡片圆角与眼睛按钮**：使用 `MoneyRadius.Card`（18dp，接近原型的 16px）；把 48dp×48dp 的 `IconButton` 叠放在英雄卡右上角、文字区右侧留 52dp 内边距，既满足 ≥48dp 触控区要求，又不会把卡片高度撑出 `MoneySize.AssetsBlock`（69dp）。
3. **新增表单的名称空值提示时机**：新增表单刚打开时 `name` 为空，未在用户输入前直接标红，而是 `Save` 按钮保持禁用；一旦用户编辑并清空名称后才展示 `Enter a name` 错误提示，观感更清爽。
4. **编辑模式封面同步**：`AccountsScreen` 只保存 `editingAccountId` 并从 `state.cards` 实时查找 `AccountCardUi`，这样在编辑表单里点击 `Photo` 或 `Remove photo` 触发 `onChangeCover` / `onRemoveCover` 后，表单顶部的预览卡和 `Remove photo` 按钮会立即同步刷新，且不丢失表单内尚未保存的文字修改。
5. **归档确认按钮颜色**：按 `DESIGN.md` 第 2 节“唯一的红色（`swipeDelete`）只在删除时出现”的原则，归档只是移出转轮并保留账本历史，因此确认按钮使用了 `colors.accentInk` 而非红色。
6. **位置指示点触控区**：目前指示点按原型视觉宽度 `4.dp` 绘制并附带点击和无障碍描述，没有把右侧背景胶囊撑宽以免遮挡卡片边缘；如果真机手感偏细，后续可以把单个点的不可见点击区拓宽到 `14.dp`（卡片右侧有 16dp 留白）。
7. **截图测试的 `accounts-editor`**：由于 `ModalBottomSheet` 在 Robolectric 中位于独立的 Dialog 窗口，直接用 `onRoot().captureRoboImage` 通常截不到弹出层，因此按任务第 7 节建议把表单主体抽成了独立的 `AccountEditorContent`，在 `accountsEditor` 测试中直接放进 `Surface` 截图。

## 3. 需要 Claude 重点留意与实测确认的地方
1. **转轮滑动方向与页面偏移补偿**：
   - `CardWheel.kt` 使用 `pageOffset = (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction`，并用 `translationY = targetY - pageOffset * cardHeightPx` 抵消 `VerticalPager` 的线性页面间距。
   - 理论上往上滑时 `currentPageOffsetFraction` 朝正方向变化，`page + 1`（下一张卡）会从 `+135dp` 向上移动到 `0dp`。请在模拟器/真机及截图里实际确认上下滑动方向、卡片叠放层级（`zIndex`）以及点按旁边卡片时的滚动与点击命中是否准确。
2. **3D 翻面方向与背面文字方向**：
   - `FlippableAccountCard` 外层做 `rotationX` 从 `0f` 到 `180f`（`cameraDistance = 12f * density`），过 `90f` 后切换背面并对背面额外做 `rotationX = 180f`。请在真机/截图 `accounts-flipped` 中确认翻面动画是否确为“下边缘先朝屏幕外抬起”的由下往上翻，且背面文字与按钮完全摆正、无上下颠倒或点击错位。
3. **360dp 窄屏下卡片背面高度**：
   - 卡片背面已按 360dp 宽（卡高约 206.8dp）压紧内边距与行距，但在系统字体放大（`fontScale > 1.0`）时仍建议在截图或真机上检查是否有文字被裁切。
4. **负数小数键盘输入**：
   - `AccountEditorSheet.kt`（期初余额）和 `AdjustBalanceDialog.kt` 使用了 `KeyboardType.Decimal`。在部分 Android 输入法（含 Samsung 键盘）上，Compose 的 `KeyboardType.Decimal` 可能不显示负号 `-`（Compose 暂未单独暴露 `TYPE_NUMBER_FLAG_SIGNED`）。如真机无法输入负号，可能需要改用 `KeyboardType.Text`（配合 `parseAmountSen` 校验）或增加正负切换按钮。
5. **隐藏金额状态下的调整余额差额显示**：
   - 任务第 5 节要求在 `hideAmounts == true` 时输入框留空，并在下方实时用 `formatMoney(差额, signed = true)` 显示差额；注意一旦用户输入真实余额，实时差额会间接推算出原本隐藏的余额，如后续希望在隐藏模式下也遮挡差额可再调整。
6. **截图测试验证**：
   - `accountsFlipped` 和 `accountsHidden` 通过 `ACTIVE_CARD_TEST_TAG` 点击当前卡并调用 `mainClock.advanceTimeBy(MoneyMotion.FLIP_MILLIS + 100L)` 与 `waitForIdle()`。由于本地未运行 Gradle，请 Claude 编译并跑 `recordRoborazziDebug` 检查 5 张截图及 `AccountsScreenshotTest` 全部通过。
