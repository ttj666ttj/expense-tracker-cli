package ie.setu.expenses.persistence

import ie.setu.expenses.domain.Category
import ie.setu.expenses.domain.Expense
import ie.setu.expenses.domain.StorageException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

class TsvExpenseRepositoryTest {
    @TempDir
    lateinit var directory: Path

    private val ledger: Path get() = directory.resolve("ledger.tsv")

    private fun repository() = TsvExpenseRepository(ledger)

    private val sample =
        listOf(
            Expense(1L, LocalDate.of(2026, 11, 3), 1250L, Category.FOOD, "lunch at the canteen"),
            Expense(2L, LocalDate.of(2026, 11, 4), 350L, Category.TRANSPORT, "bus to campus"),
        )

    @Test
    fun `a missing file loads an empty ledger`() {
        val snapshot = repository().load()
        assertTrue(snapshot.expenses.isEmpty())
        assertTrue(snapshot.budgets.isEmpty())
    }

    @Test
    fun `expenses survive a save and load`() {
        repository().save(LedgerSnapshot(sample, mapOf(Category.FOOD to 30000L)))
        val reloaded = repository().load()
        assertEquals(sample, reloaded.expenses)
        assertEquals(30000L, reloaded.budgets[Category.FOOD])
    }

    @Test
    fun `the file starts with a format header`() {
        repository().save(LedgerSnapshot(sample))
        assertEquals(TsvExpenseRepository.HEADER, Files.readAllLines(ledger).first())
    }

    @Test
    fun `tabs newlines and backslashes in a note survive a round trip`() {
        val awkward = "coffee\tand\ncake \\ biscuit"
        val snapshot = LedgerSnapshot(listOf(Expense(1L, LocalDate.of(2026, 11, 3), 100L, Category.FOOD, awkward)))
        repository().save(snapshot)
        assertEquals(
            awkward,
            repository()
                .load()
                .expenses
                .single()
                .note,
        )
    }

    @Test
    fun `the saved file has no raw newline inside a record`() {
        val snapshot = LedgerSnapshot(listOf(Expense(1L, LocalDate.of(2026, 11, 3), 100L, Category.FOOD, "a\nb")))
        repository().save(snapshot)
        assertEquals(2, Files.readAllLines(ledger).size)
    }

    @Test
    fun `records are written in id order`() {
        repository().save(LedgerSnapshot(sample.reversed()))
        val ids = repository().load().expenses.map { it.id }
        assertEquals(listOf(1L, 2L), ids)
    }

    @Test
    fun `saving creates the parent directory`() {
        val nested = TsvExpenseRepository(directory.resolve("nested/inside/ledger.tsv"))
        nested.save(LedgerSnapshot(sample))
        assertTrue(Files.exists(directory.resolve("nested/inside/ledger.tsv")))
    }

    @Test
    fun `saving leaves no temporary file behind`() {
        repository().save(LedgerSnapshot(sample))
        val leftovers =
            Files.list(directory).use { files ->
                files.filter { it.fileName.toString().endsWith(".tmp") }.count()
            }
        assertEquals(0L, leftovers)
    }

    @Test
    fun `an unknown record type is reported with its line number`() {
        Files.write(ledger, listOf(TsvExpenseRepository.HEADER, "X\t1"))
        val failure = assertThrows(StorageException::class.java) { repository().load() }
        assertTrue(failure.message!!.contains("line 2"), failure.message)
    }

    @Test
    fun `a malformed amount is reported with its line number`() {
        Files.write(ledger, listOf("E\t1\t2026-11-03\tnot-a-number\tfood\tnote"))
        val failure = assertThrows(StorageException::class.java) { repository().load() }
        assertTrue(failure.message!!.contains("line 1"), failure.message)
    }

    @Test
    fun `an unknown category is reported with its line number`() {
        Files.write(ledger, listOf("E\t1\t2026-11-03\t100\tholidays\tnote"))
        val failure = assertThrows(StorageException::class.java) { repository().load() }
        assertTrue(failure.message!!.contains("unknown category"), failure.message)
    }

    @Test
    fun `a record with too few fields is rejected`() {
        Files.write(ledger, listOf("E\t1\t2026-11-03\t100\tfood"))
        val failure = assertThrows(StorageException::class.java) { repository().load() }
        assertTrue(failure.message!!.contains("expected 6 fields"), failure.message)
    }

    @Test
    fun `an unparsable date is rejected`() {
        Files.write(ledger, listOf("E\t1\t03/11/2026\t100\tfood\tnote"))
        val failure = assertThrows(StorageException::class.java) { repository().load() }
        assertTrue(failure.message!!.contains("ISO-8601"), failure.message)
    }

    @Test
    fun `blank lines and comments are ignored`() {
        Files.write(
            ledger,
            listOf(TsvExpenseRepository.HEADER, "", "# a note to self", "E\t1\t2026-11-03\t100\tfood\tok"),
        )
        assertEquals(1, repository().load().expenses.size)
    }

    @Test
    fun `saving an empty ledger keeps only the header`() {
        repository().save(LedgerSnapshot())
        val lines = Files.readAllLines(ledger)
        assertEquals(1, lines.size)
        assertFalse(lines.first().startsWith("E"))
    }

    @Test
    fun `a budget record is read back`() {
        Files.write(ledger, listOf("B\tfood\t30000"))
        assertEquals(30000L, repository().load().budgets[Category.FOOD])
    }
}
