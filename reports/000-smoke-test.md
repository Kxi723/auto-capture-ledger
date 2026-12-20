# 任务 000 工作报告：联动测试（金额工具函数）

## 改动的文件
新建了任务要求中的全部 3 个文件，未修改任何其他文件：
- `src/money.js`：具名导出 `formatAmount(cents)` 与 `sumByCategory(transactions)`。
- `test/money.test.js`：使用 `node:test` 和 `node:assert/strict` 编写的单元测试，覆盖任务中的所有示例与异常用例。
- `reports/000-smoke-test.md`：本报告。

## 假设与取舍
1. **全程不使用浮点运算**：`formatAmount` 通过 `String(Math.abs(cents)).padStart(3, "0")` 拆分整数部分与两位小数部分，并用正则插入千位分隔符，避免 `cents / 100` 引入浮点转换。
2. **整数校验采用 `Number.isSafeInteger`**：相比 `Number.isInteger`，`Number.isSafeInteger` 会额外拦截超出 IEEE 754 安全整数范围（`±(2^53 - 1)`）的值（例如 `1e21` 会导致精度丢失及科学计数法字符串），同时对 `12.5`、`"100"`、`NaN`、`Infinity`、`null`、`undefined` 均抛出 `TypeError`。
3. **`-0` 的处理**：`formatAmount(-0)` 返回 `"0.00"` 而非 `"-0.00"`（因为 `-0 < 0` 为 `false`）。
4. **`sumByCategory` 的输入校验与返回值**：
   - 按最保守、简单的方式实现，假设调用方传入的是符合约定的交易数组，未对 `transactions` 或单笔交易的字段做额外抛错校验。
   - 仅统计 `tx.type === "expense"` 的记录，忽略 `"income"` 及其他非支出类型。
   - 返回普通字面量对象 `{}`（而非 `Object.create(null)`），以符合“普通对象”要求并兼容 `assert.deepEqual`；内部用 `Object.hasOwn` 读取累计值，避免与 `Object.prototype` 属性冲突。

## 风险与需 Claude 留意的地方
1. **未执行测试**：按照 `GEMINI.md` 规则（测试与提交由 Claude 负责），本次未运行 `node --test`，请 Claude 运行验证。
2. **`sumByCategory` 的防御性校验**：目前未校验 `tx.amount` 是否为正整数、未校验 `transactions` 是否为数组、也未校验分类名是否为 `"__proto__"`。如果后续业务需要接收不可信外部输入，建议在后续任务中明确校验策略。
3. **超大金额限制**：`formatAmount` 使用 `Number.isSafeInteger`，单笔金额上限约为 90 万亿元（`90,071,992,547,409.91`）。记账 App 场景下足够使用；若未来有更大精度需求，需改用 `BigInt`。
