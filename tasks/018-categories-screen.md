# 任务 018：分类管理（Categories）

## 背景
从 Me 页点 `Categories` 进来，可以新增、改名、换图标、拖动排序、归档分类。规格见 `docs/DESIGN.md` 第 1 至 4 节。**数据、逻辑和拖动排序已经由 Claude 写好并测试过**，你只负责画面：读 `CategoriesUiState`，调用 `CategoriesActions`。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰，同一个信息不要重复出现。
- 只用蓝色系设计令牌。界面只有英文，不用 emoji。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/categories/CategoriesViewModel.kt` | `CategoriesUiState`（`loading`、`kind`、`active`、`archived`、`selected`）、`CategoryItemUi`（`children`、`archivedChildren`、`archived`） |
| `ui/categories/CategoriesRoute.kt` | `CategoriesActions`：`onBack`、`onSetKind`、`onOpen`、`onAdd(parentId 或 null, name, iconKey)`、`onUpdate`、`onSetArchived`、`onReorder`。系统返回键已处理 |
| `ui/categories/ReorderColumn.kt` | `ReorderColumn(...)`：可拖动排序的列表，**直接使用**，把传入的 `handle` 放在每行的拖动把手上（点击范围至少 44dp），不要另写拖动逻辑 |
| `domain/CategoryRules.kt` | `CATEGORY_NAME_MAX`、`cleanCategoryName`、`CATEGORY_ICON_KEYS` |
| `ui/ious/`、`ui/recurring/` | **样式参考**：顶栏、卡片、折叠区、表单、画面切换（`IousScreen.kt` 的 `AnimatedContent` 写法）。新画面要看起来是同一套。里面的 private 函数请在自己的文件里另写 |

这些 API 不够用时，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`ui/categories/CategoriesScreen.kt`（现在是占位）。**保留签名** `fun CategoriesScreen(state: CategoriesUiState, actions: CategoriesActions, modifier: Modifier = Modifier)`。
2. 新建（放在 `ui/categories/` 下）：例如 `CategoryEditSheet.kt`。
3. 修改：`app/src/main/res/values/strings_categories.xml`，只追加，名称以 `categories_` 开头。
4. 新建：`app/src/test/java/com/itskxi/money/ui/categories/CategoriesScreenshotTest.kt`、`reports/018-categories-screen.md`。

---

## 画面

### A. 大类列表（`selected == null`）
- 顶栏：返回箭头、标题 `Categories`、右侧 `Plus`（新增大类）。
- 顶栏下面是分段切换 `Spending | Income`（`onSetKind`），样式和其他表单的分段切换一样。
- 一张大卡片里放 `ReorderColumn`，行高 56dp，行之间一条细线：34dp 圆形图标（`bgAccentSoft` 底、`accentInk`）、分类名（14.5sp SemiBold）、右边小字子分类数量（只写数字，`inkMuted`，没有就不写）、最右是拖动把手。
- 拖动把手：三条短横线（用 `Canvas` 或三个小 `Box` 画，`inkMuted`，约 16dp 宽），`contentDescription` 是 `Drag to reorder`。
- 正在拖动的行：`bgSurface` 底、淡阴影、圆角，不要放大。
- 点一行调用 `onOpen`。
- `archived` 不为空时，下面有折叠区 `Archived (2)`，默认收起。每行是图标、名字（降低对比）、右边文字按钮 `Restore`。

### B. 一个大类（`selected != null`）
- 顶栏：返回箭头、图标加名字、右侧 `Edit` 图标按钮（打开 C，编辑这个大类）。
- 一张大卡片：`ReorderColumn` 列出 `children`，行高 52dp：名字、拖动把手（子分类不重复画图标）。点一行打开 C 编辑这个子分类。最后一行是 `Plus` 加 `Add subcategory`（`accentInk`，不参与排序）。
- `archivedChildren` 同样用折叠区加 `Restore`。
- 大类本身已归档时，卡片上方有一行 `This category is archived` 和 `Restore`。
- 从列表进入和返回用短的淡入加横移；`selected` 变 null 时，离开的画面不能变成空白。

### C. 新增或编辑（`ModalBottomSheet`，正文拆成可单独截图的 `CategoryEditContent`）
1. 标题：`New category`、`New subcategory`、`Edit category`、`Edit subcategory`。
2. 名称输入框，最多 `CATEGORY_NAME_MAX` 字，`KeyboardCapitalization.Words`。
3. 图标（只有大类显示）：`CATEGORY_ICON_KEYS` 的网格，每行 6 个，每格 44dp 圆形，选中的是 `accent` 底 `onAccent`，其他是 `bgSubtle` 底 `inkSecondary`。新增时默认 `tag`。每格的 `contentDescription` 用图标 key，并设置 `selected` 语义。
4. 主按钮 `Save`：`cleanCategoryName(name) != null` 才可按，按了关闭表单。
5. 编辑时下面有文字按钮 `Archive`（`inkSecondary`），小字 `Old entries keep it. You can restore it later.`。按了调用 `onSetArchived(id, true)` 并关闭；如果归档的是正在看的大类，接着调用 `onBack` 回到列表。已归档的分类不显示这一项。
6. 键盘弹出时要能滚动到 `Save`：`imePadding()` 放在 `verticalScroll` **之前**。

## 通用要求
- 整页可以滚动：`ReorderColumn` 要放在 `Column` 加 `verticalScroll` 里，**不要**放进 `LazyColumn`。
- 所有文字写进 `strings_categories.xml`，没有写死的颜色，图标按钮要有 `contentDescription`，可点击的地方至少 40dp 高。
- 画面级 Composable 写 KDoc 和 `@Preview`（虚构数据）。不新增依赖。

## 截图测试
参考 `ui/ious/IousScreenshotTest.kt`。截：`categories-list`（含 Archived）、`categories-income`、`categories-detail`、`categories-new`、`categories-edit`、`categories-edit-sub`。图片存到 `build/outputs/roborazzi/<名称>.png`。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 所有操作通过 `CategoriesActions` 回调。
3. 有 KDoc、`@Preview` 和截图测试。
4. 报告写明：改动的文件、取舍、不确定的地方。
