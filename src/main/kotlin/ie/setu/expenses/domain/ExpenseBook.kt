package ie.setu.expenses.domain

import ie.setu.expenses.persistence.ExpenseRepository
import ie.setu.expenses.persistence.LedgerSnapshot
import java.time.LocalDate
import java.time.YearMonth
import java.util.EnumMap
import java.util.TreeMap

/**
 * The ledger itself: every rule about what an expense is, how it is indexed and
 * how totals are computed lives here, and nothing else in the application is
 * allowed to compute a total on its own.
 *
 * Three structures carry the work:
 *
 * * `byMonth` — a [TreeMap] from month to expenses. Expense listing, month-range
 *   reports and "the last six months" all need a contiguous ordered range, which
 *   is exactly what a `TreeMap` gives in `O(log n + k)` instead of a full scan.
 * * `byToken` — an inverted index from a lower-cased note word to the identifiers
 *   of the expenses that contain it. Without it `--search` is a linear scan of
 *   every note on every call.
 * * `budgets` — an [EnumMap] keyed by [Category]. The key set is closed and small,
 *   so an array-backed map keeps the report order stable and the lookup constant.
 *
 * Every mutation is written through [repository] before it is returned, so an
 * interrupted session cannot leave the in-memory ledger ahead of the file.
 */
class ExpenseBook(
    private val repository: ExpenseRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    private val byId = LinkedHashMap<Long, Expense>()
    private val byMonth = TreeMap<YearMonth, MutableList<Expense>>()
    private val byToken = HashMap<String, MutableSet<Long>>()
    private val budgets = EnumMap<Category, Long>(Category::class.java)
    private var nextId = 1L

    init {
        val snapshot = repository.load()
        snapshot.expenses.forEach { index(it) }
        budgets.putAll(snapshot.budgets)
        nextId = (byId.keys.maxOrNull() ?: 0L) + 1L
    }

    fun add(
        date: LocalDate,
        amountMinor: Long,
        category: Category,
        note: String,
    ): Expense {
        validateDate(date)
        validateAmount(amountMinor)
        val expense = Expense(nextId, date, amountMinor, category, validateNote(note))
        index(expense)
        nextId += 1
        persist()
        return expense
    }

    fun delete(id: Long) {
        val existing = byId[id] ?: throw UnknownExpenseException(id)
        unindex(existing)
        persist()
    }

    fun find(id: Long): Expense? = byId[id]

    fun all(): List<Expense> = byId.values.sortedWith(RECENCY)

    fun size(): Int = byId.size

    /**
     * Everything matching the filters, most recent first. [text] is matched
     * against note words through the inverted index; several words must all be
     * present.
     */
    fun query(
        from: YearMonth? = null,
        to: YearMonth? = null,
        category: Category? = null,
        text: String? = null,
        limit: Int = Int.MAX_VALUE,
    ): List<Expense> {
        val candidates = if (text != null) search(text) else byId.values.toList()
        return candidates
            .asSequence()
            .filter { from == null || !YearMonth.from(it.date).isBefore(from) }
            .filter { to == null || !YearMonth.from(it.date).isAfter(to) }
            .filter { category == null || it.category == category }
            .sortedWith(RECENCY)
            .take(limit)
            .toList()
    }

    /** One entry per month in the range, including months with no expenses. */
    fun monthlyTotals(
        from: YearMonth,
        to: YearMonth,
    ): Map<YearMonth, Long> {
        val totals = TreeMap<YearMonth, Long>()
        if (from > to) return totals
        var month = from
        while (month <= to) {
            totals[month] = byMonth[month].orEmpty().sumOf { it.amountMinor }
            month = month.plusMonths(1)
        }
        return totals
    }

    /** Every category, with zero for a category that has no expenses in the range. */
    fun categoryTotals(
        from: YearMonth,
        to: YearMonth,
    ): Map<Category, Long> {
        val totals = EnumMap<Category, Long>(Category::class.java)
        Category.entries.forEach { totals[it] = 0L }
        inRange(from, to).forEach { expense ->
            totals[expense.category] = totals.getValue(expense.category) + expense.amountMinor
        }
        return totals
    }

    /** The [count] categories with the largest spend in the range, largest first. */
    fun topCategories(
        from: YearMonth,
        to: YearMonth,
        count: Int,
    ): List<Pair<Category, Long>> =
        categoryTotals(from, to)
            .entries
            .filter { it.value > 0L }
            .sortedWith(compareByDescending<Map.Entry<Category, Long>> { it.value }.thenBy { it.key.label })
            .take(count)
            .map { it.key to it.value }

    fun setBudget(
        category: Category,
        amountMinor: Long,
    ) {
        if (amountMinor < 0L) throw ValidationException("budget", "must not be negative")
        budgets[category] = amountMinor
        persist()
    }

    fun budget(category: Category): Long? = budgets[category]

    fun budgets(): Map<Category, Long> = budgetsSnapshot()

    fun spent(
        category: Category,
        month: YearMonth,
    ): Long = byMonth[month].orEmpty().filter { it.category == category }.sumOf { it.amountMinor }

    private fun search(text: String): List<Expense> {
        val tokens = tokenise(text)
        if (tokens.isEmpty()) return emptyList()
        val postings = tokens.map { byToken[it] ?: emptySet() }
        val smallest = postings.minBy { it.size }
        return smallest
            .mapNotNull { byId[it] }
            .filter { expense -> postings.all { posting -> expense.id in posting } }
            .sortedWith(RECENCY)
    }

    private fun inRange(
        from: YearMonth?,
        to: YearMonth?,
    ): List<Expense> {
        if (byMonth.isEmpty()) return emptyList()
        val lower = from ?: byMonth.firstKey()
        val upper = to ?: byMonth.lastKey()
        if (lower > upper) return emptyList()
        return byMonth.subMap(lower, true, upper, true).values.flatten()
    }

    private fun index(expense: Expense) {
        byId[expense.id] = expense
        byMonth.getOrPut(YearMonth.from(expense.date)) { mutableListOf() }.add(expense)
        tokenise(expense.note).forEach { token ->
            byToken.getOrPut(token) { mutableSetOf() }.add(expense.id)
        }
    }

    private fun unindex(expense: Expense) {
        byId.remove(expense.id)
        val month = YearMonth.from(expense.date)
        byMonth[month]?.let { entries ->
            entries.removeAll { it.id == expense.id }
            if (entries.isEmpty()) byMonth.remove(month)
        }
        tokenise(expense.note).forEach { token ->
            byToken[token]?.let { posting ->
                posting.remove(expense.id)
                if (posting.isEmpty()) byToken.remove(token)
            }
        }
    }

    private fun persist() {
        repository.save(LedgerSnapshot(all(), budgetsSnapshot()))
    }

    private fun budgetsSnapshot(): Map<Category, Long> {
        val copy = EnumMap<Category, Long>(Category::class.java)
        copy.putAll(budgets)
        return copy
    }

    private fun validateDate(date: LocalDate) {
        if (date.isBefore(MIN_DATE)) throw ValidationException("date", "must not be earlier than $MIN_DATE")
        val latest = today().plusYears(1)
        if (date.isAfter(latest)) throw ValidationException("date", "must not be later than $latest")
    }

    private fun validateAmount(amountMinor: Long) {
        if (amountMinor <= 0L) throw ValidationException("amount", "must be greater than zero")
        if (amountMinor > MAX_AMOUNT_MINOR) {
            throw ValidationException("amount", "must not exceed ${Money.format(MAX_AMOUNT_MINOR)}")
        }
    }

    private fun validateNote(note: String): String {
        val trimmed = note.trim()
        if (trimmed.isEmpty()) throw ValidationException("note", "must not be blank")
        if (trimmed.length > MAX_NOTE_LENGTH) {
            throw ValidationException("note", "must be at most $MAX_NOTE_LENGTH characters")
        }
        return trimmed
    }

    private fun tokenise(text: String): Set<String> =
        text
            .lowercase()
            .split(TOKEN_SEPARATOR)
            .filter { it.isNotEmpty() }
            .toSet()

    companion object {
        val MIN_DATE: LocalDate = LocalDate.of(2000, 1, 1)
        const val MAX_NOTE_LENGTH = 120
        const val MAX_AMOUNT_MINOR = 100_000_000_00L
        private val TOKEN_SEPARATOR = Regex("[^\\p{L}\\p{N}]+")
        private val RECENCY: Comparator<Expense> =
            compareByDescending<Expense> { it.date }.thenByDescending { it.id }
    }
}
