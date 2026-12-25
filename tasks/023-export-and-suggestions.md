# 任务 023：导出弹窗和常用分类

## 背景
两个小画面。**逻辑已经由 Claude 写好并测试过**，你只负责画面。规格见 `docs/DESIGN.md` 第 1 至 6 节。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰。
- 只用蓝色系设计令牌。界面只有英文，不用 emoji。

## 允许修改 / 创建的文件
1. 替换 `ui/export/ExportSheet.kt`，**保留签名** `fun ExportSheet(state: ExportUiState, actions: ExportActions)`。
2. 修改 `ui/add/AddEntryScreen.kt`：只加一处调用，见 B。
3. 新建 `ui/add/SuggestionRow.kt`。
4. 修改 `app/src/main/res/values/strings_export.xml`，只追加，名称以 `export_` 或 `add_suggestions_` 开头。
5. 新建 `app/src/test/java/com/itskxi/money/ui/export/ExportScreenshotTest.kt`、`app/src/test/java/com/itskxi/money/ui/add/SuggestionScreenshotTest.kt`、`reports/023-export-and-suggestions.md`。

其他文件（包括 `ui/export/ExportViewModel.kt`、`ExportRoute.kt`、`ui/add/AddEntryViewModel.kt`、`CategoryGrid.kt`）**只读**。

---

## A. 导出弹窗（`ModalBottomSheet`，正文拆成可单独截图的 `ExportContent(state, actions, modifier)`）
1. 标题 `Export`。
2. 分段切换 `Excel | CSV`（`onSetFormat`），样式和 `ui/categories/CategoriesScreen.kt` 的分段切换一样（在自己的文件里另写）。
3. 期间：四行单选 `This month`、`Last month`、`This year`、`Everything`（`onSetPeriod`），每行至少 48dp 高，选中的右边有 `MoneyIcons.Check`（`accentInk`），设 `selected` 语义和 `Role.RadioButton`。
4. 小字：`entries` 不为 null 时写 `214 entries`（用 `plurals`），是 0 时写 `No entries in this period`。
5. 主按钮 `Export`，`state.canExport` 才可按；`busy` 时在按钮上方显示细的 `LinearProgressIndicator`。

## B. 常用分类 `SuggestionRow(suggestions: List<CategoryOption>, selectedCategoryId: String?, onSelect: (String) -> Unit, modifier)`
- 一行可横向滚动的芯片，放在记一笔页面**分类网格的正上方**。每个芯片：15dp 图标（`MoneyIcons.byKey(iconKey)`）加名称，高 36dp，圆角胶囊，`bgAccentSoft` 底、`accentInk` 字；选中的是 `accent` 底 `onAccent` 字。间距 6dp。设 `selected` 语义。
- 没有标题文字。行的 `contentDescription` 是 `Suggested categories`。
- `AddEntryScreen.kt` 里，在 `CategoryGrid(` 之前加：`state.suggestions` 不为空时显示 `SuggestionRow`，`onSelect` 和 `CategoryGrid` 的 `onSelectCategory` 做同样的事（先 `focusManager.clearFocus()`）。除此之外不要改这个文件。
- 点已选中的芯片不做任何事（不要调用 `onSelect`）。

## 通用要求
- 可点击的地方至少 40dp 高（芯片可用 `minimumInteractiveComponentSize`，但行的高度不要超过 44dp），没有写死的颜色，不新增依赖，写 KDoc 和 `@Preview`（虚构数据）。

## 截图测试
参考 `ui/categories/CategoriesScreenshotTest.kt` 和 `ui/add/AddEntryScreenshotTest.kt`。截：`export-excel`、`export-empty`、`export-busy`、`add-suggestions`（整页 `AddEntryScreen`，4 个推荐，选中一个）。图片存到 `build/outputs/roborazzi/<名称>.png`。

## 验收标准
1. 只改动了上面列出的文件；2. 有 KDoc、`@Preview`、截图测试；3. 报告写明改动的文件、取舍、不确定的地方。
