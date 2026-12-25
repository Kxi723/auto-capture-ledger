# 任务 024 报告：分账（Split bill）和还钱（Paid back）弹窗

## 改动的文件
- 新建 `app/src/main/java/com/itskxi/money/ui/split/PersonAdder.kt`：横向滚动的选人芯片（含 `+ New` 展开输入框）、共用的 `NewPersonInputRow`（`internal`）和圆形首字母头像 `PersonAvatar`（`internal`）。
- 替换 `app/src/main/java/com/itskxi/money/ui/split/SplitSheet.kt`：保留 `SplitSheet(state, hideAmounts, actions)` 签名，拆出可单独截图的 `SplitContent`，包含总额标题行、固定 `Me` 行、可编辑金额的成员行、`Split equally`、选人区、超额提示、`Save` 和 `Undo split`。
- 替换 `app/src/main/java/com/itskxi/money/ui/split/PaidBackSheet.kt`：保留 `PaidBackSheet(people, hideAmounts, onPick, onDismiss)` 签名，拆出 `PaidBackContent`，稳定排序将欠钱的人排在前面，底部提供 `Someone new` 展开输入。
- 追加 `app/src/main/res/values/strings_split.xml`：仅追加 13 条以 `split_` 开头的英文文案，未改动原有条目。
- 新建 `app/src/test/java/com/itskxi/money/ui/split/SplitScreenshotTest.kt`：覆盖 `split-new`、`split-equal`、`split-fixed`、`split-too-much`、`paid-back`、`paid-back-new` 6 张截图。
- 新建 `reports/024-split-sheets.md`。

未改动任务列表之外的任何文件，未执行任何命令。

## 假设与取舍
1. **分账行金额输入框采用 `BasicTextField`**：每行金额框约 `112.dp` 宽；Material 3 的 `OutlinedTextField` 左右默认内边距较大，在 `112.dp` 内放 `RM` 前缀和右对齐数字容易裁切。改用 `BasicTextField` + 自定义 `decorationBox`（`bgCanvas` 底色、聚焦时 `1.5.dp` `accent` 边框、高至少 `40.dp`），既干净紧凑，又能点击整个框聚焦。
2. **金额聚焦与状态同步**：
   - 仅在真正修改文字（`updated.text != displayedValue.text`）时才调用 `onSetAmount`，避免仅点击未聚焦的平分行（移动光标）就误把它锁定成 `fixed = true`，也避免含千分位逗号的金额（如 `1,234.50`）在刚点入时被同帧的光标事件写回逗号。
   - 聚焦时使用 `amountInputText(row.amountSen)` 初始化草稿并将光标放在末尾（金额为 0 时置空）；编辑中始终渲染本地 `TextFieldValue`，不被 `SplitUiState` 更新打断光标；点 `Split equally`、`Save`、`Undo split` 或移除行时会先 `clearFocus()`，确保未提交的焦点草稿立刻回落到最新状态。
   - 输入 `0`（如 `"0"`）也会通过 `onSetAmount(0L)` 传给 ViewModel，使 `SplitProblem.AmountMissing` 正常禁用 `Save`；清空文字传 `null` 恢复平分。
   - `hideAmounts` 为 `true` 时，输入框不可编辑并只显示 `****`（不重复显示 `RM` 前缀，与 `formatMoney` 一致）。
3. **新增人名输入框的自动聚焦**：点 `+ New` 芯片或 `Someone new` 展开输入框时自动 `requestFocus()`（并用 `try/catch(IllegalStateException)` 防止快速收起时的偶发竞态）。当 `people` 为空直接显示输入框时，不强制抢焦点，避免用户在分账时点完最后一个已有的人后键盘突然弹出，也让 `paid-back-new` 截图保持干净无光标噪音。
4. **`NewPersonInputRow` 使用 `placeholder` 而非浮动 `label`**：行内紧挨右侧 `Add` 按钮，用 `placeholder`（`"Name"`）可以让输入框与右侧 `52.dp` 高的 `Add` 按钮自然垂直居中对齐，不需要像 `IouFormSheet` 那样额外补顶部偏移。
5. **头像尺寸与色调**：`SplitSheet` 按要求统一用 `28.dp` 圆形首字母头像（`Me` 用 `bgSubtle` + `inkSecondary`，其他人用 `bgAccentSoft` + `accentInk`）；`PaidBackSheet` 行高 `52.dp` 且无输入框，头像用 `32.dp`（与 `IouPersonSheet` 的合并列表一致），底部的 `Someone new` 左侧 `+` 图标也放在 `32.dp` 的 `bgSubtle` 圆底里，整列垂直对齐。
6. **截图 `split-new` 的样例数据**：按「还没有人加入分账」理解为 `rows` 为空但 `people` 有可点选的芯片，用来展示初始分账界面；`people` 为空时直接展开输入框的效果由 `paid-back-new` 截图覆盖。

## 风险与需 Claude 留意的地方
1. **未执行编译与截图测试**：按规则未运行 Gradle，请 Claude 编译并跑 `SplitScreenshotTest`（`recordRoborazziDebug`），核对 6 张截图的排版、间距与字号是否符合预期。
2. **金额输入聚焦体验**：建议在真机上测一下点击平分行 → 改数字 → 清空恢复平分 → 点 `Split equally` 的连贯体验，特别是 `TextRange(initial.length)`（光标在末尾）与全选 `TextRange(0, initial.length)` 哪种更顺手。
3. **`PaidBackSheet` 滚动到展开的输入框**：当 `people` 列表很长、用户在底部点 `Someone new` 展开输入框并弹出键盘时，`imePadding()` 在 `verticalScroll` 之前已保证可滚动；如希望展开后自动把输入框滚到可见区域，可按需补一个 `BringIntoViewRequester` 或 `scrollState.animateScrollTo(scrollState.maxValue)`。
4. **`loading` 占位高度**：`SplitContent` 在 `state.loading` 时保持 `320.dp` + `navigationBarsPadding()`，请确认与真实打开弹窗后的初始高度大致匹配、无明显跳动。
