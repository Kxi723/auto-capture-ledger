# 任务 003：第三版原型（英文界面 + 交互改版，风格 E）

## 背景
项目主人看过任务 002 的原型 `design/prototypes/d-blue.html` 后，给出了第三轮反馈。请以 D 为基础，**新建**一个文件做出改版，**不要修改任何已有文件**（可以读 D 的源码，复制后再改）。

## 本任务对 GEMINI.md 的例外
与任务 001、002 相同：HTML 原型不适用“strings.xml / KDoc / @Preview”三条；其余规则照旧。

## 要创建的文件
1. `design/prototypes/e-blue.html`（单个独立 HTML，**不超过 220 KB**）
2. `reports/003-e-blue.md`

---

## 改动清单（共 9 项，每一项都必须做到）

### 1. 全部改成英文界面
项目主人在练英语，**原型里不能出现任何中文**（包括演示数据、提示、手机外框旁边的说明文字）。用词参考：

| 位置 | 英文 |
|---|---|
| 底部导航 | Ledger · Stats · ＋ · Accounts · Me |
| 月份 | `‹ December 2026 ›` |
| 日期标题 | `Sun, 20 Dec` …… 右侧 `Spent RM 57.70` |
| 月汇总条 | Spent · Income · Net |
| 筛选芯片 | All · Expense · Income · Transfer · Pending 3 |
| 待确认相关 | Pending · Confirm · Ignore · Confirm all · Delete |
| 来源 | From notification · From receipt · From voice · Auto-matched |
| 记一笔 | Expense / Income / Transfer · Scan receipt · Hold to talk · Save · Today 20:15 · Add a note |
| 账户页 | Total assets · Includes SGD cash S$ 40.00 (at 3.30) · This month in / out · Add · Transfer · Adjust · Recent |
| 人情 | IOUs · Owed to you RM 49.60 · You owe RM 20.00 · Record repayment · Record loan |
| 我的 | Theme · AI settings (Gemini API key: Set ••••) · Auto capture (Notification listener, Screenshot recognition) · Categories · Recurring · Import from Money Manager · Backup & restore (Last backup today 03:00 · Google Drive) · App lock (Fingerprint) |
| 配色名 | Sky Blue · Powder & Navy · Dusty Blue |

- **分类**一律用 `docs/CATEGORIES.md` 表格里的英文名（一级和子分类都是），例如 `Food & Drinks · Meals`、`Transport · Parking`。
- **账户名**：E-wallet、Savings（尾号 2048）、Cash、Transit card（尾号 7731）、Gold、SGD cash。
- **人名**：Ming、Mei、Daniel（全部虚构）。人情记录：Ming 12/02 lent RM 20.00 “Movie tickets”、12/10 repaid RM 7.50 “Partial repayment”；Mei 11/24 lent RM 37.10 “Split: utilities”；Daniel 12/05 borrowed RM 20.00 “Forgot wallet”。
- **备注**用英文虚构内容：Chicken rice、Kopi、Wonton noodles、Bread、Groceries、Parking、Grab、Movie for two、Dessert shop、Cashback 等。
- 收据模拟：店名 **Good Taste Café**，品项 Hainanese chicken rice 9.50、Iced Milo 4.20、Side vegetables 5.00，合计 RM 18.70，2026-12-20 13:18。
- 语音模拟：识别文字 “Lunch twelve fifty on e-wallet, parking two ringgit”；两条草稿 `Food & Drinks · Meals · Lunch RM 12.50 · E-wallet`、`Transport · Parking RM 2.00 · E-wallet`。

### 2. 完全不用 emoji
项目主人担心 emoji 在不同 Android / Samsung 版本上显示不一样，所以**整个原型不能出现任何 emoji**。
- 需要图标的地方（分类网格、来源标记、按钮、卡片类型等）一律用**内联 SVG 单色线条图标**，统一 1.75px 线宽、圆角端点，颜色跟随主题。
- 每个一级分类画一个简洁的线条图标（如餐具、汽车、房子、收据、购物袋、票、心形、握手、十字、书、盾牌、盒子），只在“记一笔”的分类网格和详情面板里使用。

### 3. 账本的每一行：用“斜放的付款卡片”代替左边的图标
这是项目主人自己的构想，请照做：
- **账本列表的行不再有左侧的分类图标**。改成在行的**左侧背景**画一张**迷你版的付款账户卡片**（卡面和账户页里那张卡一样：同样的渐变、纹理；储蓄卡用自定义卡面图案）。
- 这张卡片**顺时针旋转约 35°**（卡片左上角往上转向正上方的位置，右上角往右下倾斜），只露出一部分，被行的边界裁掉，像一张卡从行的左边探出来。
- 卡片区域宽约 56px，行的文字从约 64px 处开始，**文字区域背后不能有卡片图案**，保证文字清楚。
- **合并规则**：同一天里，**连续几行用的是同一个账户**，就把它们视为一组，组的左侧只画**一张更大的斜放卡片**，大小按整组的高度放大，跨过这几行，而不是每行重复画小卡。
- 转账行：画转出账户的卡，前面再叠一张小一点的转入账户卡（像扇形展开的两张卡）；转账行自己单独成组。
- 行高仍然**不超过 56px**；384×832 下列表区至少能同时看到 9 行。
- 行的内容：第一行 `Meals · Chicken rice`（子分类 · 备注，没有备注只显示子分类），第二行小字 `12:40 · E-wallet`，右侧金额。

### 4. 待确认的新样式（不用黄色，不用左侧色条）
- 删除琥珀色 / 淡黄色的一切用法，也**删除左侧竖条**。
- 待确认的行变成一张**微微浮起的独立卡片**：左右各缩进约 6px、圆角 12px、**四周 1.5px 的边框**、柔和阴影，与上下普通行明显区分，但行高不变。
- 待确认的颜色：每套配色各定义一个与浅蓝协调、但又能和主色区分开的强调色，建议**蓝紫 / 长春花色系**（例如 Sky Blue 配 `#5B5FE0` 附近、Powder & Navy 配 `#4A55C8` 附近、Dusty Blue 配 `#7C7FCB` 附近，可微调）。**不能是黄、橙、绿、红。**
- 金额旁的小标签 `Pending` 和来源小图标（SVG：通知铃、收据、麦克风、链接）用同一个强调色。
- 待确认的行**不参与第 3 项的卡片合并**：它自己里面画一张小的斜放卡片。
- 右滑确认、左滑忽略、点开详情的交互保持不变。

### 5. 删除“N 笔待确认”那一整条
- 月汇总条下面的待确认条整条删掉，只保留筛选芯片 `Pending 3`。
- 当用户选中 `Pending` 芯片且有待确认记录时，在列表最上面出现一个紧凑的 `Confirm all (3)` 按钮。

### 6. 删除搜索和日历按钮
顶部只留中间的月份切换 `‹ December 2026 ›`。

### 7. 日历改成“下拉展开”
- 月历仍然保留（热力着色、今天加框、有待确认的日子显示强调色小点、点日期筛选当天并出现可清除的 `Sun, 20 Dec ✕` 芯片），但**默认收起**，放在月份切换和月汇总条之间。
- **展开方式**：列表已经滚到最顶时，**继续往下拉**（触摸下拉、鼠标按住往下拖、或在顶部用滚轮向上滚），日历跟着手指从上方逐渐展开；拉过约 60px 松手就完整展开，否则弹回收起。
- **收起方式**：日历展开后，往上推列表（手指上滑 / 滚轮向下），日历先收起，然后列表才开始滚动。
- 收起时在月份切换下方显示一条很细的小把手，第一次打开时把手旁边有淡淡的提示 `Pull down for calendar`，展开过一次后提示消失。
- Compose 对应做法：nestedScroll 拦截列表顶部的过度下拉，驱动日历高度动画。

### 8. 账户卡片改成**上下滑动**
- 卡片仍然**各自分开**，不层叠；改成**垂直**切换：当前卡片完整显示在中间，上一张在上方露出约 24px、下一张在下方露出约 24px，略缩小、变淡。
- **上下滑动**切换（触摸、鼠标拖动、卡片区域内的滚轮都要能用），**循环**：最后一张往下是第一张，第一张往上是最后一张。
- 小圆点指示器改成**竖排**在卡片区域右侧；去掉左右箭头，改成右侧的上下两个小箭头按钮（方便电脑上点）。
- 卡片区域高度固定（约 卡片高度 + 上下露出的部分）；在卡片区域内的上下拖动只切换卡片，**不会**带动整页滚动；在卡片区域以外，整页正常滚动。
- 点当前卡片仍然 3D 翻面；切换卡片时自动翻回正面。
- 页面顺序：Total assets（带眼睛按钮）→ 卡片区 → `Recent · E-wallet`（当前账户最近 5 笔，行样式同账本）→ IOUs 区块（点进去是人情页和时间线，内容同任务 002，改英文）。
- Compose 对应做法：VerticalPager + 很大的虚拟页数实现循环。

### 9. 修正：收据入账时间
拍收据后放进账本的那一笔，时间要用收据上的 **13:18**，不要用当前时间。

---

## 保持不变（沿用 D）
- 三套浅蓝配色在 Me → Theme 里即时切换（换成英文名）。
- 紧凑账本、吸顶日期标题和当天支出、固定种子生成 12/1–12/20 的演示数据（文字改英文）、3 笔固定待确认（Kopi 3.20 From notification、Fuel 45.00 From notification、Transfer Savings → E-wallet 50.00 Auto-matched）。
- 记一笔：数字键盘、MYR ⇄ SGD、分类网格（改 SVG 图标）、常用转账、保存进账本；AI 拍收据和 Hold to talk 两个流程（文字改英文）。
- 统计页（改英文）。
- 账户数据、总资产 RM 6,367.25、眼睛按钮隐藏全 App 金额。
- 技术约束全部沿用任务 002：单文件、无外部资源、系统字体、等宽数字、手机优先、电脑上居中手机外框（外框旁说明也改英文）、只用 Compose 能实现的效果、**不用 `focus()` / `scrollIntoView()` 滚动外框**。

## 验收标准
1. 原型里没有任何中文字符，也没有任何 emoji。
2. 账本行没有左侧分类图标；左侧背景是顺时针约 35° 斜放、被裁切的付款卡片；同一天连续同账户的行合并成一张大卡；文字区不被卡片遮挡。
3. 待确认行是四周有边框、微微浮起的卡片，没有黄色、没有左侧竖条；三套配色各有协调的强调色。
4. 没有待确认条、搜索按钮、日历按钮；选中 `Pending` 芯片时出现 `Confirm all`。
5. 列表在顶部继续下拉能展开日历，上推能收起；点日期能筛选。
6. 账户卡片上下滑动切换并循环，卡片区内拖动不带动整页；能翻面；下方记录随卡片切换。
7. 收据那笔的时间是 13:18。
8. 行高不超过 56px，384×832 下至少同时看到 9 行；360～430px 宽无横向滚动。
9. 文件不超过 220 KB，无外部资源，无控制台错误。
10. 报告写明：每项改动怎么实现、待确认强调色的三套色值、斜放卡片的几何参数（旋转角、尺寸、裁切位置、合并规则）、每个交互在 Compose 中的对应做法。**报告里写的文件大小必须是实际大小。**
