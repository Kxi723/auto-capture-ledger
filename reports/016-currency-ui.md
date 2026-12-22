# 报告 016：马币 / 新币的画面

## 改动的文件
- `app/src/main/java/com/itskxi/money/ui/add/AddEntryScreen.kt`
  - `AmountPanel` 改用 `formatMoney(amountSen, currency)` 显示金额，在右侧垂直居中加入 `MYR` / `SGD` 胶囊切换按钮（`CurrencyTogglePill`，视觉高 34dp，外层点击区域 44dp，附 `Transfer` 图标与无障碍描述，MYR 用 `bgSubtle`/`inkSecondary`，SGD 用 `bgAccentSoft`/`accentInk`）。
  - `usesRate` 为 true 时，用 `AnimatedVisibility`（`MoneyMotion.FAST_MILLIS` = 180ms）在金额下方展开 `RateInfoRow`：有汇率时左侧显示 `≈ RM 38.51`（`converted` 为 null 时留空），右侧显示可点击的 `1 SGD = RM 3.2091`（`rateDate` 非空时追加 `· d MMM`，使用 `Locale.ENGLISH`）及 `Edit` 图标；无汇率时整行可点击 `Set the exchange rate`（`accentInk`）。
  - 接入 `ExchangeRateDialog`，以及 `EntryProblem.RateMissing` 的提示文字 `Set the exchange rate first`。
  - `MetaRow` 的转账手续费改按 `state.accountCurrency` 显示，打开 `TransferFeeDialog` 时传入 `currency = state.accountCurrency`。
  - 新增 `AddEntrySgdPreview`。
- `app/src/main/java/com/itskxi/money/ui/add/TransferPanel.kt`
  - `TransferShortcutChip` 的金额改用 `formatMoney(shortcut.amountSen, shortcut.currency)`。
- `app/src/main/java/com/itskxi/money/ui/add/EntryPickers.kt`
  - `AccountPickerSheet` 为 `currency == SGD` 的账户在名称右侧显示小字 `SGD`（`inkMuted`），MYR 账户不变。
  - `TransferFeeDialog` 增加可选参数 `currency: String = MYR`，前缀随币种切换 `RM` / `S$`。
  - 新增 `ExchangeRateDialog` 与 `ExchangeRateDialogContent`（标题 `Exchange rate`，前缀 `1 SGD = RM`，`KeyboardType.Decimal`，预填 `rateText(currentRateMicros)`，`parseRateMicros` 为 null 时禁用 `Save` 并显示 `Enter a rate between 1 and 10`，在 `rateDate == null && currentRateMicros != null` 时显示 `Use today's rate` 并调用 `onSetRate(null)`），附 `@Preview`。
- `app/src/main/java/com/itskxi/money/ui/accounts/AccountEditorSheet.kt`
  - 仅在新增模式（`!isEdit`）于名称输入框下方加入两格分段切换 `AccountCurrencyToggle`（`MYR (RM)` | `SGD (S$)`，默认 MYR，样式与 `IouFormSheet` 的分段切换一致）。
  - 期初余额输入框前缀随选中币种切换为 `RM` / `S$`，并通过 `AccountDraft.currency` 传出；编辑模式不显示币种切换并保留原币种。
- `app/src/main/java/com/itskxi/money/ui/ledger/EntryDetailSheet.kt`
  - `EntryDetailContent` 在账户信息后按需增加三行：`Original`（`originalCurrency` 与 `originalAmountMinor` 非空时）、`Received`（`toAmountSen` 非空时，按 `toAccount?.currency ?: MYR` 显示）、`Rate`（`fxRateMicros` 非空时，格式 `1 SGD = RM 3.2091`）。`Original` 与 `Received` 金额遵守 `hideAmounts`。
  - 新增 `EntryDetailForeignCurrencyPreview`。
- `app/src/main/res/values/strings.xml`
  - 分别在 `Accounts`、`Add entry`、`Ledger` 段落追加 `accounts_`、`add_`、`ledger_` 前缀的新文案，未触碰其他段落。
- `app/src/test/java/com/itskxi/money/ui/add/AddEntryScreenshotTest.kt`
  - 追加 `addSgd`（`add-sgd.png`）、`addSgdNoRate`（`add-sgd-no-rate.png`）、`addRateDialog`（`add-rate-dialog.png`）。
- `app/src/test/java/com/itskxi/money/ui/accounts/AccountsScreenshotTest.kt`
  - 追加 `accountsEditorSgd`（`accounts-editor-sgd.png`）。

## 假设与取舍
1. **金额卡片高度与 44dp 点击范围**：原 `AmountPanel` 内边距为上下 10dp、左右 14dp；为了在不明显拉高常规 MYR 卡片的前提下满足胶囊 34dp 高且点击范围至少 44dp，将卡片内边距调整为 `start = 14.dp, end = 9.dp, top = 5.dp, bottom = 5.dp`，右侧胶囊外层点击盒设 `defaultMinSize(44.dp, 44.dp)` 加 `5.dp` 内边距（视觉上与左侧保持对称 14dp / 10dp 边距），单行无算式时卡片仅高 4dp，有算式时高度与原先一致。
2. **汇率对话框结构（`Dialog` + `ExchangeRateDialogContent`）**：因为 `AlertDialog` 在 Robolectric 截图测试中无法通过 `onRoot()` 可靠抓取，且当存在 `Use today's rate` 时需要第三个按钮位，因此用 `Dialog` 包裹可复用的 `ExchangeRateDialogContent`（视觉风格与 `TransferFeeDialog` 保持一致：`bgSurface`、圆角 `MoneyRadius.Hero`、24dp 内边距、`OutlinedTextField`、底部右对齐 `Cancel`/`Save`，`Use today's rate` 独立放在输入框下方避免窄屏换行）。
3. **汇率输入为空时的提示色**：参考 `AdjustBalanceDialog`，当首次打开且尚未有汇率（输入框为空）时，仍显示 `Enter a rate between 1 and 10` 并禁用 `Save`，但使用 `inkMuted` 而不是红色，仅在输入了非空无效值时切换为 `swipeDelete` 错误态。
4. **记录详情里新增行的位置与隐藏规则**：将 `Original`、`Received`、`Rate` 紧跟在 `Account`（或 `From`/`To`）之后、`Time` 之前，便于把金额与收款账户信息集中阅读；`Original` 和 `Received` 遵循 `hideAmounts`，汇率 `Rate` 属于公开汇率而非个人金额，未做隐藏。
5. **新增账户的分段切换样式**：复用 `IouFormSheet` 表单里的全宽圆角分段切换样式（`bgSubtle` 槽底 + `bgSurface` 选中块 + `accentInk` 粗体），且未在上方额外增加标题文字以保持紧凑。
6. **`accountsEditorSgd` 截图测试**：测试通过点击 `SGD (S$)` 节点触发切换再截图，既不给 `AccountEditorContent` 增加仅测试用的参数，也顺带验证了点击后前缀切换为 `S$`。

## 需要 Claude 留意的风险
1. **未运行编译与测试**：按规则未执行 Gradle 或 Roborazzi，请 Claude 编译并跑 `recordRoborazziDebug` / 单元测试，确认新增截图和既有截图变化符合预期。
2. **现有截图的微小高度差**：`add-empty.png`、`add-income.png`、`add-transfer.png`、`add-no-accounts.png` 中，`AmountPanel` 因新增 44dp 点击范围的币种胶囊按钮，高度比之前多约 4dp（`add-expense.png` 因已有算式行，高度不变）；`accounts-editor.png` 多了新增的币种分段切换；`accounts-editor-edit.png` 和 `ledger-detail.png` 不应有任何变化。
3. **`RateInfoRow` 在极窄屏或大字体下的排版**：目前左 `≈ RM ...`、右 `1 SGD = RM 3.2091 · 18 Dec` + `Edit` 图标在同一行（384dp 屏上充裕，约占 250dp / 328dp）；如果开启较大系统字体缩放，右侧汇率可能会触发省略号，可在截图审查时留意视觉比例。
4. **`TransferFeeDialog` 参数顺序**：为保持兼容，`currency: String = MYR` 放在必选参数之后（第 4 个参数）；调用方若用具名参数无影响。
5. **并发任务隔离**：未修改 `ui/recurring/`、`strings_recurring.xml`、`ui/me/`、`ui/MoneyApp.kt` 或任何只读文件，且 `strings.xml` 仅追加在 `Accounts`、`Add entry`、`Ledger` 三个段落。
