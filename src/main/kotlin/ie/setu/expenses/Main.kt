package ie.setu.expenses

import ie.setu.expenses.cli.Application
import ie.setu.expenses.domain.ExpenseBook
import ie.setu.expenses.persistence.TsvExpenseRepository
import java.nio.file.Path
import kotlin.system.exitProcess

/**
 * The only place that touches the environment. `EXPENSES_LEDGER` names the file
 * outright (used by the demonstration and the tests); otherwise the ledger lives
 * in `$EXPENSES_HOME/.expenses/ledger.tsv`, falling back to the user's home.
 *
 * This file is excluded from coverage because it has no branching logic beyond
 * path selection and cannot fail in a way worth asserting.
 */
fun main(args: Array<String>) {
    val application = Application(ExpenseBook(TsvExpenseRepository(ledgerPath())))
    exitProcess(application.run(args.toList()))
}

internal fun ledgerPath(): Path {
    val explicit = System.getenv("EXPENSES_LEDGER")?.takeIf { it.isNotBlank() }
    if (explicit != null) return Path.of(explicit)
    val home = System.getenv("EXPENSES_HOME")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home")
    return Path.of(home, ".expenses", "ledger.tsv")
}
