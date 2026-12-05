package ie.setu.expenses.cli

import ie.setu.expenses.domain.Category
import java.time.LocalDate
import java.time.YearMonth

/**
 * A parsed command. The parser produces one of these and the application
 * executes it; neither the domain nor the formatter knows anything about
 * command-line syntax.
 */
sealed interface Command {
    data class Add(
        val date: LocalDate,
        val amountMinor: Long,
        val category: Category,
        val note: String,
    ) : Command

    data class ListExpenses(
        val from: YearMonth?,
        val to: YearMonth?,
        val category: Category?,
        val text: String?,
        val limit: Int,
    ) : Command

    data class Delete(
        val id: Long,
    ) : Command

    data class MonthlyReport(
        val from: YearMonth,
        val to: YearMonth,
    ) : Command

    data class CategoryReport(
        val month: YearMonth,
        val top: Int,
    ) : Command

    data class SetBudget(
        val category: Category,
        val amountMinor: Long,
    ) : Command

    data class BudgetStatus(
        val month: YearMonth,
    ) : Command

    data object Help : Command

    data object Version : Command
}

/** The user typed something the parser could not accept; exit code 2. */
class UsageException(
    message: String,
) : Exception(message)

val HELP_TEXT: String =
    """
    expenses — a command-line expense tracker

    usage:
      expenses add --amount 12.50 --category food [--date 2026-11-03] [--note "canteen lunch"]
      expenses list [--month 2026-11] [--from 2026-01] [--to 2026-12] [--category food]
                    [--search coffee] [--limit 20]
      expenses delete --id 7
      expenses report monthly [--month 2026-11] [--from 2026-06] [--to 2026-11]
      expenses report categories [--month 2026-11] [--top 5]
      expenses budget set --category food --amount 300
      expenses budget status [--month 2026-11]
      expenses help | expenses version

    categories: ${Category.labels}
    amounts are decimal, e.g. 12.5 or 12.50; dates are ISO-8601, e.g. 2026-11-03;
    months are ISO-8601, e.g. 2026-11
    """.trimIndent()
