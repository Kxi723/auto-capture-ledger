# 任务 014 报告：借还款（IOUs）画面

## 改动的文件

### 新建
- `app/src/main/java/com/itskxi/money/ui/ious/IouPeopleList.kt`：人员列表画面（顶栏、两格汇总条、open 人员卡片、默认收起 / 无 open 时默认展开的 `Settled (N)` 折叠区、空状态）及共享日期/类型文案 helper 与 `@Preview`。
- `app/src/main/java/com/itskxi/money/ui/ious/IouTimeline.kt`：单人聊天式时间线画面（顶栏含姓名与余额副标题、`Edit` 按钮、左右气泡列表默认锚定底部且新增后滚到底部、空状态、底部主次双按钮）与 `@Preview`。
- `app/src/main/java/com/itskxi/money/ui/ious/IouFormSheet.kt`：`ModalBottomSheet` 包装与可单独截图的 `IouFormContent`（新建 / 从人打开 / 编辑三种标题与类型选择器、已有人员过滤标签、`Full amount` 快捷填入、`From`/`To` 账户选择含已封存账户保留、时间选择、备注、`Save`/`Delete`、`imePadding`）与 `@Preview`。
- `app/src/main/java/com/itskxi/money/ui/ious/IouPersonSheet.kt`：`ModalBottomSheet` 包装与可单独截图的 `IouPersonSheetContent`（改名、`Merge into another person` 折叠列表与二次确认框、无记录时的 `Remove person`）与 `@Preview`。
- `app/src/test/java/com/itskxi/money/ui/ious/IousScreenshotTest.kt`：9 张 Roborazzi 截图测试（`ious-list`、`ious-empty`、`ious-person`、`ious-person-owe`、`ious-form-new`、`ious-form-repay`、`ious-form-edit`、`ious-person-edit`、`ious-hidden`）。

### 修改
- `app/src/main/java/com/itskxi/money/ui/ious/IousScreen.kt`：替换占位实现，保持原函数签名，用 `AnimatedContent` 做列表与时间线的淡入横移切换并缓存离开页的人员数据，管理新增/编辑表单和编辑人员两个底部弹窗。
- `app/src/main/java/com/itskxi/money/ui/accounts/AccountsScreen.kt`：底部新增半透明 `IousDockBar`（`loading` 时不显示），并加大卡片列表底部留白；预览数据补充 `iouTotals`。
- `app/src/main/java/com/itskxi/money/ui/accounts/AccountCardList.kt`：新增带默认值的 `bottomInset` 参数，使最后一张 `Add account` 卡片能完全滚出底部 IOUs 细栏上方。
- `app/src/main/res/values/strings.xml`：仅在 `<!-- IOUs (task 014). -->` 段落末尾追加 `ious_` 前缀字符串，未改动已有词条。
- `app/src/test/java/com/itskxi/money/ui/accounts/AccountsScreenshotTest.kt`：仅在 `sampleAccountsState` 中加入 `iouTotals`。

## 假设与取舍
1. **空状态不展示全零汇总条**：当 `open` 和 `settled` 都为空时，人员列表仅显示顶栏、居中 `No IOUs yet` 和 `Add an IOU` 按钮，避免冗余的 `RM 0.00` 汇总条。
2. **`Full amount` 仅在新建模式（从某人打开且 `!hideAmounts`）显示**：编辑已有记录时，`person.balanceSen` 已经包含当前这笔记录本身，`settlingAmount` 对应的是剩余差额而非本笔全额，因此编辑模式下隐藏 `Full amount` 避免误解。
3. **表单类型分段标签统一采用动作语义**：`Lend`、`Borrow`、`They paid back`、`I paid back`，与时间线底部按钮文案一致，避免 `COLLECT` 和 `REPAY` 都叫 `Paid back` 导致在编辑模式的 2×2 网格中分不清方向。
4. **编辑已封存账户记录时的账户选择**：当被编辑的记录原账户不在活跃 `accounts` 列表中时，保留 `editing.accountId` 与 `editing.accountName` 显示，且不阻断保存；如果存在其他活跃账户，点击仍可改选。
5. **时间线锚定底部实现**：在 `LazyColumn` 末尾放一个 1dp `bottom-anchor` 项，首次进入时 `scrollToItem(entries.size)`，条数增加时 `animateScrollToItem(entries.size)`；内容不足一屏时 Compose 会自动夹紧到顶部，不会把顶部气泡顶出屏幕。
6. **截图稳定性**：`IouFormContent` 提供了可选的 `initialOccurredAt` 参数（默认仍取当前时间），截图测试传入 `2026-12-18 12:30`，避免 `entryDateTimeLabel` 随运行日期变化输出 `Today`/`Yesterday`。

## 风险与需 Claude 留意的点
1. **未执行编译与截图测试**：按规则未运行任何 Gradle 命令，请 Claude 编译并运行单元测试与 `recordRoborazziDebug`，核对 `AccountsScreenshotTest`（底部细栏与列表留白）和 `IousScreenshotTest` 的 9 张截图。
2. **账户页底部细栏与 `AccountsScreenshotTest.accountsScrolled`**：`accountsScrolled` 会向上滑动 300px，底部新增了 48dp 半透明 `IousDockBar`，建议检查截图中卡片从细栏下方滚过的视觉效果是否符合预期。
3. **已结清人员的头像配色**：未结清人员用 `bgAccentSoft` / `accentInk`，已结清人员略微降调为 `bgSubtle` / `inkSecondary`；如希望两者头像完全一致，可在 `IouPeopleList.kt` 的 `IouPersonCard` 里去掉 `settled` 分支。
4. **编辑已有记录时的 `hideAmounts`**：目前编辑模式仍预填原金额方便修改；仅在从 `They paid back` / `I paid back` 新建时遵循 `hideAmounts` 留空并隐藏 `Full amount`。如果希望隐藏模式下编辑也不回显金额，可再收紧。
5. **键盘弹出与 `ModalBottomSheet`**：表单和人员编辑弹窗正文都加了 `verticalScroll` + `imePadding()` + `navigationBarsPadding()`，实机上建议确认在 S24 软键盘弹起时底部 `Save` 按钮可顺畅滚出。
