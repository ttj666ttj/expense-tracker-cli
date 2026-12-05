package ie.setu.expenses.cli

import ie.setu.expenses.domain.Category
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class CommandParserTest {
    private val today = LocalDate.of(2026, 12, 5)
    private val parser = CommandParser { today }

    private fun failure(vararg args: String): UsageException =
        assertThrows(UsageException::class.java) { parser.parse(args.toList()) }

    @Test
    fun `no arguments shows help`() {
        assertEquals(Command.Help, parser.parse(emptyList()))
    }

    @Test
    fun `add reads amount category and defaults the date to today`() {
        val command = parser.parse(listOf("add", "--amount", "12.50", "--category", "food")) as Command.Add
        assertEquals(1250L, command.amountMinor)
        assertEquals(Category.FOOD, command.category)
        assertEquals(today, command.date)
        assertEquals("food", command.note)
    }

    @Test
    fun `add reads an explicit date and note`() {
        val arguments =
            listOf(
                "add",
                "--amount",
                "7",
                "--category",
                "transport",
                "--date",
                "2026-11-30",
                "--note",
                "train to Dublin",
            )
        val command = parser.parse(arguments) as Command.Add
        assertEquals(LocalDate.of(2026, 11, 30), command.date)
        assertEquals(700L, command.amountMinor)
        assertEquals("train to Dublin", command.note)
    }

    @Test
    fun `add requires amount and category`() {
        assertTrue(failure("add", "--amount", "5").message!!.contains("--category"))
        assertTrue(failure("add", "--category", "food").message!!.contains("--amount"))
    }

    @Test
    fun `add rejects a non-numeric amount`() {
        assertTrue(failure("add", "--amount", "five", "--category", "food").message!!.contains("not an amount"))
    }

    @Test
    fun `add rejects an unknown category`() {
        assertTrue(failure("add", "--amount", "5", "--category", "holidays").message!!.contains("unknown category"))
    }

    @Test
    fun `add rejects a malformed date`() {
        val message = failure("add", "--amount", "5", "--category", "food", "--date", "30-11-2026").message
        assertTrue(message!!.contains("not a date"))
    }

    @Test
    fun `an unknown command is rejected`() {
        assertTrue(failure("spend", "--amount", "5").message!!.contains("unknown command 'spend'"))
    }

    @Test
    fun `an unknown option is rejected`() {
        assertTrue(
            failure("add", "--amount", "5", "--category", "food", "--colour", "red").message!!.contains("--colour"),
        )
    }

    @Test
    fun `an option without a value is rejected`() {
        assertTrue(failure("add", "--amount", "5", "--category").message!!.contains("needs a value"))
    }

    @Test
    fun `a repeated option is rejected`() {
        val message = failure("add", "--amount", "5", "--category", "food", "--amount", "6").message
        assertTrue(message!!.contains("more than once"))
    }

    @Test
    fun `a positional argument is rejected`() {
        assertTrue(failure("list", "food").message!!.contains("unexpected argument"))
    }

    @Test
    fun `list with a month sets both bounds`() {
        val command = parser.parse(listOf("list", "--month", "2026-11")) as Command.ListExpenses
        assertEquals(YearMonth.of(2026, 11), command.from)
        assertEquals(YearMonth.of(2026, 11), command.to)
        assertEquals(CommandParser.DEFAULT_LIMIT, command.limit)
    }

    @Test
    fun `list without filters has no bounds`() {
        val command = parser.parse(listOf("list")) as Command.ListExpenses
        assertNull(command.from)
        assertNull(command.to)
        assertNull(command.category)
        assertNull(command.text)
    }

    @Test
    fun `list reads from to category search and limit`() {
        val arguments =
            listOf(
                "list",
                "--from",
                "2026-01",
                "--to",
                "2026-06",
                "--category",
                "food",
                "--search",
                "coffee",
                "--limit",
                "3",
            )
        val command = parser.parse(arguments) as Command.ListExpenses
        assertEquals(YearMonth.of(2026, 1), command.from)
        assertEquals(YearMonth.of(2026, 6), command.to)
        assertEquals(Category.FOOD, command.category)
        assertEquals("coffee", command.text)
        assertEquals(3, command.limit)
    }

    @Test
    fun `a blank search is treated as no search`() {
        val command = parser.parse(listOf("list", "--search", "  ")) as Command.ListExpenses
        assertNull(command.text)
    }

    @Test
    fun `list rejects a zero limit`() {
        assertTrue(failure("list", "--limit", "0").message!!.contains("positive"))
    }

    @Test
    fun `list rejects a non-numeric limit`() {
        assertTrue(failure("list", "--limit", "ten").message!!.contains("whole number"))
    }

    @Test
    fun `list rejects a malformed month`() {
        assertTrue(failure("list", "--month", "2026-13").message!!.contains("not a month"))
    }

    @Test
    fun `delete needs a whole-number id`() {
        assertEquals(Command.Delete(7L), parser.parse(listOf("delete", "--id", "7")))
        assertTrue(failure("delete", "--id", "seven").message!!.contains("whole number"))
        assertTrue(failure("delete").message!!.contains("--id"))
    }

    @Test
    fun `report monthly defaults to six months ending this month`() {
        val command = parser.parse(listOf("report", "monthly")) as Command.MonthlyReport
        assertEquals(YearMonth.of(2026, 7), command.from)
        assertEquals(YearMonth.of(2026, 12), command.to)
    }

    @Test
    fun `report monthly accepts an explicit range`() {
        val command =
            parser.parse(
                listOf("report", "monthly", "--from", "2026-01", "--to", "2026-03"),
            ) as Command.MonthlyReport
        assertEquals(YearMonth.of(2026, 1), command.from)
        assertEquals(YearMonth.of(2026, 3), command.to)
    }

    @Test
    fun `report monthly rejects a reversed range`() {
        assertTrue(failure("report", "monthly", "--from", "2026-05", "--to", "2026-02").message!!.contains("after"))
    }

    @Test
    fun `report categories defaults the month and the top count`() {
        val command = parser.parse(listOf("report", "categories")) as Command.CategoryReport
        assertEquals(YearMonth.of(2026, 12), command.month)
        assertEquals(CommandParser.DEFAULT_TOP, command.top)
    }

    @Test
    fun `report categories reads month and top`() {
        val command =
            parser.parse(
                listOf("report", "categories", "--month", "2026-03", "--top", "2"),
            ) as Command.CategoryReport
        assertEquals(YearMonth.of(2026, 3), command.month)
        assertEquals(2, command.top)
    }

    @Test
    fun `report rejects an unknown kind`() {
        assertTrue(failure("report", "yearly").message!!.contains("unknown report"))
        assertTrue(failure("report").message!!.contains("needs 'monthly' or 'categories'"))
    }

    @Test
    fun `report categories rejects a zero top count`() {
        assertTrue(failure("report", "categories", "--top", "0").message!!.contains("positive"))
    }

    @Test
    fun `budget set reads a category and an amount`() {
        val command =
            parser.parse(
                listOf("budget", "set", "--category", "food", "--amount", "300"),
            ) as Command.SetBudget
        assertEquals(Category.FOOD, command.category)
        assertEquals(30000L, command.amountMinor)
    }

    @Test
    fun `budget set requires both options`() {
        assertTrue(failure("budget", "set", "--category", "food").message!!.contains("--amount"))
        assertTrue(failure("budget", "set", "--amount", "300").message!!.contains("--category"))
    }

    @Test
    fun `budget status defaults to this month`() {
        val command = parser.parse(listOf("budget", "status")) as Command.BudgetStatus
        assertEquals(YearMonth.of(2026, 12), command.month)
    }

    @Test
    fun `budget rejects an unknown kind`() {
        assertTrue(failure("budget", "clear").message!!.contains("unknown budget command"))
        assertTrue(failure("budget").message!!.contains("needs 'set' or 'status'"))
    }

    @Test
    fun `help and version are recognised`() {
        assertEquals(Command.Help, parser.parse(listOf("help")))
        assertEquals(Command.Version, parser.parse(listOf("--version")))
    }
}
