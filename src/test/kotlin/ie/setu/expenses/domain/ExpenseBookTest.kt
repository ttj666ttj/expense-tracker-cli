package ie.setu.expenses.domain

import ie.setu.expenses.persistence.ExpenseRepository
import ie.setu.expenses.persistence.InMemoryExpenseRepository
import ie.setu.expenses.persistence.LedgerSnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class ExpenseBookTest {
    private val today = LocalDate.of(2026, 12, 5)

    private fun book(repository: ExpenseRepository = InMemoryExpenseRepository()): ExpenseBook =
        ExpenseBook(repository) { today }

    @Test
    fun `add assigns sequential ids from one`() {
        val book = book()
        assertEquals(1L, book.add(today, 1250L, Category.FOOD, "canteen").id)
        assertEquals(2L, book.add(today, 300L, Category.TRANSPORT, "bus").id)
    }

    @Test
    fun `add trims the note`() {
        val book = book()
        assertEquals("canteen lunch", book.add(today, 1250L, Category.FOOD, "  canteen lunch ").note)
    }

    @Test
    fun `add persists the ledger`() {
        val repository = InMemoryExpenseRepository()
        book(repository).add(today, 1250L, Category.FOOD, "canteen")
        assertEquals(1, repository.saveCount)
        assertEquals(1, repository.load().expenses.size)
    }

    @Test
    fun `add rejects a zero amount`() {
        val failure =
            assertThrows(ValidationException::class.java) {
                book().add(today, 0L, Category.FOOD, "free sample")
            }
        assertEquals("amount", failure.field)
    }

    @Test
    fun `add rejects a negative amount`() {
        assertThrows(ValidationException::class.java) {
            book().add(today, -1L, Category.FOOD, "refund")
        }
    }

    @Test
    fun `add rejects an amount above the ceiling`() {
        assertThrows(ValidationException::class.java) {
            book().add(today, ExpenseBook.MAX_AMOUNT_MINOR + 1L, Category.HOUSING, "flat")
        }
    }

    @Test
    fun `add rejects a blank note`() {
        val failure =
            assertThrows(ValidationException::class.java) {
                book().add(today, 100L, Category.OTHER, "   ")
            }
        assertEquals("note", failure.field)
    }

    @Test
    fun `add rejects an over-long note`() {
        assertThrows(ValidationException::class.java) {
            book().add(today, 100L, Category.OTHER, "x".repeat(ExpenseBook.MAX_NOTE_LENGTH + 1))
        }
    }

    @Test
    fun `add rejects a date before the supported range`() {
        assertThrows(ValidationException::class.java) {
            book().add(LocalDate.of(1999, 12, 31), 100L, Category.OTHER, "ancient")
        }
    }

    @Test
    fun `add rejects a date more than a year in the future`() {
        assertThrows(ValidationException::class.java) {
            book().add(today.plusYears(1).plusDays(1), 100L, Category.OTHER, "typo")
        }
    }

    @Test
    fun `delete removes the expense and reports an unknown id`() {
        val book = book()
        val expense = book.add(today, 1250L, Category.FOOD, "canteen")
        book.delete(expense.id)
        assertNull(book.find(expense.id))
        assertEquals(0, book.size())
        val failure = assertThrows(UnknownExpenseException::class.java) { book.delete(expense.id) }
        assertEquals(expense.id, failure.id)
    }

    @Test
    fun `delete removes the note from the search index`() {
        val book = book()
        val expense = book.add(today, 1250L, Category.FOOD, "canteen lunch")
        book.delete(expense.id)
        assertTrue(book.query(text = "canteen").isEmpty())
    }

    @Test
    fun `query returns most recent first`() {
        val book = book()
        book.add(LocalDate.of(2026, 11, 1), 100L, Category.FOOD, "old")
        book.add(LocalDate.of(2026, 11, 20), 200L, Category.FOOD, "new")
        assertEquals(listOf("new", "old"), book.query().map { it.note })
    }

    @Test
    fun `query filters by month range`() {
        val book = book()
        book.add(LocalDate.of(2026, 10, 31), 100L, Category.FOOD, "october")
        book.add(LocalDate.of(2026, 11, 15), 200L, Category.FOOD, "november")
        book.add(LocalDate.of(2026, 12, 2), 300L, Category.FOOD, "december")
        val lastTwoMonths = book.query(from = YearMonth.of(2026, 11), to = YearMonth.of(2026, 12))
        assertEquals(listOf("december", "november"), lastTwoMonths.map { it.note })
    }

    @Test
    fun `query filters by category`() {
        val book = book()
        book.add(today, 100L, Category.FOOD, "canteen")
        book.add(today, 200L, Category.TRANSPORT, "bus")
        assertEquals(listOf("bus"), book.query(category = Category.TRANSPORT).map { it.note })
    }

    @Test
    fun `query limits the result size`() {
        val book = book()
        repeat(5) { index -> book.add(today, 100L, Category.FOOD, "item $index") }
        assertEquals(2, book.query(limit = 2).size)
    }

    @Test
    fun `search is case insensitive and ignores punctuation`() {
        val book = book()
        book.add(today, 100L, Category.FOOD, "Coffee, Croissant")
        assertEquals(1, book.query(text = "COFFEE").size)
        assertEquals(1, book.query(text = "croissant").size)
    }

    @Test
    fun `search requires every word to be present`() {
        val book = book()
        book.add(today, 100L, Category.FOOD, "coffee and cake")
        book.add(today, 100L, Category.FOOD, "coffee only")
        assertEquals(1, book.query(text = "coffee cake").size)
    }

    @Test
    fun `search on an unknown word finds nothing`() {
        val book = book()
        book.add(today, 100L, Category.FOOD, "coffee")
        assertTrue(book.query(text = "petrol").isEmpty())
    }

    @Test
    fun `search combines with the category filter`() {
        val book = book()
        book.add(today, 100L, Category.FOOD, "coffee")
        book.add(today, 100L, Category.ENTERTAINMENT, "coffee concert")
        assertEquals(listOf("coffee"), book.query(category = Category.FOOD, text = "coffee").map { it.note })
    }

    @Test
    fun `loading a snapshot restores the next id after the largest`() {
        val existing = Expense(7L, today, 100L, Category.FOOD, "existing")
        val repository = InMemoryExpenseRepository(LedgerSnapshot(listOf(existing)))
        val book = book(repository)
        assertEquals(8L, book.add(today, 100L, Category.FOOD, "new").id)
    }

    @Test
    fun `loading a snapshot restores the search index`() {
        val existing = Expense(1L, today, 100L, Category.FOOD, "restored coffee")
        val book = book(InMemoryExpenseRepository(LedgerSnapshot(listOf(existing))))
        assertNotNull(book.find(1L))
        assertEquals(listOf("restored coffee"), book.query(text = "coffee").map { it.note })
    }

    @Test
    fun `all returns every expense most recent first`() {
        val book = book()
        book.add(LocalDate.of(2026, 11, 1), 100L, Category.FOOD, "older")
        book.add(LocalDate.of(2026, 12, 1), 100L, Category.FOOD, "newer")
        assertEquals(listOf("newer", "older"), book.all().map { it.note })
    }
}
