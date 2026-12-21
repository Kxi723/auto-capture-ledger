# UI 设计规格（v1.0）

> 状态：**已定案（2026-12-21）**，经过 7 轮原型迭代。
> 定稿原型：[`design/prototypes/i-blue.html`](../design/prototypes/i-blue.html)（浏览器打开即可交互）。有疑问时，以定稿原型的实际效果为准。
> 迭代过程：`tasks/001`–`007`（需求）、`reports/001`–`007`（Gemini 的实现说明）、`design/prototypes/a`–`h`（历史版本）。
> 实现方式：Jetpack Compose + Material 3，自定义主题。下面每项都写了 Compose 的对应做法。

---

## 1. 总原则

| 原则 | 说明 |
|---|---|
| 界面语言 | **只用英文**（项目主人在练英语）。分类名用 CATEGORIES.md 里的英文名 |
| 不用 emoji | 图标一律用 App 自带的单色线条矢量图标：1.75 线宽、圆角端点、颜色跟随主题 |
| 配色 | **Dusty Blue**（默认）。Me → Theme 里另有 Sky Blue、Powder & Navy 可选 |
| 紧凑 | 一个月记很多笔，账本行高 48dp，S24 一屏约 13 行 |
| 数字 | 金额一律用等宽数字（tabular figures），格式 `RM 1,234.50` |
| 时间 | 只用本地时间，没有时区功能 |

---

## 2. 配色（Dusty Blue）

### 基础
| 名称 | 色值 | 用途 |
|---|---|---|
| `bgStage` | `#E4E8EE` | 最底层背景 |
| `bgCanvas` | `#F4F6F9` | 页面背景、日期标题背景 |
| `bgSurface` | `#FFFFFF` | 卡片、列表、底部导航 |
| `bgSubtle` | `#EAEFF5` | 次级区块 |
| `bgAccentSoft` | `#E3EBF5` | 选中态浅底 |
| `bgAccentTint` | `#C7D6EA` | 强一点的浅底 |
| `accent` | `#4E6FA3` | 主色：按钮、选中芯片、收入金额 |
| `accentBright` | `#6A8BBF` | 图表、强调 |
| `accentPressed` | `#3C5A89` | 按下态 |
| `accentInk` | `#456596` | 主色文字 |
| `onAccent` | `#FFFFFF` | 主色上的文字 |
| `inkPrimary` | `#1C2636` | 主要文字、支出金额 |
| `inkSecondary` | `#4C5B70` | 次要文字 |
| `inkMuted` | `#5D6C82` | 辅助文字（时间、账户名） |
| `borderHairline` | `#E2E7EF` | 细分隔线 |
| `borderStrong` | `#C9D3E0` | 明显边框 |
| `swipeIgnore` | `#68778C` | 左滑忽略的底色 |
| `swipeDelete` | `#9F4949` | 左滑删除的底色（唯一的红色，只在删除时出现） |

### 待确认（蓝紫色，不用黄色）
| 名称 | 色值 |
|---|---|
| `pendingAccent` | `#7478C4` |
| `pendingBg` | `#F8F8FC` |
| `pendingBadgeBg` | `#ECECF8` |
| `pendingInk` | `#575BA6` |
| `pendingBorder` | `#7478C4` 32% 不透明 |
| `pendingShadow` | `#7478C4` 15% 不透明 |

### 日历热力（由浅到深）
`heat1 #EEF2F7` · `heat2 #DAE3F0` · `heat3 #B4C6DF` · `heat4 #819EC8` · `heat5 #4E6FA3`

### 统计图表
`#6A8BBF` · `#4A6A9B` · `#8FAAD4` · `#36527D` · `#B1C4E2` · `#6F829E` · `#CBD7EA`

### 账户卡面（渐变 135°，起色 → 止色）
| 账户类型 | 起色 | 止色 | 卡面文字 |
|---|---|---|---|
| 电子钱包 | `#2D83E6` | `#1B5DB5` | 白 |
| 现金 | `#66758C` | `#434E62` | 白 |
| 交通卡 | `#6458C2` | `#443996` | 白 |
| 黄金 / 投资 | `#DEC078` | `#B28E3E` | `#2D2008` |
| 外币现金（SGD） | `#B4C1D0` | `#8595A8` | `#182638` |
| 自定义卡面（示例） | `#1B365D` → `#4974AA` → `#9BC0E6`（竖向） | | 白 |

正式 App 里，用户可以为每个账户上传自己的卡片照片作为卡面；没上传时用上表的预设。

### 阴影
| 名称 | 值 |
|---|---|
| `shadowCard` | 0 2 10 `#1C2636` 4% + 0 1 2 `#1C2636` 3% |
| `shadowFloat` | 0 10 28 `#1C2636` 11% + 0 2 6 `#1C2636` 5% |
| `shadowFab` | 0 6 18 `#4E6FA3` 32% |

---

## 3. 字体与尺寸

系统字体（S24 上为 One UI 默认字体），数字用等宽数字。

| 用途 | 字号 | 字重 |
|---|---|---|
| 总资产金额 | 27sp | Bold，字距 −0.025em |
| 卡片背面余额 | 32sp | Bold |
| 卡片正面账户名 | 22sp | Bold |
| 页面标题（Stats、Me） | 20sp | Bold |
| 日历日期 / 日历金额 | 15sp / 12sp | Bold / SemiBold |
| 账本行第一行（子分类 · 备注） | 13sp | SemiBold |
| 账本行金额 | 13.5sp | Bold |
| 日期标题 | 11.5sp | — |
| 账本行第二行（时间 · 账户） | 11sp | Regular，`inkMuted` |

### 圆角与动画
| 名称 | 值 |
|---|---|
| 圆角 | 卡片区块 18dp · 大卡 22dp · 小块 14dp · 胶囊 全圆 |
| 标准缓动 | `cubic-bezier(0.2, 0, 0, 1)`（Compose：`CubicBezierEasing(0.2f, 0f, 0f, 1f)`） |
| 减速缓动 | `cubic-bezier(0.05, 0.7, 0.1, 1)` |
| 时长 | 快 180ms · 中 260ms · 翻面 420ms |

---

## 4. 导航结构

底部导航 5 格：**Ledger · Stats · ＋ · Accounts · Me**（中间 ＋ 为凸起的圆形按钮，64dp 宽的格子）。
人情（IOUs）不是标签页，放在账户页底部。

---

## 5. 账本（首页）

从上到下：
1. **月份切换** `‹ December 2026 ›`。没有搜索、没有日历按钮。
2. **日历（默认收起）**：列表在顶部时继续下拉展开，拉过约 60dp 松手完整展开；上推先收起日历再滚动列表。首次显示小把手和提示 `Pull down for calendar`，展开过一次后提示消失。日历 7 列，格高 58dp、几乎满宽；按当天支出热力着色；今天加框；有待确认的日子右上角蓝紫小点；点日期只看那天，顶部出现可清除的 `Sun, 20 Dec ✕`。
   - Compose：`nestedScroll` 拦截列表顶部的过度下拉，驱动日历高度动画。
3. **月汇总条**：`Spent · Income · Net`，一行。**不显示总资产**。
4. **筛选芯片**：`All · Expense · Income · Transfer · Pending N`。选中 `Pending` 且有记录时，列表顶部出现 `Confirm all (N)`。
5. **列表**：按天分组，日期标题吸顶（25dp 高），右侧 `Spent RM 57.70`。
   - Compose：`LazyColumn` + `stickyHeader`。

### 账本行（48dp）
- 文字从 x = 64dp 开始：第一行 `子分类 · 备注`，第二行 `时间 · 账户`；右侧金额（支出 `−RM`，收入 `+RM` 用主色，转账中性色无正负号）。**行里没有分类图标**。
- **付款卡片背景**：左侧画一张迷你账户卡（约 104 × 66dp，卡面同账户页），**顺时针旋转 22°**，以左上角为旋转中心，不透明度 0.5，左上角露出账户标记（图标 + `E-WALLET` 等大写名）。
- **融入文字**：卡片可以延伸到文字下方，用水平渐变遮罩淡出：0–40dp 完全显示 → 64dp 处 14% → 行宽 30% 处 5% → 60% 处完全透明。行本身在 60% 之后才有白色背景。文字加极淡的同背景色光晕保证可读。卡片和文字之间**不能有竖直分界线**。
- **合并**：同一天里连续几行用同一账户，只画一张按整组高度放大的卡片。
- **转账行**：转出账户的卡在后（旋转 12°，不透明度 0.45），转入账户的卡在前（22°），像扇形展开。
- **待确认行**：左右**不缩进**、和普通行对齐；四周 0.8dp 蓝紫边框、圆角约 4.5dp、`pendingBg` 底色和轻微阴影；金额下方有来源图标（通知铃 / 收据 / 麦克风 / 链接）和 `Pending` 标签；相邻两条待确认之间间距 2dp，第一条上方、最后一条下方各 3dp。待确认行不参与卡片合并。
- **滑动**：待确认行右滑 = 确认，左滑 = 忽略；普通行左滑露出删除。
  - Compose：`SwipeToDismissBox`；卡片背景用 `drawWithContent` + `BlendMode.DstIn` 水平渐变遮罩；旋转用 `graphicsLayer { rotationZ = 22f; transformOrigin = TransformOrigin(0f, 0f) }`。
- **点一行**：底部弹出详情（分类、金额、账户、时间、备注、来源；待确认有 Confirm；语音有播放；收据有缩略图）。

---

## 6. 记一笔（＋）

- 顶部切换 `Expense / Income / Transfer`。
- 两个 AI 入口：**`Scan receipt`**（相机取景 → 识别结果卡 → `Add to ledger (Pending)`）和 **`Hold to talk`**（按住录音、实时转文字、松开解析成一条或多条草稿，按住不到 0.5 秒提示）。AI 结果一律以**待确认**进入账本，时间用收据上的时间。
- 先输金额：大号金额 + 自绘数字键盘（支持 ＋ 相加）。
- `MYR ⇄ SGD` 切换：用 SGD 输入时显示换算后的 MYR（按当天汇率，可手动改）。
- 分类网格：12 个支出一级分类（单色线条图标 + 英文名），选中后出现子分类芯片。
- 账户、时间、备注；转账模式有方向交换和常用转账芯片（如 `Savings → E-wallet RM 50`）。

---

## 7. 账户页

没有页面标题。从上到下：
1. **Total assets 区块**（69dp 高）：第一行 `Total assets` + 眼睛按钮（隐藏全 App 金额为 `****`）；第二行 27sp 大号金额，同一行右侧小字 `Incl. S$ 40.00 @ 3.30`。
2. **卡片舞台（Wheel）**：占满 Total assets 与 IOUs 细栏之间的全部高度，页面不滚动。
   - 横向卡片，比例 1.586 : 1，当前卡宽 = 屏幕宽 − 32dp，居中、在最上层、带阴影。
   - 上下相邻卡**正面朝前、不倾斜**：位移 ±135dp、缩放 0.92、略淡；第二层位移 ±204dp、缩放 0.82、更淡。
   - **上下滑动切换、循环**（最后一张之后是第一张）；舞台内拖动不带动页面；右边缘有竖排的细小位置指示点；没有箭头按钮。
   - **点当前卡 → 由下往上翻面**（绕横轴 `rotateX` 180°，下边缘先朝屏幕外抬起，约 420ms 减速缓动）；背面：账户名 · Balance、32sp 余额、本月流入 / 流出、`Add · Transfer · Adjust`。再点翻回；切换卡片自动翻回。
   - 卡面左上角有账户标记（图标 + 大写名），储蓄卡示范自定义卡面并有 `Change cover`。
   - Compose：`VerticalPager` + 很大的虚拟页数实现循环；用 pageOffset 计算 `graphicsLayer` 的 `translationY / scaleX / scaleY / alpha`；翻面用 `graphicsLayer { rotationX = …; cameraDistance = 12f * density }`，转过 90° 后显示背面并额外旋转 180° 摆正。
3. **IOUs 细栏**（42dp，位于底部导航上方）：`IOUs · Owed RM 49.60 · Owe RM 20.00 ^`。点击向上展开为浮层（背后半透明遮罩，不推动卡片）：每个人的首字母头像、名字、净额，以及 `View all`（进入人情页：人物列表 → 聊天式时间线 → `Record repayment / Record loan`）。点细栏、遮罩或下滑收起。

---

## 8. 统计页、我的页

- **Stats**：月份切换、分类环形图 + 排行（金额、占比）、近 6 个月支出柱状图、说明 “Transfers, balance adjustments and IOUs are not counted”。
- **Me**：Theme（三套配色）、AI settings（Gemini API key）、Auto capture（Notification listener、Screenshot recognition 开关）、Categories、Recurring、Import from Money Manager、Backup & restore（Google Drive）、App lock（Fingerprint）。

---

## 9. 实现时要补上的地方

原型里为了演示简化或遗漏的部分，正式实现时要处理：
- 日历日期格、卡片指示点等纯图形按钮要有无障碍描述（`contentDescription`）。
- 卡片背面的 `Add / Transfer / Adjust`、IOUs 的 `Record repayment / Record loan`、`Change cover` 在原型里只弹提示，正式版要接上真实流程。
- 汇率、AI 识别、通知捕获在原型里都是模拟数据。
- 原型的演示“今天”固定为 2026-12-20。
