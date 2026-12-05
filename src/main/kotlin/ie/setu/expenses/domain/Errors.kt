package ie.setu.expenses.domain

/**
 * Base type for every failure the application expects to handle. The command
 * layer catches this type, prints the message without a stack trace and returns
 * a non-zero exit code, so a user never sees a Kotlin stack trace for a mistake
 * in their input.
 */
sealed class ExpenseException(
    message: String,
) : Exception(message)

/** A field failed validation before it reached the ledger. */
class ValidationException(
    val field: String,
    val reason: String,
) : ExpenseException("$field: $reason")

/** An operation referred to an expense that is not in the ledger. */
class UnknownExpenseException(
    val id: Long,
) : ExpenseException("expense #$id does not exist")

/** The ledger file could not be read or written, or contains a malformed record. */
class StorageException(
    val detail: String,
    cause: Throwable? = null,
) : ExpenseException("storage: $detail") {
    init {
        if (cause != null) initCause(cause)
    }
}
