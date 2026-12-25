# 任务 023 报告：导出弹窗和常用分类

## 改动的文件
- 修改 [ExportSheet.kt](file:///C:/Code/money-manager/app/src/main/java/com/itskxi/money/ui/export/ExportSheet.kt)：替换占位实现，保留 `ExportSheet(state: ExportUiState, actions: ExportActions)` 签名，拆出可单独截图的 `ExportContent(state, actions, modifier)`，包含标题、`Excel | CSV` 分段切换、四行期间单选（含 `MoneyIcons.Check`、`selected` 语义、`Role.RadioButton`）、条数提示、`LinearProgressIndicator` 与 `Export` 主按钮，并附 KDoc 和三个 `@Preview`。
- 新建 [SuggestionRow.kt](file:///C:/Code/money-manager/app/src/main/java/com/itskxi/money/ui/add/SuggestionRow.kt)：实现横向滚动的常用分类芯片行，15dp 图标 + 名称、视觉胶囊高 36dp、触控区高 40dp（整行高 40dp，不超过 44dp）、6dp 间距、无标题文字、行 `contentDescription` 为 `Suggested categories`、点击已选中项不触发 `onSelect`，附 KDoc 和 `@Preview`。
- 修改 [AddEntryScreen.kt](file:///C:/Code/money-manager/app/src/main/java/com/itskxi/money/ui/add/AddEntryScreen.kt)：仅在 `CategoryGrid(` 之前插入一处 `if (state.suggestions.isNotEmpty()) { SuggestionRow(...) }`，点击时与 `CategoryGrid` 一致先 `focusManager.clearFocus()` 再调用 `actions.onSelectCategory(id)`；其余代码未动。
- 修改 [strings_export.xml](file:///C:/Code/money-manager/app/src/main/res/values/strings_export.xml)：仅在末尾追加 `export_*`（含 `plurals` 资源 `export_entries_count`）和 `add_suggestions_cd`。
- 新建 [ExportScreenshotTest.kt](file:///C:/Code/money-manager/app/src/test/java/com/itskxi/money/ui/export/ExportScreenshotTest.kt)：截取 `export-excel`、`export-empty`、`export-busy`。
- 新建 [SuggestionScreenshotTest.kt](file:///C:/Code/money-manager/app/src/test/java/com/itskxi/money/ui/add/SuggestionScreenshotTest.kt)：截取整页 `AddEntryScreen` 的 `add-suggestions`（4 个推荐，选中 `Meals`）。

## 取舍与假设
1. **芯片触控高度（40dp）与整行高度上限（44dp）**：Material 3 默认的 `minimumInteractiveComponentSize()` 会把组件撑到 48dp，超过任务要求的行高上限 44dp。因此改为外层可点击 `Box` 使用 `defaultMinSize(minHeight = 40.dp)` 包裹内部 36dp 视觉胶囊，既保证可点击高度 ≥ 40dp，又使整行高度严格保持 40dp（≤ 44dp）且视觉胶囊间距精确为 6dp。
2. **已选中推荐芯片点击行为**：保持 `clickable` 的 `enabled = true`（不标为禁用态），在回调中用 `if (!isSelected) onSelect(option.id)` 拦截，避免无障碍读成“已禁用”或影响测试里的 `assertIsEnabled()` / `performClick()`。
3. **导出 `busy` 状态交互**：导出写入期间将格式切换和期间单选的 `enabled` 设为 `!state.busy`，防止写入中途误改选项；弹窗的 `onDismissRequest` 保持直接透传 `actions.onDismiss`。
4. **条数为 `null`（统计中）时的占位**：`state.entries == null` 时用与小字行高相同的 `Spacer(Modifier.height(18.dp))` 占位，避免刚打开弹窗读出数量时下方按钮跳动，同时不产生空文本语义节点。
5. **按钮禁用态颜色**：主按钮禁用态显式指定 `disabledContainerColor = colors.bgSubtle` 与 `disabledContentColor = colors.inkMuted`，保持纯蓝色系设计令牌，避免 Material 3 默认的灰阶半透明底色。
6. **期间列表视觉样式**：四行单选放进一个带 `1.dp` `borderHairline` 边框和 `MoneyRadius.Tile` 圆角的容器里，行间用 `HorizontalDivider`，选中行用 `bgAccentSoft` 底色 + `accentInk` 文字与 `MoneyIcons.Check`，无额外分组标题或装饰。

## 需 Claude 留意的风险
1. **`ExportScreenshotTest.exportBusy` 的时钟推进**：因为不确定进度条 `LinearProgressIndicator` 含无限动画，`exportBusy()` 里设了 `compose.mainClock.autoAdvance = false` 并调用 `advanceTimeBy(450L)` 后截屏，防止 `waitForIdle()` 阻塞并确保进度条处于可见滑行位置。请在跑 Roborazzi 时确认该用例能稳定出图且进度条清晰可见。
2. **`ExportSheet` 选中行背景色**：如果审查截图后希望四行期间列表更素净（选中行保持 `bgSurface` 白底，只靠右侧 `MoneyIcons.Check` 和 `accentInk` 文字区分），可把 `PeriodRadioList` 的行背景改为统一 `colors.bgSurface`。
3. **未在本地编译或跑测试**：按规则未执行任何命令，请由 Claude 负责编译、单元测试与 Roborazzi 截图验证。
