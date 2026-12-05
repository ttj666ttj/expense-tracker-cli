package ie.setu.expenses.cli

import ie.setu.expenses.domain.Category
import ie.setu.expenses.domain.Money
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException

/**
 * Turns `Array<String>` into a [Command] and rejects anything it does not
 * understand. Every rejection throws a [UsageException] with a message that
 * names the offending option, because a message like "invalid arguments" is
 * useless to the person at the terminal.
 */
class CommandParser(
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    fun parse(args: List<String>): Command {
        if (args.isEmpty()) return Command.Help
        val head = args.first()
        val tail = args.drop(1)
        return when (head) {
            "add" -> parseAdd(tail)
            "list" -> parseList(tail)
            "delete" -> parseDelete(tail)
            "report" -> parseReport(tail)
            "budget" -> parseBudget(tail)
            "help", "--help", "-h" -> Command.Help
            "version", "--version" -> Command.Version
            else -> throw UsageException("unknown command '$head'")
        }
    }

    private fun parseAdd(tokens: List<String>): Command {
        val options = options(tokens, setOf("amount", "category", "date", "note"), setOf("amount", "category"))
        val category = readCategory(options.getValue("category"))
        return Command.Add(
            date = options["date"]?.let { readDate(it) } ?: today(),
            amountMinor = readAmount(options.getValue("amount")),
            category = category,
            note = options["note"] ?: category.label,
        )
    }

    private fun parseList(tokens: List<String>): Command {
        val allowed = setOf("from", "to", "month", "category", "search", "limit")
        val options = options(tokens, allowed)
        val month = options["month"]?.let { readMonth(it) }
        val limit = options["limit"]?.let { readLimit(it) } ?: DEFAULT_LIMIT
        if (limit <= 0) throw UsageException("--limit must be a positive number")
        return Command.ListExpenses(
            from = month ?: options["from"]?.let { readMonth(it) },
            to = month ?: options["to"]?.let { readMonth(it) },
            category = options["category"]?.let { readCategory(it) },
            text = options["search"]?.takeIf { it.isNotBlank() },
            limit = limit,
        )
    }

    private fun parseDelete(tokens: List<String>): Command {
        val options = options(tokens, setOf("id"), setOf("id"))
        val id =
            options.getValue("id").toLongOrNull()
                ?: throw UsageException("--id must be a whole number, not '${options["id"]}'")
        return Command.Delete(id)
    }

    private fun parseReport(tokens: List<String>): Command {
        val kind = tokens.firstOrNull() ?: throw UsageException("report needs 'monthly' or 'categories'")
        val options = options(tokens.drop(1), setOf("from", "to", "month", "top"))
        val month = options["month"]?.let { readMonth(it) }
        return when (kind) {
            "monthly" -> {
                val to = month ?: options["to"]?.let { readMonth(it) } ?: YearMonth.from(today())
                val from =
                    month ?: options["from"]?.let { readMonth(it) } ?: to.minusMonths((DEFAULT_MONTHS - 1).toLong())
                if (from > to) throw UsageException("--from $from is after --to $to")
                Command.MonthlyReport(from, to)
            }

            "categories" -> {
                val top = options["top"]?.let { readTop(it) } ?: DEFAULT_TOP
                Command.CategoryReport(month ?: YearMonth.from(today()), top)
            }

            else -> throw UsageException("unknown report '$kind'; expected 'monthly' or 'categories'")
        }
    }

    private fun parseBudget(tokens: List<String>): Command {
        val kind = tokens.firstOrNull() ?: throw UsageException("budget needs 'set' or 'status'")
        return when (kind) {
            "set" -> {
                val options = options(tokens.drop(1), setOf("category", "amount"), setOf("category", "amount"))
                Command.SetBudget(readCategory(options.getValue("category")), readAmount(options.getValue("amount")))
            }

            "status" -> {
                val options = options(tokens.drop(1), setOf("month"))
                Command.BudgetStatus(options["month"]?.let { readMonth(it) } ?: YearMonth.from(today()))
            }

            else -> throw UsageException("unknown budget command '$kind'; expected 'set' or 'status'")
        }
    }

    /**
     * Reads `--name value` pairs, rejecting unknown names, a name without a
     * value, a repeated name and a missing required name.
     */
    private fun options(
        tokens: List<String>,
        allowed: Set<String>,
        required: Set<String> = emptySet(),
    ): Map<String, String> {
        val values = LinkedHashMap<String, String>()
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            if (!token.startsWith("--")) throw UsageException("unexpected argument '$token'")
            val name = token.removePrefix("--")
            if (name !in allowed) throw UsageException("unknown option '--$name'")
            if (index + 1 >= tokens.size) throw UsageException("option '--$name' needs a value")
            if (values.containsKey(name)) throw UsageException("option '--$name' given more than once")
            values[name] = tokens[index + 1]
            index += 2
        }
        val missing = required.filterNot { values.containsKey(it) }.sorted()
        if (missing.isNotEmpty()) {
            throw UsageException("missing required option(s): ${missing.joinToString(", ") { "--$it" }}")
        }
        return values
    }

    private fun readAmount(raw: String): Long =
        Money.parse(raw) ?: throw UsageException("'$raw' is not an amount; write it as 12.50")

    private fun readCategory(raw: String): Category =
        Category.parse(raw) ?: throw UsageException("unknown category '$raw'; use one of ${Category.labels}")

    private fun readDate(raw: String): LocalDate =
        try {
            LocalDate.parse(raw)
        } catch (failure: DateTimeParseException) {
            throw UsageException("'$raw' is not a date; write it as 2026-11-03")
        }

    private fun readMonth(raw: String): YearMonth =
        try {
            YearMonth.parse(raw)
        } catch (failure: DateTimeParseException) {
            throw UsageException("'$raw' is not a month; write it as 2026-11")
        }

    private fun readLimit(raw: String): Int =
        raw.toIntOrNull() ?: throw UsageException("--limit must be a whole number, not '$raw'")

    private fun readTop(raw: String): Int {
        val top = raw.toIntOrNull() ?: throw UsageException("--top must be a whole number, not '$raw'")
        if (top <= 0) throw UsageException("--top must be a positive number")
        return top
    }

    companion object {
        const val VERSION = "1.0.0"
        const val DEFAULT_LIMIT = 20
        const val DEFAULT_TOP = 5
        const val DEFAULT_MONTHS = 6
    }
}
