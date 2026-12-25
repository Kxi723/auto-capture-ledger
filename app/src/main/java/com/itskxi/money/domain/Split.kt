package com.itskxi.money.domain

/**
 * One other person's part of a shared bill.
 *
 * @property personId a known person, or null to use [personName].
 */
data class SplitShare(val personId: String?, val personName: String, val amountSen: Long)

/** Reasons a bill cannot be split this way. */
enum class SplitProblem {
    NoPeople,

    /** Someone has nothing to pay. */
    AmountMissing,

    /** Nothing, or less, is left for the owner. */
    TooMuch,
}

/** Everything wrong with splitting [totalSen] into [shares] and the owner's own part. */
fun splitProblems(totalSen: Long, shares: List<SplitShare>): Set<SplitProblem> = buildSet {
    if (shares.isEmpty()) add(SplitProblem.NoPeople)
    if (shares.any { it.amountSen <= 0 }) add(SplitProblem.AmountMissing)
    if (shares.sumOf { it.amountSen } >= totalSen) add(SplitProblem.TooMuch)
}

/**
 * Divides a bill between the owner and others.
 *
 * @param fixed what each other person pays, or null for an equal part of what the fixed amounts leave.
 * @return everyone's amount in the same order. The owner pays the rest, so odd sen are the owner's.
 */
fun splitAmounts(totalSen: Long, fixed: List<Long?>): List<Long> {
    val rest = (totalSen - fixed.sumOf { it ?: 0L }).coerceAtLeast(0)
    val equal = rest / (fixed.count { it == null } + 1)
    return fixed.map { it ?: equal }
}
