# 任务 020：付款通知（Payment notifications）

## 背景
阶段 2 的第一步，见 `docs/PLAN.md` 第 7.2 节。App 在项目主人允许后，收集三个付款 App 的通知，用来写识别规则。**收集、过滤、保存都已经由 Claude 写好并测试过**，你只负责画面：读 `CaptureUiState`，调用 `CaptureActions`。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。不要加本文件以外的提示文字、角标或装饰，同一个信息不要重复出现。
- 只用蓝色系设计令牌。界面只有英文，不用 emoji。

## Claude 已准备好的文件（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/capture/CaptureViewModel.kt` | `CaptureUiState`（`loading`、`allowed`、`captures`）、`CaptureUi`（`app.label`、`title`、`text`、`postedAt`、`sample`） |
| `ui/capture/CaptureRoute.kt` | `CaptureActions`：`onBack`、`onOpenAccessSettings`、`onCopy(text)`、`onDelete(id)`、`onClear`。系统返回键已处理 |
| `domain/CaptureRules.kt` | `PaymentApp`（`HLB`、`SAMSUNG_WALLET`、`TNG`，各有 `label`）、`maskDigits` |
| `ui/recurring/`、`ui/categories/` | **样式参考**：顶栏、卡片、表单、空状态。新画面要看起来是同一套。里面的 private 函数请在自己的文件里另写 |

这些 API 不够用时，**不要改它们**，在报告里写明需要什么。

## 允许修改 / 创建的文件
1. 替换：`ui/capture/CaptureScreen.kt`（现在是占位）。**保留签名** `fun CaptureScreen(state: CaptureUiState, actions: CaptureActions, modifier: Modifier = Modifier)`。
2. 新建（放在 `ui/capture/` 下）：例如 `CaptureDetailSheet.kt`。
3. 修改：`app/src/main/res/values/strings_capture.xml`，只追加，名称以 `capture_` 开头。
4. 新建：`app/src/test/java/com/itskxi/money/ui/capture/CaptureScreenshotTest.kt`、`reports/020-capture-screen.md`。

---

## 画面

### A. 主画面
- 顶栏：返回箭头、标题 `Payment notifications`；`captures` 不为空时，右侧有文字按钮 `Clear`，点了先弹确认框（标题 `Delete all captured notifications?`，按钮 `Delete`、`Cancel`）。
- 状态卡片：
  - `allowed` 为 false：标题 `Notification access is off`；说明 `Allow it to collect payments from HLB Connect, Samsung Wallet and TnG eWallet. Other apps are never read.`；主按钮 `Allow access`（`onOpenAccessSettings`）。
  - `allowed` 为 true：标题 `Collecting payment notifications`，左边一个小的 `Check` 图标（`accentInk`）；说明 `HLB Connect, Samsung Wallet and TnG eWallet. Kept on this phone for 30 days.`；右侧文字按钮 `Settings`（`onOpenAccessSettings`）。
- 列表（`LazyColumn`，稳定的 `key`），按日期分组：日期小标题（`Today`、`Yesterday`、`Sat, 19 Dec`），每条一张小卡片：第一行左边是 `app.label`（12sp SemiBold `accentInk`）、右边是时间 `13:07`（`inkMuted`）；第二行标题（14sp SemiBold，一行，没有就不显示）；第三行正文（13sp `inkSecondary`，最多两行）。点了打开 B。
- `captures` 为空且 `allowed` 为 true：居中小字 `Nothing yet. Pay as usual and check back.`

### B. 详情（`ModalBottomSheet`，正文拆成可单独截图的 `CaptureDetailContent`）
1. 标题是 `app.label`，下面小字是完整时间 `20 Dec 2026, 13:07`。
2. 原文：标题和正文，完整显示，在 `bgCanvas` 底的圆角框里。
3. 小标题 `Sample to share`，下面是多行输入框，预填 `capture.sample`，可以编辑（本地 `rememberSaveable`，最少 4 行）。
4. 输入框下面小字：`Numbers are hidden. Replace names yourself before you copy.`
5. 主按钮 `Copy sample`（`onCopy(编辑后的文字)`，文字为空时不可按，按了不关闭），下面文字按钮 `Delete`（`swipeDelete` 色，调用 `onDelete` 并关闭）。
6. 键盘弹出时要能滚动到按钮：`imePadding()` 放在 `verticalScroll` **之前**。

## 通用要求
- 所有文字写进 `strings_capture.xml`，日期用 `DateTimeFormatter` 加 `Locale.ENGLISH`。没有写死的颜色。
- 可点击的地方至少 40dp 高，图标按钮要有 `contentDescription`。
- 画面级 Composable 写 KDoc 和 `@Preview`。**假数据一律虚构**（例如 `RM 4.50`、`Kopi Stall`），不要写真实银行通知的内容。不新增依赖。

## 截图测试
参考 `ui/ious/IousScreenshotTest.kt`。截：`capture-off`、`capture-empty`、`capture-list`、`capture-detail`。图片存到 `build/outputs/roborazzi/<名称>.png`。

## 验收标准
1. 只改动了上面列出的文件；Claude 的文件原封不动。
2. 所有操作通过 `CaptureActions` 回调。
3. 有 KDoc、`@Preview` 和截图测试。
4. 报告写明：改动的文件、取舍、不确定的地方。
