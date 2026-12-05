package ie.setu.expenses.cli

import ie.setu.expenses.domain.Category
import ie.setu.expenses.domain.ExpenseBook
import ie.setu.expenses.domain.ExpenseException
import ie.setu.expenses.domain.Money
import java.time.LocalDate

/**
 * Wires parser, ledger and formatter together and owns the boundary between
 * "expected failure" and "the process should exit non-zero".
 *
 * Exit codes: `0` success, `1` the ledger rejected the operation,
 * `2` the command line itself was wrong. The split lets a shell script tell a
 * mistyped command from a rule violation.
 */
class Application(
    private val book: ExpenseBook,
    private val out: (String) -> Unit = { message -> println(message) },
    today: () -> LocalDate = { LocalDate.now() },
) {
    private val parser = CommandParser(today)

    fun run(args: List<String>): Int {
        val command =
            try {
                parser.parse(args)
            } catch (usage: UsageException) {
                out("error: ${usage.message}")
                out("run 'expenses help' for usage")
                return EXIT_USAGE
            }
        return try {
            execute(command)
            EXIT_OK
        } catch (failure: ExpenseException) {
            out("error: ${failure.message}")
            EXIT_REJECTED
        }
    }

    private fun execute(command: Command) {
        when (command) {
            is Command.Add -> add(command)
            is Command.ListExpenses -> {
                val matching = book.query(command.from, command.to, command.category, command.text, command.limit)
                out(Formatter.expenses(matching))
            }

            is Command.Delete -> {
                book.delete(command.id)
                out("deleted #${command.id}")
            }

            is Command.MonthlyReport -> {
                val totals = book.monthlyTotals(command.from, command.to)
                out(Formatter.monthlyTotals(totals))
            }

            is Command.CategoryReport -> {
                val totals = book.categoryTotals(command.month, command.month)
                out(Formatter.categoryTotals(totals, command.month, command.top))
            }

            is Command.SetBudget -> {
                book.setBudget(command.category, command.amountMinor)
                out("budget ${command.category.label} set to ${Money.format(command.amountMinor)}")
            }

            is Command.BudgetStatus -> {
                val rows =
                    book
                        .budgets()
                        .entries
                        .sortedBy { it.key.label }
                        .map { entry ->
                            Formatter.BudgetRow(entry.key, entry.value, book.spent(entry.key, command.month))
                        }
                out(Formatter.budgetStatus(rows, command.month))
            }

            Command.Help -> out(HELP_TEXT)
            Command.Version -> out("expenses ${CommandParser.VERSION}")
        }
    }

    private fun add(command: Command.Add) {
        val expense = book.add(command.date, command.amountMinor, command.category, command.note)
        out(
            "added #${expense.id}: ${Money.format(expense.amountMinor)} " +
                "${expense.category.label} on ${expense.date}",
        )
        budgetWarning(expense.category, expense.date)
    }

    private fun budgetWarning(
        category: Category,
        date: LocalDate,
    ) {
        val limit = book.budget(category) ?: return
        val month = java.time.YearMonth.from(date)
        val spent = book.spent(category, month)
        if (limit > 0L && spent > limit) {
            out("warning: ${category.label} is over budget for $month by ${Money.format(spent - limit)}")
        }
    }

    companion object {
        const val EXIT_OK = 0
        const val EXIT_REJECTED = 1
        const val EXIT_USAGE = 2
    }
}
