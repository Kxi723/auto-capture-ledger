/**
 * 将整数“分”格式化为带千位分隔符和两位小数的金额字符串。
 *
 * @param {number} cents - 以“分”为单位的安全整数金额（可为正数、负数或 0）。
 * @returns {string} 格式化后的金额字符串，例如 `"1,234.50"`、`"-987.00"`。
 * @throws {TypeError} 当 `cents` 不是安全整数时抛出。
 */
export function formatAmount(cents) {
  if (!Number.isSafeInteger(cents)) {
    throw new TypeError("cents must be a safe integer");
  }

  const isNegative = cents < 0;
  const digits = String(Math.abs(cents)).padStart(3, "0");
  const integerPart = digits.slice(0, -2);
  const decimalPart = digits.slice(-2);
  const formattedInteger = integerPart.replace(/\B(?=(\d{3})+(?!\d))/g, ",");

  return `${isNegative ? "-" : ""}${formattedInteger}.${decimalPart}`;
}

/**
 * 按分类统计交易记录中的支出总额（单位：分）。
 * 仅计入 `type === "expense"` 的记录，忽略收入或其他类型。
 *
 * @param {Array<{ type: "expense" | "income", category: string, amount: number }>} transactions - 交易数组，`amount` 为以“分”为单位的正整数。
 * @returns {Record<string, number>} 以分类名为键、该分类支出总额（分）为值的普通对象；空数组返回 `{}`。
 */
export function sumByCategory(transactions) {
  const totals = {};

  for (const tx of transactions) {
    if (tx.type !== "expense") {
      continue;
    }

    const current = Object.hasOwn(totals, tx.category) ? totals[tx.category] : 0;
    totals[tx.category] = current + tx.amount;
  }

  return totals;
}
