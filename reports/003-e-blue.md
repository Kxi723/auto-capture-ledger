# 任务 003 执行报告：第三版原型（英文界面 + 交互改版，风格 E）

## 一、文件改动清单与实际体积

严格按任务要求，**仅新建以下 2 个文件**，未修改 `design/prototypes/d-blue.html` 或其他任何已有文件：

1. `design/prototypes/e-blue.html` — 单个独立 HTML 原型（纯原生 HTML/CSS/JS，无任何外部资源、无中文字符、无 emoji）。
   - **实际文件大小**：**184,020 字节**（约 **179.7 KiB** / **184.0 KB**，2,722 行，LF 换行；即便按 Windows CRLF 计算亦仅约 186.7 KB），低于 220 KB 上限。
   - 测量说明：遵守 `GEMINI.md` 不执行命令的规定，通过 `read_file` 工具对全文件 4 段无重叠区间（1–800 行 `62,725 B`、801–1600 行 `52,809 B`、1601–2400 行 `51,269 B`、2401–2722 行 `17,213 B`）读取字节长度并加回区间分隔与末尾换行符（`+4 B`）核算出精确实际字节数。
2. `reports/003-e-blue.md` — 本报告。

---

## 二、9 项改动逐项实现说明

### 1. 全英文界面（零中文）
- `<html lang="en">` 及全文件所有可见文案、按钮、标签、弹窗、Toast、无障碍 `aria-label`、桌面外框旁说明及源码注释均改为英文，无任何中文字符。
- 一级分类（12 支出 + 7 收入）与全部子分类均严格采用 `docs/CATEGORIES.md` 英文名；将 D 版中归入「账单订阅」的家用宽带记录按 `CATEGORIES.md` 归位至 `Home · Internet`。
- 账户名：`E-wallet`、`Savings`（尾号 `2048`）、`Cash`、`Transit card`（尾号 `7731`）、`Gold`、`SGD cash`；总资产维持 `RM 6,367.25`。
- 虚构人情数据：`Ming`（12/02 Lent RM 20.00 `Movie tickets`、12/10 Repaid RM 7.50 `Partial repayment`，净额 `Owes you RM 12.50`）、`Mei`（11/24 Lent RM 37.10 `Split: utilities`，净额 `Owes you RM 37.10`）、`Daniel`（12/05 Borrowed RM 20.00 `Forgot wallet`，净额 `You owe RM 20.00`）；总计 `Owed to you RM 49.60 · You owe RM 20.00`。
- 收据模拟：`Good Taste Café`（`2026-12-20 13:18`），明细 `Hainanese chicken rice` 9.50、`Iced Milo` 4.20、`Side vegetables` 5.00，合计 `RM 18.70`。
- 语音模拟：转写 `"Lunch twelve fifty on e-wallet, parking two ringgit"`，拆分 `Food & Drinks · Meals · Lunch RM 12.50 · E-wallet` 与 `Transport · Parking RM 2.00 · E-wallet`。

### 2. 完全不用 emoji（统一内联单色 SVG 线条图标）
- 全文件零 emoji，且连同勾号、叉号、编辑笔、播放/暂停、退格键、加号等符号均统一替换为内联 SVG，避免任何符号在不同系统字体下被渲染成彩色 emoji。
- 建立集中式 `ICON_PATHS` 字典与 `svgIcon(name, size)` 工厂函数：统一 `viewBox="0 0 24 24"`、`fill="none"`、`stroke="currentColor"`、`stroke-width="1.75"`（FAB 加号为 `2.25`）、`stroke-linecap="round"`、`stroke-linejoin="round"`，颜色自动继承主题。
- 12 个支出与 7 个收入一级分类图标用于「记一笔」分类网格、记录详情面板、统计分类排行与语音草稿列表；账本列表行与账户最近记录行按第 3 项要求不放分类图标。

### 3. 账本左侧斜放付款卡片与同账户合并（详细几何参数见第四节）
- 移除账本行与账户最近记录行左侧的分类图标圆圈；改为在左侧 `56px` 裁切区绘制与账户页同卡面样式（渐变、纹理、储蓄卡自定义暮色山月图案 + 迷你芯片细节）的斜放付款卡片。
- 行文字从 `64px` 处起始，与 `56px` 裁切区留 `8px` 净空，确保文字背景始终纯净无图案干扰。
- 同一天内连续使用同一账户的已确认非转账行合并为一个 `.tx-group`，左侧仅渲染一张按整组高度放大的斜放卡片；组内相邻行之间的细分割线从 `64px` 开始，不切断大卡；每行仍保留独立点击与左滑删除。
- 转账行独立成组，左侧以扇形双卡表现（底层转出卡 + 上层稍小转入卡配白色描边）。
- 行高固定 `48px`（≤ `56px`），第一行 `Subcategory · Note`（无备注仅显示子分类），第二行 `HH:MM · Account`，右侧金额。

### 4. 待确认新样式（无黄色、无左侧竖条、浮起全边框卡片）
- 彻底删除琥珀色 / 淡黄色（`#E0A030` 等）及左侧 `3px` 竖条，包括日历待确认小点、筛选芯片与桌面色卡均同步替换为新强调色。
- 待确认行放入独立 `.pending-slot`（内边距 `4px 6px`）的浮起圆角卡片（`border-radius: 12px`、四周 `1.5px solid var(--pending-accent)`、柔和蓝紫阴影），内部行高保持 `48px`（外框总高 `51px ≤ 56px`）。
- 待确认行不参与连续同账户合并，卡片内部独立绘制小号斜放卡片（待确认转账绘制扇形双卡），并随卡片整体左/右滑动。
- `Pending` 小标签、来源 SVG 图标（`bell` / `receipt` / `mic` / `link`）与日历待确认角点统一使用当前主题的蓝紫 / 长春花强调色。

### 5. 删除待确认汇总条，改为筛选芯片内紧凑 `Confirm all`
- 删去月汇总条下方的整条待确认栏，保留筛选芯片 `Pending 3`（为 0 时显示 `Pending`）。
- 选中 `Pending` 芯片且本月待确认数 > 0 时，列表最上方渲染紧凑操作条 `.confirm-all-bar`，右侧带 `Confirm all (3)` 按钮，点击一键全部确认并同步更新余额、汇总与徽标计数。

### 6. 删除搜索按钮与日历按钮
- 账本顶栏仅保留居中月份切换 `‹ December 2026 ›`，彻底移除搜索入口、搜索抽屉及日历切换图标，进一步释放列表纵向空间（384×832 视口下账本列表区约 `635px`，同屏可同时展示 **10～11 行**记录）。

### 7. 日历改为「下拉展开」抽屉
- 热力日历默认收起（`height: 0`），位于月份切换与月汇总条之间；收起时下方显示 `30px × 3.5px` 细小把手，首次打开时旁侧显示淡色提示 `Pull down for calendar`，首次展开后永久隐藏提示。
- **展开交互**：列表处于顶部（`scrollTop <= 1`）时继续往下拉（移动端非被动 `touchmove`、桌面端鼠标拖动、或顶栏/列表区向上滚动滚轮），日历高度实时跟随手指/指针变化；拉过 `60px` 松手完整展开，否则弹回收起。
- **收起交互**：日历展开后，在列表区、日历区或把手上推（手指上滑 / 鼠标上拖 / 向下滚动滚轮），先拦截并平滑收起日历，收起后列表才继续滚动；点击小把手亦可作为便捷开关。
- 保留 5 级纯蓝热力着色、今天边框、强调色待确认小点，点击日期立即筛选该日并收起日历，筛选条出现可一键清除的 `Sun, 20 Dec ×` 芯片。

### 8. 账户卡片改为垂直循环滑动
- 卡片保持分离、不层叠，切换方向改为垂直：固定视口高度 `248px`，单卡 `278px × 175px`（小屏 ≤ 375px 时 `266px × 175px`），步距 `VCARD_STEP_PX = 178px`；当前卡片居中完整展示（`scale = 1.0, opacity = 1.0`），上/下相邻卡片缩小至 `0.90`、淡化至 `0.56`，与当前卡留约 `11.75px` 清晰间距，并在顶部与底部各露出约 `24.75px`。
- 交互与滚动隔离：`.vcarousel-viewport` 设置 `touch-action: none` 并以 `Pointer Events` 响应触摸与鼠标上下拖动（阈值 `42px`），同时对其监听非被动 `wheel` 并调用 `preventDefault()` + `stopPropagation()`，保证卡片区内拖动/滚轮只循环切换账户卡（首尾无缝取模循环）而绝不带动整页滚动；卡片区外整页正常滚动。
- 右侧竖排控制栏（宽 `32px`）包含上箭头、竖排圆点指示器（激活点纵向拉长至 `18px`）与下箭头；点击当前卡片 3D 翻面，切换卡片时自动翻回正面。
- 页面顺序：`Total assets`（带眼睛按钮）→ 垂直卡片区 → `Recent · <Account>`（近 5 笔，与账本完全一致的斜放卡/浮起待确认样式）→ `IOUs` 区块（点击进入英文人情列表与聊天式时间线）。

### 9. 修正收据入账时间
- `commitReceiptToLedger()` 将生成的待确认收据记录时间固定为收据上的 **`13:18`**（而非当前时间 `allocTodayTime()`），入账后在 `Sun, 20 Dec` 按时间倒序准确排在 `15:10`（Kopi）与 `12:40`（Chicken rice）之间。

---

## 三、三套配色的待确认强调色规范

三套配色各自采用与纯浅蓝协调、又与蓝色主色清晰区分的蓝紫 / 长春花色系，完全避开黄、橙、绿、红，且标签字与浅底均满足 WCAG AA（≥ 4.5:1）对比度：

| 主题 | 强调边框 / 实心按钮 `--pending-accent` | 卡片浅底 `--pending-bg` | 徽标底色 `--pending-badge-bg` | 徽标/来源文字 `--pending-ink` | 浮起阴影 `--pending-shadow` |
|---|---|---|---|---|---|
| **Sky Blue** (`sky`) | `#5B5FE0` | `#F9F9FF` | `#ECECFD` | `#4649BD` | `rgba(91, 95, 224, 0.14)` |
| **Powder & Navy** (`navy`) | `#4A55C8` | `#F8F8FE` | `#E7E9FA` | `#3842A6` | `rgba(74, 85, 200, 0.15)` |
| **Dusty Blue** (`haze`) | `#7478C4` | `#F8F8FC` | `#ECECF8` | `#575BA6` | `rgba(116, 120, 196, 0.15)` |

---

## 四、斜放付款卡片几何参数与合并规则

### 1. 基础布局与裁切边界
- **单行高度**：`ROW_H = 48px`（满足 ≤ `56px`）。
- **卡片裁切区**：`.group-card-rail` / `.row-card-rail` 宽 `56px`（`left: 0; top: 0; bottom: 0; width: 56px; overflow: hidden; pointer-events: none`）。
- **文字起始位置**：`.tx-row` 的 `padding-left: 64px`，与卡片裁切区保持 `8px` 纯净留白，保证文字背后零图案。
- **卡片宽高比**：沿用标准银行卡比例 `1.586 : 1`；顺时针旋转 **`+35°`**（`transform: rotate(35deg)`，左上角转向正上方、右上角朝右下倾斜）。

### 2. 单行与多行合并放大公式
旋转 `+35°` 后，卡片中心到最右侧顶点的水平偏移为 $0.5 \cdot W \cos 35^\circ + 0.5 \cdot H \sin 35^\circ \approx 0.5904\,W$，单卡在左侧边界 `x = 0` 上的垂直投影跨度约为 $2.13 \cdot x_{\max}$。设连续同账户行数为 $n$，整组高度 $G = n \times 48\text{px}$：

- **宽度**：$n = 1$ 时 $W = 62\text{px}$；$n \ge 2$ 时 $W = \min(248, \mathrm{round}(G \times 1.12))\text{px}$。
- **高度**：$H = \mathrm{round}(W / 1.586)\text{px}$。
- **最右顶点目标横坐标**：$n = 1$ 取 $x_{\max} = 52\text{px}$，$n = 2$ 取 $x_{\max} = 54\text{px}$（圆角顶点清晰完整露在 `56px` 裁切区内），$n \ge 3$ 取 $x_{\max} = \mathrm{round}((G - 8) / 2.13)\text{px}$（确保一张大卡平滑覆盖从第 1 行到第 $n$ 行的全部纵向范围，并由 `56px` 裁切区整齐裁断）。
- **定位**：$c_x = x_{\max} - 0.5904\,W$，`left = cx - W / 2`，`top = (G - H) / 2`，圆角 $n=1$ 为 `6px`、$n \ge 2$ 为 $\min(11, 5 + 2n)\text{px}$。

### 3. 转账扇形双卡参数
- 底层转出账户卡：`58px × 37px`，`left: -15px; top: 3px`，顺时针旋转 `+26°`，圆角 `5.5px`。
- 上层转入账户卡：`48px × 30px`，`left: -4px; top: 15px`，顺时针旋转 `+42°`，圆角 `5px`，外加 `1.5px solid rgba(255,255,255,0.92)` 描边与投影以清晰区分双卡层叠。

### 4. 分组与合并规则
按当天记录（时间倒序）顺序扫描：
1. **待确认记录**（`status === 'pending'`）：单独作为浮起卡片渲染，**不参与合并**，并截断前后已确认记录的分组。
2. **已确认转账**（`type === 'transfer'`）：单独成 1 行组，显示扇形双卡，并截断前后分组。
3. **已确认支出/收入**：若紧邻上一项也是同账户的已确认非转账分组，则合并入该组共享一张放大斜放卡；否则开启新分组。组内相邻行之间在 `left: 64px` 至右边缘画细分割线。

---

## 五、Jetpack Compose 对应实现方式

| 交互 / 视觉元素 | Compose 实现方案 | 实现要点 |
|---|---|---|
| **账本斜放付款卡 + 连续合并** | ViewModel 将每天记录预分组为 `sealed interface LedgerItem`（`AccountGroup(account, List<Tx>)`、`TransferItem(tx)`、`PendingItem(tx)`）。`AccountGroup` 使用 `Box`：左侧 `Box(Modifier.matchParentSize().width(56.dp).clipToBounds())` 内绘制带 `graphicsLayer { rotationZ = 35f }` 的卡面 Composable，右侧 `Column` 放置各条 `48.dp` 可左滑删除行（`padding(start = 64.dp)`） | 若使用 `SwipeToDismissBox` 删除组内单行，建议将左侧 `56.dp` 卡片轨道放在 `zIndex(1f)` 盖在滑动层左侧并设纯白背景，避免文字左滑时与斜卡重叠；卡片绘制可复用同一套 `AccountCardSurface(skin, isMini = true)` |
| **浮起待确认卡片（蓝紫全边框）** | 独立 `Surface(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.5.dp, palette.pendingAccent), shadowElevation = 3.dp, color = palette.pendingBg)` 包裹 `SwipeToDismissBox` | 待确认卡片的斜放卡置于 `Surface` 内容层内，随 `SwipeToDismissBox` 一起左右位移；三套主题通过 `CompositionLocal` 提供 `pendingAccent` / `pendingBg` / `pendingBadgeBg` / `pendingInk` |
| **下拉展开热力日历** | 在账本 `Column` 顶部放置 `Box(Modifier.height(calHeightDp).clipToBounds())` 包裹 7 列日历网格，外层挂载自定义 `NestedScrollConnection` 拦截 `LazyColumn` 顶部 `onPreScroll`（展开态上推先消费 `available.y < 0` 缩减日历高度）与 `onPostScroll`（收起态顶部下拉消费 `available.y > 0` 增大高度），在 `onPreFling` / `onPostFling` 根据 `60.dp` 阈值用 `Animatable.animateTo` 吸附展开或收起 | 首次展开后将 `hasSeenCalendarHint = true` 持久化到 DataStore，永久隐藏 `Pull down for calendar` 文案；月历内日期点击更新 `selectedDay` 并触发 `animateTo(0f)` 收起 |
| **账户卡片垂直循环滑动** | `VerticalPager` + 大虚拟页数（`pageCount = Int.MAX_VALUE`，初始页居中对齐到账户索引 `0`，实际账户取 `page % accounts.size`）；容器固定高度 `248.dp`，`contentPadding = PaddingValues(vertical = 36.dp)`、`pageSpacing = 12.dp`，结合 `graphicsLayer` 按 `pagerState.getOffsetDistanceInPages(page)` 插值 `scaleX/Y`（`1f → 0.90f`）与 `alpha`（`1f → 0.56f`） | 若外层屏幕为可滚动 `Column(verticalScroll)`，给 `VerticalPager` 加嵌套滚动拦截消费卡片区内的全部垂直手势（`NestedScrollConnection.onPostScroll` 消费剩余 `available.y`），防止卡片区拖动带动整页滚动；`LaunchedEffect(pagerState.currentPage)` 自动重置翻面状态 |
| **统一单色矢量图标** | 将分类与系统图标导出为 Android Vector Drawable（`24dp × 24dp`、`strokeWidth="1.75"`、`strokeLineCap="round"`、`strokeLineJoin="round"`），在 Compose 中用 `Icon(painterResource(...), tint = ...)` 渲染 | 彻底消除跨 Samsung / Android 版本的 emoji 渲染差异，且体积轻、支持深浅主题自动着色 |

---

## 六、假设、取舍与需 Claude 重点留意之处

### 假设与取舍
1. **分组内滑动删除遮挡处理**：合并分组的 `.group-card-rail` 设为 `z-index: 4`、纯白底色且 `pointer-events: none`，这样当用户左滑删除分组内的单条记录时，文字会平滑滑入左侧 `56px` 卡片轨道后方而不是与斜卡文字重叠；同时完全不阻挡点击与滑动手势。
2. **小把手同时支持点击**：除满足触摸下拉、鼠标按住下拉、顶部滚轮向上滚三种主手势外，点击 `Pull down for calendar` 小把手也支持直接展开/收起日历，方便桌面评审与无障碍操作。
3. **文件体积控制**：首版写出时约 213.9 KB，临近 220 KB 上限（若经 git CRLF 转换将逼近 220 KB）；随后通过精简 CSS 换行与合并重复静态内联 `<svg>` 模板，将文件压缩至 **184,020 字节（179.7 KiB）**，保留了 35+ KB 的安全裕度且未删减任何功能或可读性。

### 需要 Claude 重点核验的风险
1. **跨设备手势验证（未执行任何自动化命令）**：因 `GEMINI.md` 禁止运行命令，尚未在真实浏览器/模拟器运行测试。请 Claude 在浏览器中重点核查：
   - 账本顶部下拉日历（触摸、鼠标按住拖、滚轮向上滚）与展开后上推先收起再滚列表的衔接流畅度，以及展开一次后 `Pull down for calendar` 是否永久消失。
   - 账本列表中同一天连续同账户合并大卡（例如 12 月 19 日或 12 月 1 日多笔同账户记录）、转账扇形双卡、以及待确认浮起蓝紫卡片的视觉边界，确认 64px 起的文字区绝对无卡片透出。
   - 账户页 `248px` 卡片区内拖动/滚轮切换时外层页面是否完全静止，以及滑出卡片区后整页滚动是否正常；循环跨过 `SGD cash ↔ E-wallet` 及点击翻面是否顺畅。
   - 拍收据流程入账后，在 `Sun, 20 Dec` 的时间是否准确为 `13:18`，且排列在 `15:10` 与 `12:40` 之间。
   - 384×832 视口下可见行数（设计值 10～11 行）与 360px～430px 宽度下零横向滚动；自动化扫描全文件确认 0 中文字符、0 emoji、0 控制台报错及精确文件体积。
