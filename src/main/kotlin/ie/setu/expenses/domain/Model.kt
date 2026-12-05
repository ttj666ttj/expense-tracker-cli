package ie.setu.expenses.domain

import java.time.LocalDate

/**
 * The fixed set of spending categories.
 *
 * A category is an `enum` rather than a string because the reports aggregate by
 * category and an `EnumMap`/`EnumSet` keyed on a closed type cannot contain a
 * typo or a duplicate spelling of the same category.
 */
enum class Category(
    val label: String,
) {
    FOOD("food"),
    TRANSPORT("transport"),
    HOUSING("housing"),
    UTILITIES("utilities"),
    HEALTH("health"),
    EDUCATION("education"),
    ENTERTAINMENT("entertainment"),
    OTHER("other"),
    ;

    companion object {
        val labels: String = entries.joinToString(", ") { it.label }

        /** Accepts both the display label and the enum name, ignoring case. */
        fun parse(raw: String): Category? {
            val value = raw.trim()
            return entries.firstOrNull {
                it.label.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true)
            }
        }
    }
}

/**
 * Money is held as a whole number of minor units (pence) everywhere in the
 * application. Parsing and formatting are the only places that know about the
 * decimal point, which keeps totals exact.
 */
object Money {
    private const val MINOR_UNITS_PER_UNIT = 100L
    private val PATTERN = Regex("^-?\\d{1,9}(\\.\\d{1,2})?$")

    /** Returns the amount in minor units, or `null` when the text is not a decimal amount. */
    fun parse(raw: String): Long? {
        val text = raw.trim()
        if (!PATTERN.matches(text)) return null
        val negative = text.startsWith("-")
        val unsigned = text.removePrefix("-")
        val parts = unsigned.split(".")
        val units = parts[0].toLongOrNull() ?: return null
        val fraction = if (parts.size == 2) parts[1].padEnd(2, '0').toLong() else 0L
        val minor = units * MINOR_UNITS_PER_UNIT + fraction
        return if (negative) -minor else minor
    }

    fun format(minorUnits: Long): String {
        val sign = if (minorUnits < 0) "-" else ""
        val absolute = kotlin.math.abs(minorUnits)
        val units = absolute / MINOR_UNITS_PER_UNIT
        val fraction = absolute % MINOR_UNITS_PER_UNIT
        return "$sign$units.${fraction.toString().padStart(2, '0')}"
    }
}

/**
 * One recorded expense. [amountMinor] is in minor units; [note] is trimmed and
 * non-blank but is otherwise free text.
 */
data class Expense(
    val id: Long,
    val date: LocalDate,
    val amountMinor: Long,
    val category: Category,
    val note: String,
)
