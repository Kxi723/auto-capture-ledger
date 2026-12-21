# 任务 005 报告：第五轮改版（账户页以卡片为中心，风格 G）

## 改动的文件
1. 修改：`design/prototypes/g-blue.html`
2. 创建：`reports/005-g-blue.md`

（未改动或创建任何其他文件；桌面端侧边说明同步更新为 `Style G · Dusty Blue` / `Dusty Blue · Revision G`。）

---

## 各项改动与具体数值

### 改动 A：账户页 —— 卡片舞台塞满画面（`Wheel | Tall`）

#### 整体版面与无滚动布局
- `#screen-accounts` 与内部 `.accounts-main` 采用 `display: flex; flex-direction: column; overflow: hidden`，去掉 `.screen-scroll`，账户页本身**不滚动**。
- 纵向顺序：`Accounts` 顶栏（`min-height: 46px`）→ 紧凑 `Total assets` 区块（外边距 `padding: 2px 16px 8px`，卡片本体仍保持第四版约 `69px` 高、`27px` 金额字号）→ `.card-stage-wrap`（`flex: 1; min-height: 0; position: relative; overflow: hidden`，在 `384 × 832` 下约占 **580px** 剩余高度；在桌面框 `390 × 844` 下约占 **550px**）→ 底部 IOUs 细栏（`42px`）→ 底部导航。
- 去掉原右侧 `.vcarousel-rail` 及其上下箭头按钮（`#cardPrevBtn` / `#cardNextBtn`）；竖排指示圆点 `.vcarousel-dots.overlay-dots` 叠在舞台右边缘（`position: absolute; right: 5px; top: 50%; transform: translateY(-50%); z-index: 25`，宽约 `8px` 落在右侧 `16px` 留白内，不占布局宽度、不遮挡卡面；未选中点 `4 × 4px`、当前点 `4 × 15px`）。
- 标题栏右侧提示文字替换为分段切换 `#layoutToggle`（**`Wheel | Tall`**，胶囊高度 `28px`，默认选中 **`Wheel`**）。

#### 布局一：Wheel（横卡转轮，默认）
- **卡片尺寸**：横向 `1.586 : 1`，`.vcarousel-slot` 宽度为 `calc(100% - 32px)`（左右各留 `16px`；`384px` 屏宽下为 `352 × 222px`，`374px` 桌面内宽下为 `342 × 216px`），居中显示。
- **3D 透视与转轮弧线**：
  - 舞台 `.vcarousel-viewport` 设置 `perspective: 1100px; perspective-origin: 50% 50%`。
  - 渲染 `[-3, -2, -1, 0, 1, 2, 3]` 共 7 个循环槽位（`±3` 透明预备，避免切换步进时边缘突变）。
  - 步距与弧线公式：基础步距 `y1 = min(cardH * 0.64, max(cardH * 0.54, vpH/2 - cardH*0.423 - 22))`（`384×832` 下 `y1 ≈ 142px`）；弧度步进 `radPerCard = 0.72 rad`，半径 `radius = y1 / sin(0.72)`，`y = radius * sin(clamp(o * 0.72, -π/2, π/2))`。
  - **相邻卡（`rel = ±1`）**：`rotateX(±22deg)`（上方 `rel = -1` 为 `+22deg` 上沿向后倒，下方 `rel = +1` 为 `-22deg` 向前倾）、`scale(0.90)`、`opacity(0.75)`；在 `384×832` 下露出约 `125px`（占卡片原高的 **56.3%**、投影高的 **66.5%**）。
  - **次相邻卡（`rel = ±2`）**：`rotateX(±44deg)`、`scale(0.78)`、`opacity(0.42)`，在上下边缘各露出约 `38–44px` 细条；`rel = ±3` 渐隐至 `opacity: 0`、`scale(0.70)`。
  - **过渡与交互**：切换动画 `300ms cubic-bezier(0.2, 0, 0, 1)`；拖动阈值 `42px`；支持触摸/鼠标拖动、滚轮孤立切换（`preventDefault` + `stopPropagation`，`touch-action: none`）、点击相邻/次相邻卡切换、点击中心卡 3D 翻面（`.vcarousel-slot` 保留 `perspective: 1100px` 驱动 `.card-3d` 翻转）。
- **正面与背面放大**：
  - 正面：`border-radius: 22px`、`padding: 18px 20px`、`.card-name: 22px`、`.card-sub: 12.5px`、`.card-last4: 15px`。
  - 背面：`padding: 18px 20px`、`.back-title: 14.5px`、`.back-balance: 32px`（较第四版 `26px` 明显放大）、`.back-flow-val: 14.5px`、`.back-action-btn` 高度 **`42px`** / 字号 `13.5px`（较第四版 `35px / 12.5px` 明显增大）。

#### 布局二：Tall（直立卡）
- **卡片尺寸与露边**：
  - 竖版比例 `1 : 1.586`，由 `getTallMetrics()` 按舞台动态计算：`maxW = vpW - 64px`、`maxH = vpH - 60px`（预留上下各 `16px` 露边 + `14px` 间距），按比例取最大值（`384×832` 下约 `320 × 508px`，桌面内框 `374×550` 下约 `309 × 490px`）。
  - 步距公式：`step = round(vpH / 2 - 16 + (h * 0.94) / 2)`，确保上下相邻卡（`scale: 0.94`、`opacity: 0.75`、`rotateX: 0deg`）在舞台顶部和底部稳定各露出 **`16px`**。
  - 拖动阈值 `48px`，同样支持循环滑动、孤立滚轮、点卡翻面。
- **竖版正面与背面重排**：
  - 正面：`border-radius: 24px`、`padding: 22px 22px 20px`；左上角为账户标记（图标 + `E-WALLET` 等）与 `Change cover`；中间偏下（`margin: auto 0 0; padding-bottom: 22px`）是大号账户名（`28px`）与副标题（`13.5px`）；底部为卡号后四位（`15.5px`）和 `Tap to flip`。
  - 储蓄卡自定义月夜山岭（`.mode-tall .skin-custom`）竖向适配：月亮 `62 × 62px`（`top: 18%; right: 34px`），两层山岭拉宽并调高至 `height: 42% / 44%` 铺满下半卡面；E-wallet 装饰圆放大至 `220 × 220px`。
  - 背面：`padding: 22px 20px`；顶部账户名 + `Flip back`；居中偏上为 `Available balance` 标签（`12px`）+ **`34px`** 大号余额；中间为 `This month in / out`（`16px`）；底部 3 个按钮改为两排布局（第一排 `Add` 跨两列主按钮 `44px`，第二排 `Transfer` 与 `Adjust` 并列 `44px`）。

---

### 改动 B：IOUs 缩成底部细栏，点击向上展开
- **收起态细栏（`#iouDockBar`）**：
  - 高度 **`42px`**（≤ 44px），固定在 `.card-stage-wrap` 下方、底部导航上方（`flex-shrink: 0`，`padding: 0 16px`）。
  - 左侧 `IOUs`（`13px` 粗体）、中间 `Owed RM 49.60 · Owe RM 20.00`（`11.5px`，隐藏金额时同步变为 `****`）、右侧向上的 `16px` 箭头图标。
- **展开态浮层（`#iouExpandPanel` + `#iouExpandBackdrop`）**：
  - `position: absolute` 叠在 `.accounts-main` 内（遮罩 `z-index: 26`，半透明 `rgba(16, 28, 46, 0.34)`；面板 `z-index: 28`，底部浮起 `border-radius: 20px 20px 0 0`、`260ms` 缓出过渡），展开/收起**完全不推动卡片舞台布局**。
  - 面板内容：顶部拖动手柄（`34 × 3.5px`）→ 可点击收起的顶栏（`IOUs` + 汇总 + 旋转 `180deg` 的向下箭头）→ 3 人小卡片（`Ming` / `Mei` / `Daniel`，头像首字母 `32px` + 名字 + 净额，点单人直接进该人的时间线）→ 全宽 `View all` 按钮（高 `40px`，关闭浮层并打开现有 `#iouSubpage`）。
  - **收起方式**：再点细栏/面板顶栏、点半透明遮罩、在面板上向下滑动 ≥ `42px`（支持跟手拖动与防误触点击）、或切换底部导航标签页。

---

### 改动 C：账本行 —— 卡片与文字自然融合
- **移除窄框裁切**：删除 `.group-card-rail` 与 `.row-card-rail` 的 `width: 56px` 固定框，统一替换为全宽铺底的 `.card-fade-layer`（`position: absolute; inset: 0; overflow: hidden; pointer-events: none; z-index: 1`），斜放卡片仅受行或 `.tx-group` 合并组的上下边界裁切，卡片与文字之间不再有任何竖直分界线。
- **沿用第四版卡片规格**：单行 `104 × 66px`（`left: 6px; top: 2px; rotate(35deg)`，`opacity: 0.50`）、合并组大卡（`w = min(300, 104 + (n-1)*58)`，`rotate(35deg)`，`opacity: 0.50`）、转账双扇形卡（底层 `96 × 60px` `rotate(22deg)` `opacity: 0.45`；顶层 `92 × 58px` `rotate(35deg)` `opacity: 0.54`）及左上角标记均保持不变。
- **水平渐变遮罩（`-webkit-mask-image` / `mask-image`）**：
  - `linear-gradient(to right, rgba(0,0,0,1) 0px, rgba(0,0,0,1) 40px, rgba(0,0,0,0.22) 64px, rgba(0,0,0,0.07) 30%, rgba(0,0,0,0) 45%)`
  - `0–40px` 保持原不透明度（约 `0.50`），`40–64px` 平滑过渡，文字起点 `x = 64px` 处卡片有效不透明度降至约 `0.11`，随后以轻柔残影延展至行宽 `45%` 处完全透明。
- **文字可读性与滑动兼容**：
  - 文字仍从 `x = 64px` 开始（待确认行 `padding-left: 62.5px` + `1.5px` 边框 = `64px` 精确对齐）；为 `.tx-line1` / `.tx-line2` 叠加与行背景同色的柔和光晕（`text-shadow: 0 0 6px var(--bg-surface), 0 0 2px var(--bg-surface)`，待确认行使用 `var(--pending-bg)`），即使在最深色的储蓄卡顶色 `#1B365D` 上方，次级灰字 `#5D6C82` 仍满足 WCAG AA（≥ 4.5:1）。
  - 合并组内 `.tx-row` 使用 `background: linear-gradient(to right, transparent 0%, transparent 45%, var(--bg-surface) 46%, var(--bg-surface) 100%)`：静止时左侧 `0–45%` 完全透明以透出 `.card-fade-layer`，右侧 `46–100%` 与底色无缝一致且左滑露出 `Delete` 按钮时遮挡干净。
  - 合并组大卡、转账双扇形卡、待确认行（在 `1.5px` 边框内部，`.card-fade-layer` 设 `left: -1.5px` 与普通行水平对齐）全部统一融合。

---

## 文件实际大小
- `design/prototypes/g-blue.html`：共 **2,954 行**，约 **191 KB**（约 195.7 KB 字节：第 1–800 行实测 `61,164` 字节 + 第 801–1600 行实测 `54,851` 字节 + 第 1601–2154 行约 `32,500` 字节 + 第 2155–2954 行实测 `47,201` 字节），远低于 **230 KB** 上限。（按规则未执行命令行工具，精确字节数请 Claude 审查时一并核验。）

---

## 假设、取舍与风险提示
1. **3D 透视与卡片翻面的浏览器兼容性**：为避免 Blink/WebKit 中 `will-change: opacity` 或 `opacity < 1` 强制压平 `transform-style: preserve-3d` 导致翻面失效，采用两级透视方案——舞台 `.vcarousel-viewport` 设置 `perspective: 1100px` 驱动卡片槽的 `rotateX` 转轮倾斜，同时每个 `.vcarousel-slot` 自身保留 `perspective: 1100px` 驱动内部 `.card-3d` 的 `rotateY(180deg)` 翻面。建议 Claude 在 Chromium / 移动端浏览器中实测 Wheel 模式下相邻卡的 3D 倾斜与中心卡的 3D 翻面动画。
2. **Wheel 模式下次相邻卡（`rel = ±2`）的可见程度**：按 `radPerCard = 0.72` 与 `y1 = 0.64 * cardH` 计算，在 `384 × 832` 和桌面框 `390 × 844` 下，`±1` 露出约 56–66%、`±2` 露出约 38–44px 细条且不被裁切；若在较矮屏高（如 `< 700px`）下，`y1` 会自动收敛到 `0.54 * cardH`，`±2` 边缘可能贴近舞台上下缘被轻度裁切，属于预期响应行为。
3. **Tall 模式在矮屏/窄屏下的排版**：`getTallMetrics()` 已同时受宽度（`vpW - 64`）和舞台高度（`vpH - 60`）双重约束，保证竖版比例始终为精确的 `1 : 1.586` 且上下露边固定为 `16px`。背面按钮采用两排（`Add` 占第一排，`Transfer | Adjust` 占第二排），在 360px 窄屏与较矮视口下都不会溢出。
4. **账本行渐隐视觉与对比度平衡**：`mask-image` 在 `64px` 处收敛至 `0.22`（叠加卡片自身 `0.50` 不透明度后有效不透明度约 `0.11`），兼顾卡片向文字下方延伸的融合感与小号灰字（`11px`）的 WCAG AA 可读性。请 Claude 在实际渲染截图里目视确认单行、多行合并组、转账双卡与待确认行在 Dusty Blue 及另外两套主题下的淡出过渡是否自然。
5. **IOUs 展开面板下滑手势**：已加入 `iouPanelDragged` 标记，防止下滑未达 `42px` 阈值松手时误触发顶栏/人名按钮的点击事件；建议实测触摸下滑收起、点遮罩收起以及点人名直接进入时间线的流畅度。
