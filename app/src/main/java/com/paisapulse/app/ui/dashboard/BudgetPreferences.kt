
package com.paisapulse.app.ui.dashboard

import android.content.Context
import java.time.YearMonth

object BudgetPreferences {

    private const val FILE = "budget_preferences"

    private fun budgetKey(yearMonth: YearMonth): String {
        return "monthly_budget_${yearMonth.year}_${yearMonth.monthValue}"
    }

    fun get(context: Context, yearMonth: YearMonth): Double? {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(budgetKey(yearMonth), null)
            ?.toDoubleOrNull()
    }

    fun save(context: Context, yearMonth: YearMonth, amount: Double) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(budgetKey(yearMonth), amount.toString())
            .apply()
    }

    fun saveCategoryLimit(context: Context, category: String, amount: Double) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString("category_$category", amount.toString())
            .apply()
    }
}
