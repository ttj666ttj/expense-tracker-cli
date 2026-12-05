package ie.setu.expenses.cli

import ie.setu.expenses.domain.Category
import ie.setu.expenses.domain.Expense
import ie.setu.expenses.domain.Money
import java.time.YearMonth

/**
 * Renders results as fixed-width text. Kept separate from [Application] so the
 * layout can be tested without capturing `System.out`, and so that a future
 * `--format json` only has to add a sibling object.
 */
object Formatter {
    private const val ROW = "%-5s %-11s %-14s %10s  %s"
    private const val SUMMARY_ROW = "%-5s %-11s %-14s %10s  %s"
    private const val BAR_WIDTH = 20
    private val RULE = "-".repeat(63)

    fun expenses(expenses: List<Expense>): String {
        if (expenses.isEmpty()) return "no expenses matched the filter"
        val lines = mutableListOf<String>()
        lines += ROW.format("ID", "DATE", "CATEGORY", "AMOUNT", "NOTE")
        lines += RULE
        expenses.forEach { expense ->
            lines +=
                ROW.format(
                    expense.id,
                    expense.date,
                    expense.category.label,
                    Money.format(expense.amountMinor),
                    truncate(expense.note),
                )
        }
        lines += RULE
        val total = expenses.sumOf { it.amountMinor }
        lines += SUMMARY_ROW.format("", "", "total", Money.format(total), "${expenses.size} expense(s)")
        return lines.joinToString("\n")
    }

    fun monthlyTotals(totals: Map<YearMonth, Long>): String {
        if (totals.isEmpty()) return "no months in the range"
        val lines = mutableListOf<String>()
        lines += "%-9s %10s %8s  %s".format("MONTH", "TOTAL", "SHARE", "")
        lines += RULE
        val grandTotal = totals.values.sum()
        val largest = totals.values.max()
        totals.forEach { (month, amount) ->
            lines +=
                "%-9s %10s %8s  %s".format(month, Money.format(amount), share(amount, grandTotal), bar(amount, largest))
        }
        lines += RULE
        lines += "%-9s %10s %8s  %s".format("total", Money.format(grandTotal), "", "${totals.size} month(s)")
        return lines.joinToString("\n")
    }

    fun categoryTotals(
        totals: Map<Category, Long>,
        month: YearMonth,
        top: Int,
    ): String {
        val ranked =
            totals.entries
                .filter { it.value > 0L }
                .sortedWith(compareByDescending<Map.Entry<Category, Long>> { it.value }.thenBy { it.key.label })
                .take(top)
        if (ranked.isEmpty()) return "no expenses recorded in $month"
        val lines = mutableListOf<String>()
        lines += "%-15s %10s %8s  %s".format("CATEGORY", "TOTAL", "SHARE", "")
        lines += RULE
        val total = totals.values.sum()
        val largest = ranked.first().value
        ranked.forEach { (category, amount) ->
            lines +=
                "%-15s %10s %8s  %s".format(
                    category.label,
                    Money.format(amount),
                    share(amount, total),
                    bar(amount, largest),
                )
        }
        lines += RULE
        lines += "%-15s %10s %8s  %s".format("all categories", Money.format(total), "", "$month")
        return lines.joinToString("\n")
    }

    fun budgetStatus(
        rows: List<BudgetRow>,
        month: YearMonth,
    ): String {
        if (rows.isEmpty()) return "no budgets set; use 'expenses budget set --category food --amount 300'"
        val lines = mutableListOf<String>()
        lines += "%-15s %10s %10s %11s  %s".format("CATEGORY", "LIMIT", "SPENT", "REMAINING", "STATE")
        lines += "-".repeat(66)
        rows.forEach { row ->
            lines +=
                "%-15s %10s %10s %11s  %s".format(
                    row.category.label,
                    Money.format(row.limitMinor),
                    Money.format(row.spentMinor),
                    Money.format(row.limitMinor - row.spentMinor),
                    row.state,
                )
        }
        lines += "-".repeat(66)
        lines += "month $month; 'over' means the limit has been passed"
        return lines.joinToString("\n")
    }

    private fun share(
        amount: Long,
        total: Long,
    ): String {
        if (total <= 0L) return "0.0%"
        return "%.1f%%".format(amount * 100.0 / total)
    }

    private fun bar(
        amount: Long,
        largest: Long,
    ): String {
        if (largest <= 0L) return ""
        val filled = ((amount.toDouble() / largest) * BAR_WIDTH).toInt().coerceIn(0, BAR_WIDTH)
        return "#".repeat(filled)
    }

    private fun truncate(note: String): String = if (note.length <= 42) note else note.take(39) + "..."

    data class BudgetRow(
        val category: Category,
        val limitMinor: Long,
        val spentMinor: Long,
    ) {
        val state: String
            get() = if (spentMinor > limitMinor) "over by ${Money.format(spentMinor - limitMinor)}" else "within"
    }
}
