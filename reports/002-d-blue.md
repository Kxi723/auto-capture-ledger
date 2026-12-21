# 任务 002 执行报告：浅蓝改版原型（风格 D）

## 一、文件改动清单

仅新建了任务指定的 2 个文件，未修改或新增任何其他文件：

1. `design/prototypes/d-blue.html` — 单个独立 HTML 原型（纯原生 HTML/CSS/JS，无外部资源，体积约 55 KB，远低于 200 KB 上限）。
2. `reports/002-d-blue.md` — 本报告。

---

## 二、三套纯蓝配色完整色值规范

全部控制在纯蓝色相区间（无青绿、蓝绿、薄荷色调），且主按钮白字、正文、次要文字与待确认徽章均满足 WCAG AA（≥ 4.5:1）对比度。在「我的 → 主题配色」中切换后通过根节点 `data-theme` 与 CSS 变量即时全局生效（并同步刷新统计图表配色与桌面端侧边色块）。

### 1. 晴空蓝（默认 `data-theme="sky"`）

| 角色 / CSS 变量 | 色值 | 说明 |
|---|---|---|
| 画布背景 `--bg-canvas` | `#F4F8FD` | 清爽浅蓝白底 |
| 桌面舞台 `--bg-stage` | `#E2ECF7` | 电脑端手机框外背景 |
| 卡片表面 `--bg-surface` | `#FFFFFF` | 纯白卡片/列表底 |
| 柔和容器 `--bg-subtle` | `#E9F2FC` | 图标圆底、键盘功能键 |
| 主色浅底 `--bg-accent-soft` / `--bg-accent-tint` | `#DFEEFD` / `#C7E0FB` | 选中态背景、AI 入口底色、非激活柱图 |
| 主色（按钮/选中）`--accent` | `#2F75CC` | 在 `#3B82D6` 基础上微调加深，使白字对比度达 4.64:1（满足 AA） |
| 亮晴空主色 `--accent-bright` | `#3B82D6` | 图表主色、色卡展示与电子钱包卡面起始色 |
| 按压态 `--accent-pressed` | `#235FA8` | 按钮按下态 |
| 主色文字 `--accent-ink` | `#2461AE` | 收入金额、导航激活文字（白底对比度 ~6.0:1） |
| 正文主文字 `--ink-primary` | `#142136` | 支出金额、标题（带极轻冷蓝调的深炭） |
| 次要文字 `--ink-secondary` | `#455975` | 副标题、标签 |
| 辅助文字 `--ink-muted` | `#586D8A` | 时间、账户小字、日期吸顶栏（对比度 ≥ 4.8:1） |
| 细分割线 `--border-hairline` / `--border-strong` | `#E2ECF7` / `#C6DAEF` | 列表分隔、边框 |
| 日历热力 1～5 级 `--heat-1`..`5` | `#EAF3FD` → `#CEE3FA` → `#99C4F5` → `#5C9CEB` → `#2F75CC` | 4～5 级配纯白文字 |
| 统计图 7 色 `--chart-1`..`7` | `#3B82D6`, `#6AA3E6`, `#1F59A6`, `#95BFF0`, `#5075B8`, `#B7D3F5`, `#7D95BD` | 同色系阶梯蓝 |

### 2. 粉蓝 + 海军蓝（`data-theme="navy"`）

| 角色 / CSS 变量 | 色值 | 说明 |
|---|---|---|
| 画布背景 `--bg-canvas` / 桌面舞台 `--bg-stage` | `#F5F8FC` / `#E0EAF5` | 柔和浅蓝底 |
| 表面 / 柔和容器 `--bg-surface` / `--bg-subtle` | `#FFFFFF` / `#EBF2FA` | 卡片与次级容器 |
| 粉蓝点缀 `--bg-accent-soft` / `--bg-accent-tint` / `--accent-bright` | `#DCEBFA` / `#A9CFF2` / `#A9CFF2` | 柔和粉蓝作为大面积轻点缀与柱图底色 |
| 海军蓝主色 `--accent` / `--accent-ink` | `#1E3A5F` | 主按钮、激活态、收入金额（白字对比度 ~11.5:1） |
| 按压态 `--accent-pressed` | `#142945` | 按钮按下态 |
| 正文 / 次要 / 辅助文字 | `#152842` / `#3C5370` / `#526885` | 沉稳海军蓝灰字系 |
| 分割线 `--border-hairline` / `--border-strong` | `#DEE8F4` / `#BBD3EC` | 细线与描边 |
| 日历热力 1～5 级 | `#EDF4FC` → `#D4E7F9` → `#A9CFF2` → `#5A8AC2` → `#1E3A5F` | 粉蓝过渡至海军蓝 |
| 统计图 7 色 | `#1E3A5F`, `#5483B8`, `#89B6E3`, `#315987`, `#A9CFF2`, `#7095BE`, `#C5DEF6` | 海军蓝至粉蓝渐变层次 |

### 3. 雾霾蓝（`data-theme="haze"`）

| 角色 / CSS 变量 | 色值 | 说明 |
|---|---|---|
| 画布背景 `--bg-canvas` / 桌面舞台 `--bg-stage` | `#F4F6F9` / `#E4E8EE` | 低饱和灰蓝画布 |
| 表面 / 柔和容器 `--bg-surface` / `--bg-subtle` | `#FFFFFF` / `#EAEFF5` | 卡片与图标底 |
| 浅雾蓝底 `--bg-accent-soft` / `--bg-accent-tint` | `#E3EBF5` / `#C7D6EA` | 选中态与软背景 |
| 主色 `--accent` / 雾霾亮色 `--accent-bright` | `#4E6FA3` / `#6A8BBF` | 按钮用 `#4E6FA3` 保证白字对比度达 5.09:1（AA），图表与色块保留 `#6A8BBF` |
| 按压态 / 主色文字 `--accent-pressed` / `--accent-ink` | `#3C5A89` / `#456596` | 稳重低饱和交互态 |
| 正文 / 次要 / 辅助文字 | `#1C2636` / `#4C5B70` / `#5D6C82` | 静谧蓝灰文字 |
| 分割线 `--border-hairline` / `--border-strong` | `#E2E7EF` / `#C9D3E0` | 低对比度边框 |
| 日历热力 1～5 级 | `#EEF2F7` → `#DAE3F0` → `#B4C6DF` → `#819EC8` → `#4E6FA3` | 静谧雾蓝阶梯 |
| 统计图 7 色 | `#6A8BBF`, `#4A6A9B`, `#8FAAD4`, `#36527D`, `#B1C4E2`, `#6F829E`, `#CBD7EA` | 灰蓝阶梯 |

### 4. 跨主题共享语义色与账户卡面色

- **待确认（唯一警示色）**：左侧 3px 竖条 & 日历角点 `#E0A030`，行浅底 `#FFFBF3`，标签底 `#FBEFD4`，标签字 `#8A5508`（对比度 > 5.5:1）。
- **滑动操作底层**：确认使用当前主题 `--accent`，待确认忽略 `#68778C`（中性灰蓝），普通行删除 `#9F4949`（克制暗红，仅在左滑露出，不在页面常驻大面积红绿）。
- **账户卡面（均无真实银行标识）**：
  - 电子钱包：`#3B82D6 → #1F59A8`（晴空钴蓝渐变）
  - 储蓄卡（自定义卡面演示）：CSS 绘制蓝色暮色山峦与月影 `#274C7E → #5B8BC4 → #A6C8EB`，右上角「更换卡面」胶囊
  - 现金：`#607792 → #3E5269`（灰蓝）
  - 交通卡：`#5267BF → #364792`（蓝紫）
  - 黄金：`#E2C98D → #BC9B54`（香槟金，配深棕字 `#2B210E`）
  - 新币现金：`#CDD8E5 → #99ABC0`（冷银蓝，配深海军蓝字 `#16253A`）

---

## 三、字号层级、圆角、阴影与间距规范

### 1. 字号层级（系统字体 + 金额/时间统一 `tabular-nums`）

| 层级 | 字号 / 字重 | 使用位置 |
|---|---|---|
| Display / Hero 金额 | `28px` / 700（记账面板 `26px`） | 账户页总资产、记一笔输入金额 |
| 卡片背面余额 | `23px` / 700 | 账户卡片 3D 翻面余额 |
| 页面标题 | `20px` / 700（`letter-spacing: -0.02em`） | 统计、账户、我的顶栏标题 |
| 弹窗/子页标题 | `16px` / 700 | 人情子页、记录详情、AI 识别结果 |
| 月份切换标题 | `14.5px` / 700 | 账本与统计顶部 `‹ 2026年12月 ›` |
| 列表主金额 | `14px` / 700 | 紧凑账本行右侧金额 |
| 列表第一行 / 设置标题 | `13.5px`–`14px` / 600 | 子分类·备注、设置项名称 |
| 汇总数值 / 筛选芯片 | `12px`–`13px` / 600–700 | 月汇总条、筛选芯片、待确认条 |
| 日期吸顶栏 / 次要元信息 | `11px`–`11.5px` / 500–600 | 吸顶日期与日支出、时间·账户、日历金额 |
| 徽章与底栏文字 | `10px`–`11px` / 600–700 | 「待确认」小标签、底部导航文字 |

### 2. 圆角规范

| Token | 数值 | 用途 |
|---|---|---|
| `--radius-hero` | `22px`（底部抽屉顶角 `24px`） | 底部弹出页、大面板 |
| `--radius-card` | `18px` | 账户卡片、统计卡片、设置分组卡、总资产卡 |
| `--radius-tile` / 次级容器 | `12px`–`14px` | 月汇总条、AI 入口按钮、分类格、日历格、键盘按键 |
| 待确认条 / 小标签 | `10px` / `5px` | 紧凑待确认条、`待确认` 胶囊 |
| `--radius-pill` | `999px` | 筛选芯片、切换开关、按钮胶囊、Toast |

### 3. 阴影与层级

- **卡片轻阴影 `--shadow-card`**：`0 2px 10px rgba(20, 33, 54, 0.04), 0 1px 2px rgba(20, 33, 54, 0.03)`（搭配 `1px solid var(--border-hairline)` 形成克制质感）。
- **悬浮/弹窗 `--shadow-float`**：`0 10px 28px rgba(20, 33, 54, 0.12), 0 2px 6px rgba(20, 33, 54, 0.05)`。
- **中间 FAB `--shadow-fab`**：按主题色生成的柔和蓝光阴影（透明度 `0.32–0.34`）。

### 4. 间距与紧凑账本高度预算

- **水平边距**：页面主体 `14px`（账本顶栏区 `12px`），卡片内边距 `12px–14px`，网格间隙 `6px–8px`。
- **紧凑账本在 384×832 屏幕的垂直计算**：
  - 顶栏 `44px` + 月汇总条 `~44px` + 待确认条 `34px + 5px` + 筛选芯片 `28px + 10px` = 顶部固定区约 `165px`。
  - 底部导航栏 `56px`。
  - 中间可滚动列表可视高度约 `611px`：包含 2～3 条吸顶/分组日期栏（每条 `26px`）后，剩余约 `533px`，单行固定 `50px`（≤ 56px 上限），同屏可清晰看到 **10 行记录**（满足 ≥ 9 行目标）。
- **卡片比例**：账户卡片 `276px × 174px`（比例 `1.586 : 1`），步距 `278px`，两侧卡片缩放至 `0.89–0.90` 并留约 `16px` 干净间距，在 360px～430px 宽度下均无横向溢出且左右露边清晰。

---

## 四、主要动画时长与缓动规范

| 动画场景 | 时长 | 缓动函数 | 说明 |
|---|---|---|---|
| 标签页切换 / 按钮按压 / 颜色切换 | `180ms` | `cubic-bezier(0.2, 0, 0, 1)`（Material 3 Standard） | 轻量位移 `5px` + 透明度过渡 |
| 底部抽屉弹出 / 人情子页右滑入 | `280ms` | `cubic-bezier(0.05, 0.7, 0.1, 1)`（Standard Decelerate） | 快速入场、柔和落停 |
| 列表行滑动回弹 | `220ms` | `cubic-bezier(0.2, 0, 0, 1)` | 松手后平滑归位或停留露出操作按钮 |
| 账户卡片轮播切换 | `270ms–280ms` | `cubic-bezier(0.2, 0, 0, 1)` | 拖拽松手后吸附下一张并重置循环槽位 |
| 账户卡片 3D 翻面 | `420ms` | `cubic-bezier(0.05, 0.7, 0.1, 1)` | `perspective: 1100px` + `rotateY(180deg)` |
| 统计进度条 / 柱状图变化 | `360ms` | `cubic-bezier(0.05, 0.7, 0.1, 1)` | 切换月份时长度平滑过渡 |
| AI 拍收据闪光 | `220ms` | `ease-out` | 快门按下瞬间白色曝光闪烁 |
| AI 拍收据扫描线 | `1300ms` 周期（总计 `1500ms` 识别） | `ease-in-out` 往复 | 蓝色发光扫描光束上下扫过收据 |
| AI 语音声波条 | `680ms` 交替（错峰延迟 `60–320ms`） | `ease-in-out` | 7 根竖条按住期间持续律动 |

---

## 五、各交互在 Jetpack Compose 中的实现方式与注意事项

| 原型交互 | Compose 实现方式 | 实现注意事项 |
|---|---|---|
| 三套纯蓝主题即时切换 | 定义 `AppThemePalette`（`Sky` / `Navy` / `Haze`）并通过 `CompositionLocalProvider` + `MaterialTheme(colorScheme = ...)` 注入；偏好持久化到 DataStore | 将颜色集中为自定义 `ColorTokens`，图表与日历热力色从当前 `CompositionLocal` 读取，避免硬编码 Hex；使用 `animateColorAsState` 可平滑过渡顶栏/背景色 |
| 吸顶日期分组列表 | `LazyColumn` + `stickyHeader(key = day)`；每笔记录用固定高度 `50.dp`（≤ 56.dp）的 `Row`，禁用嵌套复杂阴影卡片以保证 120Hz 流畅度 | `stickyHeader` 必须设置不透明背景色（`bgCanvas`），避免滚动时透出下方文字；每天支出合计在 ViewModel 侧预先分组计算（`StateFlow<List<DayGroup>>`），避免在 Composable 内反复求总 |
| 列表左右滑动操作 | Material 3 `SwipeToDismissBox`（待确认行开启 `enableDismissFromStartToEnd = true` 右滑确认 + `enableDismissFromEndToStart = true` 左滑忽略；普通行仅开启左滑露出删除） | `confirmValueChange` 中处理普通行删除建议配合 Snackbar「撤销」或二次确认；`LazyColumn` 的 `items(key = { it.id })` 必须指定稳定 `key`，否则滑掉一项后状态会串位 |
| 日历热力图 + 点击切当天 | 固定 7 列 `Column` + `Row`（每格 `Modifier.weight(1f)`，最多 6 行，不要在 `LazyColumn` 里嵌套 `LazyVerticalGrid`）；今天用 `Modifier.border(1.5.dp, accent, RoundedCornerShape(12.dp))`，待确认用 `Box(Alignment.TopEnd)` 叠 `6.dp` 琥珀圆点 | 星期对齐用 `java.time.LocalDate.of(year, month, 1).dayOfWeek` 计算前置空格；点日期后切回列表并在筛选状态写入 `selectedDay`，顶部展示 `InputChip` 可点击关闭 |
| 账户卡片分离式循环轮播 | `HorizontalPager` 配合大虚拟页数 `pageCount = Int.MAX_VALUE`，初始页设为 `Int.MAX_VALUE / 2 - (Int.MAX_VALUE / 2 % accounts.size)`，实际索引取 `page % accounts.size`；设 `contentPadding = PaddingValues(horizontal = 48.dp)`、`pageSpacing = 14.dp`，在 `graphicsLayer` 中根据 `pagerState.calculateCurrentOffsetForPage(page)` 计算 `scale` 与 `alpha` | 切页时监听 `LaunchedEffect(pagerState.currentPage)` 自动将 `flippedCardId = null`，确保滑走后卡片自动翻回正面；卡片宽高比统一用 `Modifier.aspectRatio(1.586f)` |
| 账户卡片 3D 翻面 | `animateFloatAsState(targetValue = if (isFlipped) 180f else 0f, animationSpec = tween(420, easing = FastOutSlowInEasing))` + `Modifier.graphicsLayer { rotationY = rotation; cameraDistance = 12f * density }` | `rotation <= 90f` 渲染正面，`rotation > 90f` 渲染背面并对背面内容额外应用 `graphicsLayer { rotationY = 180f }` 防止镜像文字；正面「更换卡面」按钮单独拦截点击事件以免触发翻面 |
| AI 拍收据流程 | `CameraX` `PreviewView` + Compose `Canvas` 绘制四角取景框与扫描线动画（`rememberInfiniteTransition`），拍照后用 `ModalBottomSheet` 展示 Gemini 返回的结构化结果 | 拍照前压缩图片长边（如 1280px）控制 Gemini 流量与延迟；所有 AI 结果一律以 `status = PENDING` + `source = RECEIPT` 入库，图片路径存入 `attachments` 表供详情页显示缩略图 |
| AI 按住语音记账 | `Modifier.pointerInput(Unit) { detectTapGestures(onPress = { ... tryAwaitRelease() ... }) }` 记录按下时长：< 500ms 取消并提示「按住说话，松开结束」；≥ 500ms 停止 `MediaRecorder` 录音并调用 Gemini 多条解析，返回后用带 `Checkbox` 的 BottomSheet 展示草稿 | 需先申请 `RECORD_AUDIO` 运行时权限；注意处理上滑取消或系统来电中断（`CancellationException`）时释放 `MediaRecorder` 资源；解析出的每条记录均带 `source = VOICE` 与同一音频附件路径供详情回放 |
| 底部导航 + 中间突出 ＋ | `Scaffold(bottomBar = ...)` 自定义底栏 `Row`，中间放置上移 `offset(y = (-6).dp)` 的圆角方形 FAB，底部加 `Modifier.navigationBarsPadding()` 避开手势条 | Android 边缘到边缘（edge-to-edge）下，`ModalBottomSheet` 与记账自定义键盘同样需要处理 `imePadding()` / `navigationBarsPadding()` |
| 人情子页右滑入 | Navigation Compose 的 `composable("iou")` 与 `composable("iou/{personId}")` 配置 `slideInHorizontally { it }` / `slideOutHorizontally { it }`，支持系统预测性返回手势 | 不占用底部导航栏，从账户页底部区块进入后保持返回栈清晰（聊天时间线 → 人情列表 → 账户页） |

---

## 六、设计假设、取舍与风险提示

### 所做的假设与取舍
1. **晴空蓝与雾霾蓝的主按钮对比度微调**：参考色 `#3B82D6`（晴空蓝）和 `#6A8BBF`（雾霾蓝）直接配纯白文字时对比度约为 `3.9:1` 与 `3.5:1`，未达 WCAG AA 正文标准（4.5:1）。因此在原型中将按钮/强调文字分别加深至 `#2F75CC`（4.64:1）与 `#4E6FA3`（5.09:1），同时把原参考色 `#3B82D6` 与 `#6A8BBF` 保留在图表主色、卡面与主题色块展示中，兼顾视觉观感与无障碍达标。
2. **演示数据生成策略**：使用固定种子 `20261220` 的 Mulberry32 伪随机数生成器生成 12 月 1～20 日共约 85 笔虚构记录（每天 3～5 笔）；12 月 20 日固定包含 1 笔已确认午餐（鸡饭 RM 9.50）与任务要求的 3 笔待确认记录，从而今日支出自然计算为 **RM 57.70**，与任务示例完全一致。所有金额、分类占比、12 月趋势柱图与账户近 5 笔均从这份内存数据实时计算。
3. **无真实品牌名**：备注中刻意避开了任何真实打车、银行或钱包品牌名（以「网约车」「电子钱包」「储蓄卡」等通用词替代）；仅在「我的」设置页保留任务明文指定的「Gemini API Key」「导入 Money Manager」「Google Drive」功能入口名称。
4. **黄金与新币现金的近 5 笔展示**：因 12 月随机数据主要分布在电子钱包/储蓄卡/现金/交通卡，为避免切换到「黄金」「新币现金」卡片时下方记录区空白，为这两个账户补充了 11 月历史只读示例；一旦用户向这两个账户新记账，将优先展示最新 12 月记录。

### 需要 Claude 审查与留意的风险
1. **桌面与移动端浏览器实测**：因规则禁止执行任何命令，未能在无头浏览器中跑自动化验证。请 Claude 在浏览器中重点核验：
   - 384×832 视口下账本列表同屏可见行数（理论计算约 10 行）及 360px 宽度下顶栏与轮播是否无横向滚动。
   - 待确认行的触摸/鼠标左滑忽略、右滑确认，以及普通行左滑露出删除的交互手感。
   - 「按住说话」按钮在触摸与鼠标下长按 ≥ 0.5s 和短按 < 0.5s 的两条分支，以及全局 `window` `pointerup` 兜底是否正常释放。
   - 账户卡片轮播连续右滑跨过「新币现金 → 电子钱包」与左滑跨过「电子钱包 → 新币现金」的无限循环流畅度。
2. **紧凑行高与触控热区平衡**：账本单行高度为 `50px`（满足 ≤ 56px 且 ≥ 44px），待确认条中的「只看待确认 / 全部确认」与筛选芯片为保证 384×832 同屏 ≥ 9 行采用了 `26px–28px` 的视觉高度；在后续 Compose 正式实现时，建议通过 `minimumInteractiveComponentSize` 或扩大点击容器内边距确保实际触控热区达到 44dp–48dp。
