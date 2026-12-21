# 任务 007 执行报告：第七轮微调（风格 I / 仅保留 Wheel）

## 1. 改动文件
1. 修改：`design/prototypes/i-blue.html`
2. 创建：`reports/007-i-blue.md`

（未改动或创建任何其他文件。）

## 2. 改动内容明细

### 2.1 删除账户页标题
- 删除 `#screen-accounts` 顶部的整条 `.page-topbar`（包含 `<h2 class="page-title">Accounts</h2>` 与 `#layoutToggle`）。
- 将 `.assets-wrap` 的内边距从 `2px 16px 8px` 调整为 `12px 16px 8px`，使 `Total assets` 区块直接位于账户页最上方，并保留 `12px` 上边距避开状态栏区域。
- `.card-stage-wrap` 为 `flex: 1; min-height: 0;`，自然占满顶栏腾出的垂直空间，`getWheelMetrics()` 会按新的 `vp.clientHeight` 动态计算转轮几何尺寸。
- Stats 与 Me 页面的 `.page-topbar` 与 `.page-title` 保持不变。

### 2.2 删除 Tall 布局，仅保留 Wheel
- **HTML**：删除 `#layoutToggle` 切换按钮；移除 `#carouselViewport` 上不再需要的 `mode-wheel` 类；同步更新右侧说明栏 `<aside class="desktop-note">` 的文案（改为 Style I / Revision I，去除 `Wheel | Tall` 与 `Tall` 描述）。
- **CSS**：删除 `.seg-toggle`、`.seg-btn`、`.seg-btn.active`、整段 `/* Tall (Portrait 1 : 1.586) Card Overrides */`（`.mode-tall …`）以及仅 Tall 使用的 `.back-balance-lbl`；将原 `.vcarousel-viewport.mode-wheel .vcarousel-slot` 与中心卡阴影规则直接合并到 `.vcarousel-slot` 与 `.vcarousel-slot[data-rel="0"] .card-face`。
- **JS**：
  - 删除 `state.cardLayout` 字段、`getTallMetrics()`、`setCardLayout()` 以及 `#layoutToggle` 点击事件监听。
  - 精简 `applyCarouselTransforms()`、`renderCarousel()` 和 `initCarouselInteraction()`，移除所有 `isTall` / `cardLayout === 'tall'` 分支，统一固定为 Wheel 布局（`rels = [-3, -2, -1, 0, 1, 2, 3]`，拖动阈值 `42px`，拖动单位 `getWheelMetrics().y1`）。
  - 清理 `buildCardHtml()` 中仅 Tall 使用的 `.back-balance-lbl` 与 `.primary-act` 类。
  - 将 `renderDesktopNote()` 中的标签文案更新为 `Style I · <theme>`。

### 2.3 卡片翻面改为“由下往上”
- 将 `.card-3d.flipped` 从 `transform: rotateY(180deg)` 改为 `transform: rotateX(180deg)`。
- 将 `.card-back` 从 `transform: rotateY(180deg)` 改为 `transform: rotateX(180deg)`。
- **方向确认**：按 CSS 3D 坐标系（`+X` 向右、`+Y` 向下、`+Z` 指向屏幕外/观察者），`rotateX(+θ)` 会将卡片下边缘 `(0, +y, 0)` 映射到 `(0, y cos θ, +y sin θ)`，即下边缘先朝屏幕外（`+Z`）抬起并向上翻转，翻过上边缘后露出背面；再点一次从 `180deg` 回到 `0deg`，按相反方向翻回。
- 背面预先旋转 `rotateX(180deg)`，在 `.card-3d.flipped` 叠加 `rotateX(180deg)` 后总变换为 `360deg`（恒等），背面内容完全正立、不会上下颠倒。
- 保留 `backface-visibility: hidden`、`perspective: 1100px`、`var(--dur-flip)`（`420ms`）与 `var(--ease-decel)`，以及切换卡片时自动重置 `state.flippedCard = false` 的行为。

### 2.4 保留项确认
- 保留了 Claude 审查时的对齐修正（例如 `.tx-row.pending` 的 `padding: 0 13.2px 0 63.2px`）。
- 保持默认 Dusty Blue（`data-theme="haze"`）、全英文、无 emoji、单文件自包含、无外部资源。

## 3. 文件大小说明
- `design/prototypes/i-blue.html` 修改后共 `2,852` 行（相比修改前净删 `111` 行）。
- 受 `GEMINI.md` 第 3 条约束（不执行任何命令），无法运行终端命令直接 `stat` 精确总字节数；通过 `read_file` 分段确认第 1–2400 行为 `162,831` 字节（`61,839 + 53,341 + 47,651`），剩余 452 行约 `29 KB`，估算总大小约 `192 KB`（远低于 `230 KB` 上限），请 Claude 审查时核对精确字节数。

## 4. 假设、取舍与请 Claude 留意的风险点
1. **桌面侧边栏说明同步**：原 `i-blue.html` 的 `<aside class="desktop-note">` 与 `renderDesktopNote()` 中仍保留着 `Style G` 与 `Switch Wheel | Tall` 文案，已一并更新为 `Style I` 并移除 `Tall` 提示，避免页面文字与实际功能矛盾。
2. **背面标签清理**：`.back-balance-lbl`（`Available balance`）原在 Wheel 模式下始终为 `display: none`，仅在 Tall 模式下显示；删除 Tall 时已连同该隐藏节点一起清理，Wheel 模式背面视觉与第六版完全一致。
3. **3D 翻面视觉复核**：建议 Claude 在无头浏览器或桌面浏览器中点击中心卡片，实际目视确认下边缘先朝外抬起、翻面过程中无裁剪遮挡、背面文字方向与点击响应正常。
4. **舞台高度变化下的转轮间距**：删除 `.page-topbar` 后 `#carouselViewport` 高度增加约 `36px`，`getWheelMetrics()` 中 `y1 = Math.min(cardH * 0.61, maxY1)` 仍以 `cardH * 0.61` 为上限，不会把相邻卡片拉得过散，同时上下方留白更充裕，建议在 390×844 与 360px 宽度下核对一次视觉效果。
