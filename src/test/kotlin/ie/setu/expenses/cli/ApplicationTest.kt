package ie.setu.expenses.cli

import ie.setu.expenses.domain.Category
import ie.setu.expenses.domain.ExpenseBook
import ie.setu.expenses.persistence.InMemoryExpenseRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ApplicationTest {
    private val today = LocalDate.of(2026, 12, 5)
    private val lines = mutableListOf<String>()

    private fun application(): Application {
        val book = ExpenseBook(InMemoryExpenseRepository()) { today }
        return Application(book, { message -> lines += message }, { today })
    }

    private fun output(): String = lines.joinToString("\n")

    @Test
    fun `add reports the new expense and exits zero`() {
        val exit = application().run(listOf("add", "--amount", "12.50", "--category", "food", "--note", "canteen"))
        assertEquals(Application.EXIT_OK, exit)
        assertEquals("added #1: 12.50 food on 2026-12-05", output())
    }

    @Test
    fun `add exits two on a usage error`() {
        val exit = application().run(listOf("add", "--amount", "twelve", "--category", "food"))
        assertEquals(Application.EXIT_USAGE, exit)
        assertTrue(output().contains("not an amount"))
        assertTrue(output().contains("expenses help"))
    }

    @Test
    fun `add exits one when the ledger rejects the amount`() {
        val exit = application().run(listOf("add", "--amount", "0", "--category", "food"))
        assertEquals(Application.EXIT_REJECTED, exit)
        assertTrue(output().contains("amount: must be greater than zero"))
    }

    @Test
    fun `add warns when a category is over budget`() {
        val application = application()
        application.run(listOf("budget", "set", "--category", "food", "--amount", "10"))
        application.run(listOf("add", "--amount", "12.50", "--category", "food"))
        assertTrue(output().contains("warning: food is over budget for 2026-12 by 2.50"))
    }

    @Test
    fun `add does not warn while the category is within budget`() {
        val application = application()
        application.run(listOf("budget", "set", "--category", "food", "--amount", "100"))
        application.run(listOf("add", "--amount", "12.50", "--category", "food"))
        assertTrue(!output().contains("warning"))
    }

    @Test
    fun `list prints a table with a total`() {
        val application = application()
        application.run(listOf("add", "--amount", "12.50", "--category", "food", "--note", "canteen"))
        lines.clear()
        assertEquals(Application.EXIT_OK, application.run(listOf("list")))
        assertTrue(output().startsWith("ID    DATE"), output())
        assertTrue(output().contains("12.50"))
        assertTrue(output().contains("1 expense(s)"))
    }

    @Test
    fun `list explains an empty result`() {
        application().run(listOf("list", "--category", "health"))
        assertEquals("no expenses matched the filter", output())
    }

    @Test
    fun `delete reports the identifier`() {
        val application = application()
        application.run(listOf("add", "--amount", "5", "--category", "food"))
        lines.clear()
        assertEquals(Application.EXIT_OK, application.run(listOf("delete", "--id", "1")))
        assertEquals("deleted #1", output())
    }

    @Test
    fun `delete of an unknown id exits one`() {
        assertEquals(Application.EXIT_REJECTED, application().run(listOf("delete", "--id", "99")))
        assertTrue(output().contains("expense #99 does not exist"))
    }

    @Test
    fun `monthly report prints every month in the range`() {
        val application = application()
        application.run(listOf("add", "--amount", "10", "--category", "food", "--date", "2026-11-10"))
        lines.clear()
        application.run(listOf("report", "monthly", "--from", "2026-11", "--to", "2026-12"))
        assertTrue(output().contains("2026-11"))
        assertTrue(output().contains("2026-12"))
        assertTrue(output().contains("10.00"))
    }

    @Test
    fun `category report prints the ranked categories`() {
        val application = application()
        application.run(listOf("add", "--amount", "30", "--category", "housing"))
        application.run(listOf("add", "--amount", "10", "--category", "food"))
        lines.clear()
        application.run(listOf("report", "categories", "--month", "2026-12"))
        val report = output()
        assertTrue(report.indexOf("housing") < report.indexOf("food"), report)
        assertTrue(report.contains("40.00"))
    }

    @Test
    fun `category report explains an empty month`() {
        application().run(listOf("report", "categories", "--month", "2026-01"))
        assertEquals("no expenses recorded in 2026-01", output())
    }

    @Test
    fun `budget set reports the new limit`() {
        application().run(listOf("budget", "set", "--category", "food", "--amount", "300"))
        assertEquals("budget food set to 300.00", output())
    }

    @Test
    fun `budget status explains that no budget is set`() {
        application().run(listOf("budget", "status"))
        assertTrue(output().contains("no budgets set"))
    }

    @Test
    fun `budget status shows the remaining amount and the over state`() {
        val application = application()
        application.run(listOf("budget", "set", "--category", "food", "--amount", "10"))
        application.run(listOf("add", "--amount", "12.50", "--category", "food"))
        lines.clear()
        application.run(listOf("budget", "status", "--month", "2026-12"))
        val status = output()
        assertTrue(status.contains("food"))
        assertTrue(status.contains("-2.50"))
        assertTrue(status.contains("over by 2.50"))
    }

    @Test
    fun `help prints the usage block`() {
        application().run(listOf("help"))
        assertTrue(output().contains("usage:"))
        assertTrue(output().contains(Category.labels))
    }

    @Test
    fun `version prints the version`() {
        application().run(listOf("version"))
        assertEquals("expenses 1.0.0", output())
    }
}
