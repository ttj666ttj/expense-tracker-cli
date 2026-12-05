package ie.setu.expenses.persistence

import ie.setu.expenses.domain.Category
import ie.setu.expenses.domain.Expense

/**
 * A complete picture of the ledger as it is stored: the expenses and the budget
 * for each category. Loading and saving whole snapshots keeps the storage layer
 * free of transaction logic, which is appropriate for a single-user command-line
 * tool whose ledger is a few thousand rows.
 */
data class LedgerSnapshot(
    val expenses: List<Expense> = emptyList(),
    val budgets: Map<Category, Long> = emptyMap(),
)

interface ExpenseRepository {
    fun load(): LedgerSnapshot

    fun save(snapshot: LedgerSnapshot)
}

/** Used by the tests, and by `Application` when the caller supplies no file. */
class InMemoryExpenseRepository(
    initial: LedgerSnapshot = LedgerSnapshot(),
) : ExpenseRepository {
    private var current: LedgerSnapshot = initial

    var saveCount: Int = 0
        private set

    override fun load(): LedgerSnapshot = current

    override fun save(snapshot: LedgerSnapshot) {
        current = snapshot
        saveCount += 1
    }
}
