# 任务 016：马币 / 新币的画面

## 背景
规格见 `docs/DESIGN.md` 第 1 至 4、6、7 节和 `docs/PLAN.md` 第 10 节。**换算、汇率、保存、统计都已经由 Claude 写好并测试过**，你只负责在现有画面上加入下面几处。

**注意：另一个 Gemini 任务（017 周期记账）会同时进行。** 绝对不要碰 `ui/recurring/`、`strings_recurring.xml`、`ui/me/`、`ui/MoneyApp.kt`。

### 项目主人的风格要求（务必遵守）
- **干净、顺滑、不拥挤**。平常只用马币时，画面几乎不变。不要加本文件以外的提示文字或装饰。
- 只用蓝色系设计令牌。界面只有英文，不用 emoji。

## Claude 已准备好的（只读，不要修改）
| 文件 | 内容 |
|---|---|
| `ui/add/AddEntryViewModel.kt` | `AddEntryUiState` 新增 `currency`、`converted`、`usesRate`、`rateMicros`、`rateDate`、`accountCurrency`；`AccountOption.currency`；`TransferShortcutUi.currency`；`EntryProblem.RateMissing` |
| `ui/add/AddEntryRoute.kt` | `AddEntryActions.onToggleCurrency`、`onSetRate(rateMicros 或 null)` |
| `domain/Fx.kt` | `MYR`、`SGD`、`parseRateMicros(text)`、`rateText(rateMicros)` |
| `domain/AccountDraft.kt` | `AccountDraft.currency`（只在新建时有效） |
| `ui/ledger/LedgerModel.kt` | `LedgerRowUi.originalAmountMinor`、`originalCurrency`、`toAmountSen`、`fxRateMicros` |
| `ui/Format.kt` | `formatMoney(sen, currency, hide, signed)`：S$ 和 RM 都用它 |

## 允许修改的文件
1. `ui/add/AddEntryScreen.kt`、`ui/add/TransferPanel.kt`、`ui/add/EntryPickers.kt`
2. `ui/accounts/AccountEditorSheet.kt`
3. `ui/ledger/EntryDetailSheet.kt`
4. `app/src/main/res/values/strings.xml`：分别追加在 `Add entry`、`Accounts`、`Ledger` 段落里，前缀沿用 `add_`、`accounts_`、`ledger_`
5. 测试：`ui/add/` 和 `ui/accounts/` 现有的截图测试文件，只追加
6. 新建 `reports/016-currency-ui.md`

---

## 画面

### A. 记一笔：币种按钮和换算（`AmountPanel`）
- 金额用 `formatMoney(amountSen, currency)`。
- 金额卡片右侧垂直居中放一个胶囊按钮，写当前币种 `MYR` 或 `SGD`，旁边一个小的 `Transfer` 图标。约 34dp 高，点击范围至少 44dp。MYR 时 `bgSubtle` 底 `inkSecondary` 字；SGD 时 `bgAccentSoft` 底 `accentInk` 字。点了调用 `onToggleCurrency`。`contentDescription` 例如 `Currency MYR, tap for SGD`。
- `usesRate` 为 true 时，金额下面多一行（用很短的 `AnimatedVisibility` 展开）：
  - 有汇率：左边 `≈ RM 38.51`（`converted`，为 null 时不写），右边可点的 `1 SGD = RM 3.2091` 加一个小 `Edit` 图标。`rateDate` 不为 null 时在汇率后面写日期 `· 18 Dec`。
  - 没有汇率：整行是可点的 `Set the exchange rate`（`accentInk`）。
- 点汇率打开对话框（样式参考 `TransferFeeDialog`）：标题 `Exchange rate`，前缀 `1 SGD = RM`，`KeyboardType.Decimal`，预填 `rateText(rateMicros)`；`parseRateMicros` 为 null 时不能保存，并显示 `Enter a rate between 1 and 10`；按钮 `Save`、`Cancel`；`rateDate` 为 null 且已有汇率时，另有 `Use today's rate`（调用 `onSetRate(null)`）。
- `RateMissing` 的提示文字：`Set the exchange rate first`。

### B. 记一笔：其他地方
- 手续费按 `accountCurrency` 显示，手续费对话框的前缀跟着变（`TransferFeeDialog` 增加参数 `currency: String = MYR`）。
- 常用转账芯片的金额用 `shortcut.currency`。
- `AccountPickerSheet`：SGD 账户的名字右边写小字 `SGD`（`inkMuted`）；MYR 账户什么都不加。

### C. 新增账户（`AccountEditorSheet`）
- 只在新增时，名称下面加一个两格分段切换 `MYR (RM)` | `SGD (S$)`，默认 MYR，样式和 App 里其他分段切换一致。期初余额的前缀跟着变，币种通过 `AccountDraft.currency` 传出去。
- 编辑时不显示币种（不能更改）。

### D. 账本的记录详情（`EntryDetailContent`）
- `originalCurrency` 不为 null：多一行 `Original`，值是 `S$ 12.00`。
- `toAmountSen` 不为 null：多一行 `Received`，按 `toAccount.currency` 显示。
- `fxRateMicros` 不为 null：多一行 `Rate`，值是 `1 SGD = RM 3.2091`。
- 金额遵守 `hideAmounts`。

## 截图测试
追加：`add-sgd`（SGD 12.00，有换算和汇率）、`add-sgd-no-rate`、`add-rate-dialog`（渲染不了对话框时，改为直接渲染它的内容）、`accounts-editor-sgd`。图片存到 `build/outputs/roborazzi/<名称>.png`。现有截图除了新增的币种按钮和分段切换，不应该有其他变化。

## 验收标准
1. 只改动了上面列出的文件，已有的布局和数值不改。
2. 所有文字在 `strings.xml`；没有写死的颜色；日期用 `Locale.ENGLISH`；不新增依赖。
3. 新增的 Composable 有 KDoc。
4. 报告写明：改动的文件、取舍、不确定的地方。
