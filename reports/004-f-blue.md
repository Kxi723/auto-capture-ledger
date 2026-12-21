# 任务 004 报告：第四轮微调（Dusty Blue，风格 F）

## 改动的文件
1. 修改：`design/prototypes/f-blue.html`
2. 创建：`reports/004-f-blue.md`

---

## 各项改动与具体数值

### 0. 默认配色改为 Dusty Blue
- HTML 根元素改为 `<html lang="en" data-theme="haze">`。
- JS 初始状态 `state.theme = 'haze'`，初始化调用 `applyTheme('haze', false)`；Me → Theme 默认选中 **Dusty Blue**，Sky Blue（`sky`）与 Powder & Navy（`navy`）仍保留可切换。
- 桌面端侧边说明标题同步更新为 `Style F · Dusty Blue` / `Dusty Blue · Revision F`。

### 1. 待确认行取消左右缩进，与普通行完全对齐
- `.pending-slot`：`padding: 4px 0`（取消左右 6px 缩进，仅保留上下 4px 间距）。
- `.tx-swipe-wrap.is-pending`：`border-radius: 6px`、`border: 1.5px solid var(--pending-accent)`、`box-shadow: 0 2px 8px var(--pending-shadow), 0 1px 2px rgba(20, 33, 54, 0.04)`。
- `.tx-row.pending`：行高保持 `48px`，内边距调整为 `padding: 0 12.5px 0 62.5px`、`border-radius: 4.5px`，精确抵消左右各 `1.5px` 边框宽度，使文字起点的 x 坐标（`64px`）与右侧金额/标签终点（距右 `14px`）和普通行完全一致；同时 `.tx-row.pending .row-card-rail` 设为 `left: -1.5px; width: 56px`。

### 2. 行内付款卡片：放大、降不透明度、只露左上角标记、6 色区分
- **尺寸与定位**：
  - 单行卡片：`104 × 66px`（约为原 `62 × 39px` 的 1.68 倍），`border-radius: 8px`，`transform-origin: 0 0`，`transform: rotate(35deg)`，`left: 6px; top: 2px`。
  - 合并多行卡片：宽度 `Math.min(300, Math.round(104 + (n - 1) * 58))`（按 `1.586:1` 算高），`left: 6px`，`top: Math.min(24, 2 + (n - 1) * 7)`，同样只露出左上角并顺时针旋转 35°。
  - 转账双卡：底层 `96 × 60px`（`left: 3px; top: -2px; rotate(22deg)`，`opacity: 0.45`），顶层 `92 × 58px`（`left: 9px; top: 11px; rotate(35deg)`，`opacity: 0.54`）。
- **不透明度**：普通/合并行卡片 `opacity: 0.50`（转账底层 `0.45`、顶层 `0.54`）。
- **左上角标记**：
  - 行内 `.mini-card-mark`：图标 `9.5 × 9.5px` + 大写短称 `6.8px`（`font-weight: 800; letter-spacing: 0.04em`），6 个账户标记依次为 `E-WALLET`、`SAVINGS`、`CASH`、`TRANSIT`、`GOLD`、`SGD`（储蓄卡自定义月夜山岭卡面同样在左上角叠加显示 `SAVINGS`）。
  - Accounts 页大卡片同步增加左上角 `.card-corner-mark` 胶囊（图标 `13px` + 大写短称 `10.5px`、`font-weight: 800`）。
- **6 个账户卡面色值**：
  - `E-wallet` (`.skin-ewallet`)：`linear-gradient(135deg, #2D83E6 0%, #1B5DB5 100%)`，文字 `#FFFFFF`（亮钴蓝）
  - `Savings` (`.skin-custom`)：`linear-gradient(180deg, #1B365D 0%, #4974AA 54%, #9BC0E6 100%)`，文字 `#FFFFFF`（深午夜蓝顶 + 月夜山岭）
  - `Cash` (`.skin-cash`)：`linear-gradient(135deg, #4F7E8C 0%, #325864 100%)`，文字 `#FFFFFF`（青灰钢蓝）
  - `Transit card` (`.skin-transit`)：`linear-gradient(135deg, #6458C2 0%, #443996 100%)`，文字 `#FFFFFF`（靛蓝紫）
  - `Gold` (`.skin-gold`)：`linear-gradient(135deg, #DEC078 0%, #B28E3E 100%)`，文字 `#2D2008`（香槟金）
  - `SGD cash` (`.skin-sgd`)：`linear-gradient(135deg, #B4C1D0 0%, #8595A8 100%)`，文字 `#182638`（冷银灰）

### 3. 日历放大
- `.cal-drawer`：`margin: 0 -8px`（配合 `.ledger-chrome` 的 12px 左右内边距，距屏边仅 4px）；`.cal-card`：`padding: 8px 4px 10px`、`border-radius: 14px`。
- `.cal-grid`：`gap: 3px`；`.cal-weekdays`：`font-size: 11.5px`。
- `.cal-cell`：`height: 58px`（≥ 56px）、`border-radius: 11px`、`gap: 3px`。
- `.cal-day-num`：`font-size: 15px`；`.cal-day-amt`：`font-size: 12px`。
- 下拉展开 / 上推收起交互不变，抽屉高度仍动态读取 `calDrawerInner.scrollHeight`。

### 4. Total assets 区块压低至 ≤ 72px，金额字号不变
- `.assets-hero`：`padding: 8px 14px 9px`、`border-radius: 16px`、`margin-bottom: 12px`。
- 第一行 `.assets-top`（`height: 18px`）：左侧 `Total assets`（`12px`），右侧眼睛按钮（`34 × 34px`，负外边距 `-8px` 不撑高行高）。
- 第二行 `.assets-bottom`（`align-items: baseline; margin-top: 2px`）：左侧 `#totalAssetsVal` 保持原字号 **`27px`**（`line-height: 1.12`），右侧 `#totalAssetsSub` 为 `11px` 单行文字 `Incl. S$ 40.00 @ 3.30`。
- 区块总高度约 **69px**（≤ 72px）。

### 5. 账户卡片放大
- `.vcarousel-layout`：`gap: 8px`，右侧 `.vcarousel-rail` 宽 `32px`（合计预留 `40px`）。
- `.vcarousel-viewport`：`height: 276px`（`<= 375px` 屏宽为 `256px`），采用 Flex 居中承载 `.vcarousel-slot`。
- `.vcarousel-slot`：`width: calc(100% - 6px)`、`aspect-ratio: 1.586 / 1`（384px 宽下卡片约 `310 × 195.5px`；390px 桌面框下约 `300 × 189px`）。
- 新增 `getVCardStepPx()` 按当前视口尺寸动态计算步长（公式 `vpH/2 - 24 + 0.45 * cardH`），确保上下相邻卡片稳定各露出约 `24px`。
- 卡面与背面内容同步放大：正面 `.card-name` `19px`、`.card-sub` `12px`、`.card-last4` `14.5px`；背面 `.card-back` 内边距 `15px 18px`、`.back-balance` `26px`、`.back-title` `13.5px`、`.back-flow-val` `13.5px`、`.back-action-btn` 高度 `35px` / 字号 `12.5px`。

### 6. 删除账户页 Recent 区块
- 移除 `#screen-accounts` 中的 `.panel-card`（`accountRecentTitle` / `accountRecentList`）。
- 清理不再使用的 `.panel-card`、`.panel-head` 样式，删除 `renderAccountRecent()` 及所有调用处，并移除 `state.accounts` 中仅供 Recent 使用的 `fallbackRecent` 数据。
- 账户页顺序为：Total assets（~69px）→ 卡片轮播（276px）→ IOUs（~158px），总高度约 `526px`，在 `384 × 832` 下无需滚动即可完整展示。

---

## 文件大小
- `design/prototypes/f-blue.html`：总计 2,695 行，约 **182 KB**（前 2,400 行实测 165,288 字节 + 末尾 295 行约 17 KB），远小于 220 KB 上限。（因遵循规则未执行命令行工具，未运行 `stat`/`wc` 获取精确到个位字节的总数，请 Claude 审查时一并核验。）

## 假设、取舍与风险提示
1. **SGD 银灰卡面在 0.50 不透明度下的可读性**：将 `.skin-sgd` 渐变略微加深至 `#B4C1D0 → #8595A8` 并搭配深石板色 `#182638` 文字，确保在白色列表行底色上以 `opacity: 0.50` 显示时依然清晰可辨。
2. **行内卡片坐标原点**：将 `.mini-card` 的 `transform-origin` 改为 `0 0`（左上角），以保证单行与多行合并卡片在顺时针旋转 35° 后，左上角的图标与大写短称都能稳定落在左侧 56px 裁切区内。请 Claude 在浏览器中实测 360px / 384px / 390px 宽度下 `E-WALLET`（最长 8 字符）及转账双卡的裁切效果。
3. **日历展开高度**：日历格高增至 `58px` 后，6 行月份展开高度约 `410px`，在 832px 屏高下仍留有空间显示顶部条、摘要条和下方列表；请确认在 360px 窄屏下 7 列数字金额无挤压。
4. **窗口缩放与轮播步长**：已补充 `resize` 监听以在账户页动态重算 `getVCardStepPx()`；建议 Claude 在 384×832 与 360×800 视口下验证上下露边是否保持约 24px、以及账户页整体无需滚动。
