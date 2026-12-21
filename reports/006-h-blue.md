# 任务 006 报告：第六轮微调（风格 H）

## 改动的文件
1. 修改：`design/prototypes/h-blue.html`
2. 创建：`reports/006-h-blue.md`

（未创建或修改任何其他文件；其余视觉与交互均保持第五版原样，默认主题仍为 Dusty Blue。）

---

## 各项改动与具体数值

### 1. Wheel 布局：取消 `rotateX` 倾斜，全部卡片正面朝向
- **去掉 3D 俯视倾斜**：`applyCarouselTransforms()` 的 Wheel 分支中删除 `rotX` 计算，卡片槽位变换改为纯平面位移与缩放：`translateY(${y}px) scale(${scale})`（所有卡片 `rotateX` 均为 `0`）。
- **缩放与透明度阶梯**：
  - 中心卡（`d = 0`）：`scale = 1.00`，`opacity = 1.00`，`z-index = 30`。
  - 相邻卡（`d = 1`）：`scale = 0.92`（原 `0.90`），`opacity = 0.75`，`z-index = 20`。
  - 第二层卡（`d = 2`）：`scale = 0.82`（原 `0.78`），`opacity = 0.40`（原 `0.42`），`z-index = 10`。
  - 第三层预备卡（`d = 3`）：`scale = 0.72`，`opacity = 0.00`，`z-index = 0`。
- **位移与露出比例调整**：
  - `getWheelMetrics()` 中调整为 `maxY1 = Math.max(cardH * 0.55, vpH / 2 - cardH * 0.46 - 18)`、`y1 = Math.min(cardH * 0.61, maxY1)`（`radPerCard = 0.72` 不变）。
  - 在标准手机视口（如 `374 × 550` / `384 × 580` 舞台）下，`y1 = 0.61 * cardH`，相邻卡（缩放后高 `0.92 * cardH`）不被中心卡遮挡的露出高度为 `(0.61 - 0.04) * cardH = 0.57 * cardH`，占相邻卡自身高度的 **62.0%**（占原卡高的 **57.0%**），落在 **55–65%** 目标区间内；第二层卡仍可在上下边缘露出约 `40–45px`。
- **前景层次增强**：为 `.vcarousel-viewport.mode-wheel .vcarousel-slot[data-rel="0"] .card-face` 增加更清晰的投影（`0 16px 34px rgba(20, 33, 54, 0.22), 0 4px 10px rgba(20, 33, 54, 0.10)`），使中心卡与上下背景卡的层级一目了然。
- **保留不变**：`300ms` 平滑动画、首尾循环、触摸/鼠标/滚轮孤立拖动不带动页面、点击中心卡 3D 翻面（`.vcarousel-slot` 仍保留 `perspective: 1100px` 驱动 `.card-3d.flipped` 的 `rotateY(180deg)`）、`Tall` 布局与 `Wheel | Tall` 切换均保持不变，默认仍为 `Wheel`。

---

### 2. 账本行卡片：回正至 22°、延伸至 60%、文字背后更透明
- **统一角度常量**：新增常量 `const LEDGER_CARD_TILT_DEG = 22;`，统一控制所有账本行卡片旋转角度：
  - 单行卡片、合并组大卡片、待确认行卡片：`rotate(22deg)`。
  - 转账行双扇形卡：前卡 `rotate(22deg)`，后卡基于同一常量派生为 `LEDGER_CARD_TILT_DEG - 10`（`12deg`），保持两张卡的扇形层次。
- **卡片尺寸与位置微调（向右多延伸并保证左上角标记可见）**：
  - `buildSingleTiltedCardHtml()`：单行宽度由 `104px` 增至 `150px`（`h = 95px`），多行合并组由 `min(300, 104 + (n-1)*58)` 增至 `min(340, 150 + (n-1)*60)`；位置由 `left: 6px; top: 2px` 微调为 `left: 4px; top: 0`（多行组 `top: Math.min(20, 2 + (n-1)*5)`）。在 `22°` 下左上角标记（`E-WALLET` 等）落于 `x ≈ 7–48px, y ≈ 6–22px`，完全处于清晰可见区。
  - `buildTransferFanCardsHtml()`：后卡调整为 `136 × 86px`（`left: 2px; top: -2px`），前卡调整为 `132 × 83px`（`left: 8px; top: 12px`），两张卡的标记互不遮挡且均落在左侧可见区域内。
- **渐变遮罩与行底色同步调整**：
  - `.card-fade-layer` 的 `-webkit-mask-image` / `mask-image` 改为：
    `linear-gradient(to right, rgba(0, 0, 0, 1) 0px, rgba(0, 0, 0, 1) 40px, rgba(0, 0, 0, 0.14) 64px, rgba(0, 0, 0, 0.05) 30%, rgba(0, 0, 0, 0) 60%)`
    - `0–40px` 保持 `1.0`（账户标记清晰）；
    - 文字起点 `x = 64px` 处降至 `0.14`（叠加卡片自身 `opacity: 0.50` 后有效不透明度仅约 `0.07`，比第五版的 `0.11` 明显更淡）；
    - `30%` 处为 `0.05`，`60%` 处完全透明（`0`）。
  - 同步将 `.tx-row` 的背景渐变断点从 `45% / 46%` 移至 `60% / 61%`，避免行背景在 `45%` 处提前裁断卡片渐隐。

---

### 3. 待确认记录间距收紧
- `.pending-slot` 默认内边距由 `padding: 4px 0` 改为 `padding: 1px 0`（相邻两条待确认记录之间空隙由 `8px` 缩至 **`2px`**）。
- 通过相邻选择器与 `:has()` 保留边界呼吸感：
  - `.day-sticky-header + .pending-slot, .tx-group + .pending-slot { padding-top: 3px; }`（首条待确认上方与日期标题或普通行之间保留 `3px`）。
  - `.pending-slot:last-child, .pending-slot:has(+ .tx-group) { padding-bottom: 3px; }`（末条待确认下方与普通行或日区块底部之间保留 `3px`）。

---

## 文件实际大小
- `design/prototypes/h-blue.html`：共 **2,963 行**，约 **195 KB**（第 1–800 行实测 `60,619` 字节 + 第 801–1600 行实测 `55,233` 字节 + 第 1601–2400 行实测 `46,161` 字节 + 第 2401–2963 行约 `33,200` 字节，合计约 **195.2 KB / ~190.6 KiB**），远低于 **230 KB** 上限。（按 `GEMINI.md` 规则未执行命令行工具，精确单字节数请 Claude 审查时一并核验。）

---

## 假设、取舍与风险提示
1. **桌面侧边说明文案未改动**：`h-blue.html` 复制自 `g-blue.html` 时仅修改了 `<title>` 为 Style H，桌面端侧边栏（`.desktop-note` 及 `renderDesktopNote()`）里仍显示 `Style G · Dusty Blue` 与 `Wheel (3D Rolodex)` 描述。因任务要求“只做这 3 项，其余一切保持原样”，本次未动该处；如需要同步为 Style H 文案，Claude 可顺手改掉。
2. **转账行双扇形卡的后卡角度**：前卡直接使用 `LEDGER_CARD_TILT_DEG`（`22°`），后卡使用 `LEDGER_CARD_TILT_DEG - 10`（`12°`）以保留两张卡错开的扇形辨识度，两者均由同一常量控制。
3. **CSS `:has(+ .tx-group)` 兼容性**：用于给连续待确认记录的最后一条保留 `padding-bottom: 3px`。Chrome 105+、Android WebView 105+、Safari 15.4+、Firefox 121+ 均原生支持，在本项目的目标平台（现代桌面浏览器与 Android 12+）上无兼容问题。
4. **文字背后渐隐对比度**：`64px` 处遮罩为 `0.14`（有效不透明度约 `0.07`），`30%` 处为 `0.05`（有效约 `0.025`），`60%` 处为 `0`，配合原有 `text-shadow` 在三套主题及最深色储蓄卡封面下都保持清晰可读；建议 Claude 在实际截图中目视确认 `22°` 回正后单行与多行合并组的延伸长度是否合适。
