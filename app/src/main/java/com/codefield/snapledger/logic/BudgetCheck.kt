package com.codefield.snapledger.logic

enum class BudgetLevel { WARNING, OVER }

object BudgetCheck {
    const val WARNING_SHARE = 0.8

    fun level(spent: Long, budget: Long): BudgetLevel? = when {
        budget <= 0 -> null
        spent >= budget -> BudgetLevel.OVER
        spent >= budget * WARNING_SHARE -> BudgetLevel.WARNING
        else -> null
    }

    fun crossed(before: Long, after: Long, budget: Long): BudgetLevel? {
        if (after <= before) return null
        val now = level(after, budget) ?: return null
        return if (level(before, budget) == now) null else now
    }
}

object LocationPolicy {
    const val RECENT_MILLIS = 2 * 60 * 60 * 1000L

    fun shouldAttach(paidAt: Long, now: Long): Boolean = now - paidAt in -RECENT_MILLIS..RECENT_MILLIS
}
