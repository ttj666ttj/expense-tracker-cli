package ie.setu.expenses.domain

import ie.setu.expenses.persistence.InMemoryExpenseRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class ExpenseBookReportingTest {
    private val today = LocalDate.of(2026, 12, 5)
    private val december = YearMonth.of(2026, 12)

    private fun book(): ExpenseBook = ExpenseBook(InMemoryExpenseRepository()) { today }

    @Test
    fun `monthly totals include months without expenses`() {
        val book = book()
        book.add(LocalDate.of(2026, 9, 10), 500L, Category.FOOD, "september")
        book.add(LocalDate.of(2026, 11, 10), 250L, Category.FOOD, "november")
        val totals = book.monthlyTotals(YearMonth.of(2026, 9), YearMonth.of(2026, 11))
        assertEquals(
            listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11)),
            totals.keys.toList(),
        )
        assertEquals(0L, totals[YearMonth.of(2026, 10)])
        assertEquals(750L, totals.values.sum())
    }

    @Test
    fun `monthly totals for a reversed range are empty`() {
        val book = book()
        book.add(today, 100L, Category.FOOD, "canteen")
        assertTrue(book.monthlyTotals(YearMonth.of(2026, 12), YearMonth.of(2026, 1)).isEmpty())
    }

    @Test
    fun `monthly totals for an empty ledger are all zero`() {
        val totals = book().monthlyTotals(december, december)
        assertEquals(0L, totals[december])
    }

    @Test
    fun `category totals report zero for an unused category`() {
        val book = book()
        book.add(today, 1250L, Category.FOOD, "canteen")
        val totals = book.categoryTotals(december, december)
        assertEquals(Category.entries.size, totals.size)
        assertEquals(1250L, totals[Category.FOOD])
        assertEquals(0L, totals[Category.HOUSING])
    }

    @Test
    fun `top categories are ordered by spend and limited`() {
        val book = book()
        book.add(today, 100L, Category.FOOD, "a")
        book.add(today, 900L, Category.HOUSING, "b")
        book.add(today, 500L, Category.TRANSPORT, "c")
        assertEquals(
            listOf(Category.HOUSING to 900L, Category.TRANSPORT to 500L),
            book.topCategories(december, december, 2),
        )
    }

    @Test
    fun `top categories skip categories with no spend`() {
        val book = book()
        book.add(today, 100L, Category.FOOD, "a")
        assertEquals(1, book.topCategories(december, december, 5).size)
    }

    @Test
    fun `a budget is stored and returned`() {
        val repository = InMemoryExpenseRepository()
        val book = ExpenseBook(repository) { today }
        book.setBudget(Category.FOOD, 30000L)
        assertEquals(30000L, book.budget(Category.FOOD))
        assertEquals(30000L, repository.load().budgets[Category.FOOD])
    }

    @Test
    fun `a budget without a category is null`() {
        assertNull(book().budget(Category.HEALTH))
    }

    @Test
    fun `a negative budget is rejected`() {
        assertThrows(ValidationException::class.java) { book().setBudget(Category.FOOD, -1L) }
    }

    @Test
    fun `budgets returns a copy that cannot change the ledger`() {
        val book = book()
        book.setBudget(Category.FOOD, 30000L)
        val copy = book.budgets().toMutableMap()
        copy[Category.FOOD] = 1L
        assertEquals(30000L, book.budget(Category.FOOD))
    }

    @Test
    fun `spent totals only the requested category and month`() {
        val book = book()
        book.add(LocalDate.of(2026, 12, 1), 1000L, Category.FOOD, "a")
        book.add(LocalDate.of(2026, 12, 2), 500L, Category.FOOD, "b")
        book.add(LocalDate.of(2026, 12, 3), 700L, Category.TRANSPORT, "c")
        book.add(LocalDate.of(2026, 11, 30), 300L, Category.FOOD, "d")
        assertEquals(1500L, book.spent(Category.FOOD, december))
    }

    @Test
    fun `spent on a month with no expenses is zero`() {
        assertEquals(0L, book().spent(Category.FOOD, december))
    }
}
