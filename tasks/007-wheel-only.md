# 任务 007：第七轮微调（风格 I）

## 背景
项目主人看过第六版 `h-blue.html` 后，对账户页再提出 3 处调整。
Claude 已经把 `h-blue.html` 复制成 `design/prototypes/i-blue.html`（标题已改为 Style I）。**这次直接修改 `i-blue.html`**，只做下面 3 项，其余一切保持原样。

## 本任务对 GEMINI.md 的例外
同任务 001–006：HTML 原型不适用“strings.xml / KDoc / @Preview”；其余规则照旧（尤其第 7 条：**保留 Claude 审查时做过的修正**，例如 `.tx-row.pending` 的 `padding: 0 13.2px 0 63.2px`）。全英文、无 emoji。

## 允许修改 / 创建的文件
1. 修改：`design/prototypes/i-blue.html`
2. 创建：`reports/007-i-blue.md`

---

## 1. 删除账户页标题
- 删除账户页顶部的 `<h2 class="page-title">Accounts</h2>`（约第 896 行）以及它所在的整条顶栏 `.page-topbar`（如果顶栏只剩这两个元素）。
- 删除后 `Total assets` 区块直接位于账户页最上方（保留合适的上边距，避开状态栏区域，约 12px）。
- 卡片舞台随之变高，占满腾出来的空间。
- **只删账户页的标题**；Stats 和 Me 页面的标题保持不变。

## 2. 删除 Tall 布局，只保留 Wheel
- 删除 `Wheel | Tall` 切换按钮（`#layoutToggle`，约第 897 行）。
- 删除 Tall 布局的全部 CSS（`.mode-tall …`）和 JS（布局切换状态、竖版卡面的渲染分支、Tall 专用的位置计算等），不要留下无用代码或报错。
- 账户页始终使用 Wheel 布局（第六版的正面转轮效果），功能不变：上下滑动循环、舞台内拖动不带动页面、点卡翻面。

## 3. 翻面改成“由下往上”
- 目前翻面绕竖轴左右翻（`rotateY(180deg)`，约第 490、497 行）。改成**绕横轴、由下往上翻**：点击卡片时，卡片的**下边缘向上、朝屏幕外翻起**，翻过上边缘后露出背面；再点一次按相反方向翻回。
- 实现：正面和背面都改用 `rotateX`（背面预先 `rotateX(180deg)`，翻面时 `.card-3d.flipped` 用 `rotateX(-180deg)` 或 `rotateX(180deg)`，**以视觉上下边缘先抬起为准**，请实际确认方向）；保持 `backface-visibility: hidden`、透视距离和原来的动画时长与缓动。
- 翻到背面时，背面内容必须是**正的**（文字不能上下颠倒）。
- 切换卡片时自动翻回正面的行为保持不变。
- Compose 对应：`graphicsLayer { rotationX = … ; cameraDistance = … }`，背面内容在 rotationX 超过 90° 后显示并额外旋转 180° 摆正。

---

## 验收标准
1. 账户页没有 `Accounts` 标题；Total assets 在最上方；卡片舞台更高。
2. 没有 `Wheel | Tall` 切换，没有任何 Tall 相关的 CSS / JS 残留；Wheel 的所有交互正常。
3. 点卡片时由下往上翻面，背面文字是正的；再点翻回；切换卡片自动翻回。
4. 其余一切保持第六版的样子和功能（包括 Claude 的对齐修正）；全英文、无 emoji、无外部资源、无控制台错误、360–430px 无横向滚动、文件不超过 230 KB。
5. 报告写明改动内容和**文件的实际字节数**。
