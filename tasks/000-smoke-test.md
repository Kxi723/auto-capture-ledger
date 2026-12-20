# 任务 000：联动测试（金额工具函数）

## 目的
验证 Claude → Gemini → Claude 的协作通道是否畅通。功能本身很小，但会成为记账 App 的基础代码。

## 要创建的文件
1. `src/money.js`
2. `test/money.test.js`
3. `reports/000-smoke-test.md`（你的工作报告，格式见 GEMINI.md）

## 需求

### `formatAmount(cents)`
把整数“分”格式化成带千位分隔符、两位小数的字符串。
- `formatAmount(123450)` → `"1,234.50"`
- `formatAmount(5)` → `"0.05"`
- `formatAmount(-98700)` → `"-987.00"`
- `formatAmount(0)` → `"0.00"`
- 传入的不是整数（如 `12.5`、`"100"`、`NaN`）时抛出 `TypeError`。

### `sumByCategory(transactions)`
统计每个分类的**支出**总额。
- 输入：交易数组，每笔交易形如 `{ type: "expense" | "income", category: string, amount: number }`，`amount` 是正整数（分）。
- 输出：普通对象，键是分类名，值是该分类支出总额（分）。
- 收入（`type: "income"`）不计入。
- 空数组返回 `{}`。
- 例：
  ```js
  sumByCategory([
    { type: "expense", category: "餐饮", amount: 2500 },
    { type: "expense", category: "交通", amount: 800 },
    { type: "expense", category: "餐饮", amount: 1200 },
    { type: "income",  category: "工资", amount: 500000 },
  ])
  // → { "餐饮": 3700, "交通": 800 }
  ```

## 验收标准
- 两个函数都从 `src/money.js` 以具名导出（named export）提供。
- `test/money.test.js` 覆盖上面列出的每一个例子，以及 `formatAmount` 的报错情况。
- 运行 `node --test` 全部通过（由 Claude 运行验证）。
- 写了 `reports/000-smoke-test.md`。
