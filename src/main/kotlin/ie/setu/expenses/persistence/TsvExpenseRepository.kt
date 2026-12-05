package ie.setu.expenses.persistence

import ie.setu.expenses.domain.Category
import ie.setu.expenses.domain.Expense
import ie.setu.expenses.domain.StorageException
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.LocalDate

/**
 * Stores the ledger as tab-separated text, one record per line:
 *
 * ```
 * #expenses-v1
 * E	1	2026-11-03	1250	food	lunch at the canteen
 * B	food	20000
 * ```
 *
 * Text was chosen over a database because the file has to be readable by a
 * marker with no tooling, and over JSON because parsing JSON properly needs a
 * dependency that buys nothing here. The header records the format version so a
 * later format change can be detected instead of silently misread.
 *
 * Writes go to a temporary file in the same directory and are then moved over
 * the ledger, so a process killed mid-write leaves the previous ledger intact.
 */
class TsvExpenseRepository(
    private val path: Path,
) : ExpenseRepository {
    override fun load(): LedgerSnapshot {
        if (!Files.exists(path)) return LedgerSnapshot()
        val lines =
            try {
                Files.readAllLines(path)
            } catch (failure: IOException) {
                throw StorageException("cannot read $path", failure)
            }
        val expenses = mutableListOf<Expense>()
        val budgets = LinkedHashMap<Category, Long>()
        lines.forEachIndexed { index, line -> readRecord(index + 1, line, expenses, budgets) }
        return LedgerSnapshot(expenses, budgets)
    }

    override fun save(snapshot: LedgerSnapshot) {
        val lines =
            buildList {
                add(HEADER)
                snapshot.expenses.sortedBy { it.id }.forEach { expense ->
                    add(
                        listOf(
                            RECORD_EXPENSE,
                            expense.id.toString(),
                            expense.date.toString(),
                            expense.amountMinor.toString(),
                            expense.category.label,
                            escape(expense.note),
                        ).joinToString(FIELD_SEPARATOR),
                    )
                }
                snapshot.budgets.entries.sortedBy { it.key.label }.forEach { entry ->
                    add(
                        listOf(RECORD_BUDGET, entry.key.label, entry.value.toString()).joinToString(FIELD_SEPARATOR),
                    )
                }
            }
        writeAtomically(lines)
    }

    private fun readRecord(
        lineNumber: Int,
        line: String,
        expenses: MutableList<Expense>,
        budgets: MutableMap<Category, Long>,
    ) {
        if (line.isBlank() || line.startsWith("#")) return
        val fields = line.split(FIELD_SEPARATOR)
        when (fields.first()) {
            RECORD_EXPENSE -> expenses.add(readExpense(lineNumber, fields))
            RECORD_BUDGET -> {
                requireFieldCount(lineNumber, fields, BUDGET_FIELDS)
                budgets[readCategory(lineNumber, fields[1])] = readAmount(lineNumber, fields[2])
            }

            else -> throw StorageException("line $lineNumber: unknown record type '${fields.first()}'")
        }
    }

    private fun readExpense(
        lineNumber: Int,
        fields: List<String>,
    ): Expense {
        requireFieldCount(lineNumber, fields, EXPENSE_FIELDS)
        val id =
            fields[1].toLongOrNull() ?: throw StorageException("line $lineNumber: id '${fields[1]}' is not a number")
        val date =
            try {
                LocalDate.parse(fields[2])
            } catch (failure: java.time.format.DateTimeParseException) {
                throw StorageException("line $lineNumber: date '${fields[2]}' is not ISO-8601", failure)
            }
        val amount = readAmount(lineNumber, fields[3])
        return Expense(id, date, amount, readCategory(lineNumber, fields[4]), unescape(fields[5]))
    }

    private fun requireFieldCount(
        lineNumber: Int,
        fields: List<String>,
        expected: Int,
    ) {
        if (fields.size != expected) {
            throw StorageException("line $lineNumber: expected $expected fields, found ${fields.size}")
        }
    }

    private fun readAmount(
        lineNumber: Int,
        raw: String,
    ): Long = raw.toLongOrNull() ?: throw StorageException("line $lineNumber: amount '$raw' is not a number")

    private fun readCategory(
        lineNumber: Int,
        raw: String,
    ): Category = Category.parse(raw) ?: throw StorageException("line $lineNumber: unknown category '$raw'")

    private fun writeAtomically(lines: List<String>) {
        val absolute = path.toAbsolutePath()
        val directory = absolute.parent
        try {
            if (directory != null) Files.createDirectories(directory)
            val temporary = Files.createTempFile(directory, "ledger", ".tmp")
            Files.write(temporary, lines)
            try {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (unsupported: AtomicMoveNotSupportedException) {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (failure: IOException) {
            throw StorageException("cannot write $absolute", failure)
        }
    }

    private fun escape(value: String): String = value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    private fun unescape(value: String): String {
        val result = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val character = value[index]
            if (character == '\\' && index + 1 < value.length) {
                index += 1
                result.append(
                    when (value[index]) {
                        't' -> '\t'
                        'n' -> '\n'
                        else -> value[index]
                    },
                )
            } else {
                result.append(character)
            }
            index += 1
        }
        return result.toString()
    }

    companion object {
        const val HEADER = "#expenses-v1"
        const val RECORD_EXPENSE = "E"
        const val RECORD_BUDGET = "B"
        const val FIELD_SEPARATOR = "\t"
        private const val EXPENSE_FIELDS = 6
        private const val BUDGET_FIELDS = 3
    }
}
