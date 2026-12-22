# 任务 018 报告：分类管理（Categories）

## 改动的文件
1. 修改：`app/src/main/java/com/itskxi/money/ui/categories/CategoriesScreen.kt`
   - 保留 `CategoriesScreen(state: CategoriesUiState, actions: CategoriesActions, modifier: Modifier = Modifier)` 签名。
   - 实现大类列表（`selected == null`）：顶栏（返回、标题 `Categories`、右侧 `Plus`）、`Spending | Income` 分段切换、单张大卡片内嵌 `ReorderColumn`（56dp 行高、34dp 圆形图标、分类名、右侧子分类数量、48dp 宽的三横线拖动把手）、默认收起的 `Archived (N)` 折叠区（每行含低对比图标、名称和 `Restore` 按钮）。
   - 实现单一大类详情（`selected != null`）：顶栏（返回、30dp 圆形图标加分类名、右侧 `Edit` 按钮）、大类本身已归档时的提示横幅与 `Restore`、单张大卡片内嵌 `ReorderColumn`（52dp 行高、仅显示名称和拖动把手）与底部不参与排序的 `Add subcategory` 行、默认收起的 `Archived (N)` 折叠区。
   - 使用与 `IousScreen.kt` 相同的 `AnimatedContent` 短淡入加横移切换，并缓存最近打开的 `CategoryItemUi`，保证 `selected` 变为 `null` 时离开的详情页不会变白。
   - 附列表与详情两个 `@Preview`。
2. 新建：`app/src/main/java/com/itskxi/money/ui/categories/CategoryEditSheet.kt`
   - 提供 `CategoryEditSheet`（`ModalBottomSheet`）与可单独截图的 `CategoryEditContent`。
   - 标题根据新增/编辑与大类/子分类显示 `New category`、`New subcategory`、`Edit category`、`Edit subcategory`。
   - 名称输入框限制为 `CATEGORY_NAME_MAX` 字、`KeyboardCapitalization.Words`；`Save` 按钮在 `cleanCategoryName(name) != null` 时可用，按下后调用回调并关闭表单。
   - 仅大类显示 6 列图标网格（`CATEGORY_ICON_KEYS`），每格 44dp 圆形，选中态 `accent`/`onAccent`，未选中态 `bgSubtle`/`inkSecondary`，新增默认 `tag`，设置 `contentDescription = key` 与 `selected` 语义。
   - 仅编辑未归档分类时显示 `Archive`（`inkSecondary`）与说明文字 `Old entries keep it. You can restore it later.`；若归档的是当前正在查看的大类，归档后同时调用 `actions.onBack()` 返回列表。
   - `imePadding()` 位于 `verticalScroll(...)` 之前，确保软键盘弹出时仍可滚动到 `Save`。
   - 附新增大类、编辑大类、编辑子分类三个 `@Preview`。
3. 修改：`app/src/main/res/values/strings_categories.xml`
   - 仅追加以 `categories_` 开头的英文文案。
4. 新建：`app/src/test/java/com/itskxi/money/ui/categories/CategoriesScreenshotTest.kt`
   - 覆盖要求的 6 张截图：`categories-list`、`categories-income`、`categories-detail`、`categories-new`、`categories-edit`、`categories-edit-sub`。

未改动任何 Claude 已准备好的只读文件，未改动依赖，也未运行任何命令。

## 假设与取舍
- **子分类数量统计**：大类列表行右侧的数字只统计活跃子分类（`item.children.size`），不含已归档子分类，为 0 时不显示。
- **点击区域拆分**：在可排序行中，将 `clickable` 放在左侧内容区、把 `ReorderColumn` 传入的 `handle` 放在右侧 48dp 宽的拖动把手上（尺寸修饰符写在 `handle` 之前以保证触摸范围完整覆盖 48dp × 行高）。这样轻点拖动把手不会误触打开分类，且 TalkBack 焦点与无障碍操作（`Move up` / `Move down`）职责清晰。
- **已归档行可点击**：
  - 大类列表的 `Archived` 折叠区里，点击归档大类的名称区域可进入其详情页（与详情页顶部 `This category is archived` 横幅呼应），点击右侧 `Restore` 直接恢复。
  - 详情页的 `Archived` 折叠区里，点击归档子分类的名称区域可打开编辑表单改名（此时不显示 `Archive` 按钮），点击 `Restore` 直接恢复。
- **图标网格未加额外标题**：遵循“不要加本文件以外的提示文字或装饰”的要求，名称输入框下方直接排 6 列图标圆格，保持表单紧凑干净。
- **卡片内分隔线与拖动阴影**：每行底部用 `HorizontalDivider`（左右缩进 16dp，对齐 `MeScreen.kt` 卡片风格）；拖动中的行隐藏自身分隔线并呈现 `bgSurface`、`MoneyRadius.Tile` 圆角与 6dp 淡阴影，不缩放。

## 需要 Claude 留意的风险点
1. **编译与截图校验**：按规则未执行 Gradle 编译或 Roborazzi 录图，请 Claude 编译并跑 `CategoriesScreenshotTest` 检查布局与视觉间距（尤其是 `categories-edit` 在 384×832 屏上 5 行图标 + `Save` + `Archive` 的整体高度与留白）。
2. **拖动到卡片首尾时的阴影裁切**：外层大卡片用了 `clip(RoundedCornerShape(MoneyRadius.Card))`，拖动中间行时阴影完整可见，拖到最顶或最底行时贴近卡片外边缘的阴影会被卡片圆角裁掉（内部一侧仍可见）。如果真机体验希望拖动行投影越出卡片外框，可去掉外层卡片的 `clip` 并让首尾普通行自己处理圆角，或保持现状以维持边框整齐。
3. **归档当前大类时的 `onBack` 时序**：编辑正在查看的大类并点 `Archive` 时，代码依次调用 `actions.onSetArchived(category.id, true)`、`actions.onBack()`，再关闭表单。由于 `CategoriesRoute` 里 `onBack` 读取 `rememberUpdatedState(state.selected != null)`，触发时 `state.selected` 仍非空，会调用 `viewModel.select(null)` 回到列表而不误退回 Me 页；建议在真机/单测中顺带确认快速双击时无竞态。
