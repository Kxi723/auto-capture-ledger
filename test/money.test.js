import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { formatAmount, sumByCategory } from "../src/money.js";

describe("formatAmount", () => {
  it("formats positive amounts with thousands separators and two decimals", () => {
    assert.equal(formatAmount(123450), "1,234.50");
    assert.equal(formatAmount(5), "0.05");
  });

  it("formats negative amounts and zero", () => {
    assert.equal(formatAmount(-98700), "-987.00");
    assert.equal(formatAmount(0), "0.00");
    assert.equal(formatAmount(-0), "0.00");
    assert.equal(formatAmount(-5), "-0.05");
  });

  it("formats large amounts with multiple thousands separators", () => {
    assert.equal(formatAmount(123456789), "1,234,567.89");
  });

  it("throws TypeError for non-integer inputs", () => {
    assert.throws(() => formatAmount(12.5), TypeError);
    assert.throws(() => formatAmount("100"), TypeError);
    assert.throws(() => formatAmount(NaN), TypeError);
    assert.throws(() => formatAmount(Infinity), TypeError);
    assert.throws(() => formatAmount(null), TypeError);
    assert.throws(() => formatAmount(undefined), TypeError);
  });
});

describe("sumByCategory", () => {
  it("sums expenses by category and ignores income", () => {
    const result = sumByCategory([
      { type: "expense", category: "餐饮", amount: 2500 },
      { type: "expense", category: "交通", amount: 800 },
      { type: "expense", category: "餐饮", amount: 1200 },
      { type: "income", category: "工资", amount: 500000 },
    ]);

    assert.deepEqual(result, { 餐饮: 3700, 交通: 800 });
  });

  it("returns an empty object for an empty array", () => {
    assert.deepEqual(sumByCategory([]), {});
  });

  it("returns an empty object when there are only income transactions", () => {
    const result = sumByCategory([
      { type: "income", category: "工资", amount: 500000 },
      { type: "income", category: "奖金", amount: 100000 },
    ]);

    assert.deepEqual(result, {});
  });
});
