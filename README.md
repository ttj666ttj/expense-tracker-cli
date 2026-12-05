# expenses — a command-line expense tracker

`expenses` is a small command-line application that records day-to-day spending
by category and answers the two questions a student actually asks of a budget:
*how much did I spend this month* and *where did it go*. It is written in Kotlin,
runs on the JVM with no runtime dependencies, keeps its data in a plain-text
ledger you can read and edit, and is built, tested and analysed by Gradle.

This repository is the Assignment 1 submission for **Software Development Tools**
(NUIST–SETU Joint Programme, 2026–2027).

| | |
| --- | --- |
| Domain assigned | Expense tracker with categories and monthly totals |
| Repository | `https://github.com/ttj666ttj/expense-tracker-cli` |
| Release tag | [`v1.0.0`](https://github.com/ttj666ttj/expense-tracker-cli/releases/tag/v1.0.0) |
| Report | `docs/report.pdf` (source `docs/report.md`) |
| Branching model | `docs/branching-model.md` |
| Project record | `PROJECT_RECORD.md` |

## Purpose

The tool is deliberately small; the toolchain around it is the point. It offers:

* `add`, `delete` and `list` for individual expenses, with validation of amount,
  date, category and note;
* `report monthly` for a month-by-month total with each month's share of the
  period;
* `report categories` for a ranked breakdown of one month;
* `budget set` / `budget status` to compare a category's spend against a limit,
  with a warning printed when a newly added expense takes it over.

All money is handled as integer minor units, so totals are exact.

## Build and run

Requirements: JDK 21 (the toolchain is pinned, so a JDK 21 must be available) and
nothing else — Gradle itself is provided by the wrapper.

```bash
git clone https://github.com/ttj666ttj/expense-tracker-cli
cd expense-tracker-cli
./gradlew build          # compile, test, analyse, verify coverage
./gradlew installDist    # produces build/install/expenses/bin/expenses
./build/install/expenses/bin/expenses help
```

On Windows use `gradlew.bat` and `build\install\expenses\bin\expenses.bat`.

The ledger is `$EXPENSES_HOME/.expenses/ledger.tsv`, falling back to
`~/.expenses/ledger.tsv`. Set `EXPENSES_LEDGER` to point at a specific file —
which is how the demonstration uses a scratch ledger instead of real data.

### Tests, coverage and analysis

```bash
./gradlew test                          # 115 tests, JUnit 5
./gradlew jacocoTestReport              # HTML report in build/reports/jacoco/test/html
./gradlew jacocoTestCoverageVerification  # fails below 80% line coverage
./gradlew ktlintCheck                   # static analysis
./gradlew check                         # all of the above, plus the coverage gate
```

## Using it

```console
$ expenses add --amount 4.60 --category food --date 2026-12-03 --note "canteen lunch"
added #9: 4.60 food on 2026-12-03

$ expenses list --month 2026-11
ID    DATE        CATEGORY           AMOUNT  NOTE
---------------------------------------------------------------
7     2026-11-19  education           54.00  textbook
6     2026-11-08  entertainment        9.99  cinema ticket
8     2026-11-01  housing            420.00  november rent
---------------------------------------------------------------
                  total              483.99  3 expense(s)

$ expenses report monthly --from 2026-09 --to 2026-12
MONTH          TOTAL    SHARE
---------------------------------------------------------------
2026-09        42.60     4.2%  #
2026-10       493.50    48.2%  ####################
2026-11       483.99    47.2%  ###################
2026-12         4.60     0.4%
---------------------------------------------------------------
total        1024.69           4 month(s)

$ expenses budget set --category food --amount 100
budget food set to 100.00

$ expenses budget status --month 2026-12
CATEGORY             LIMIT      SPENT   REMAINING  STATE
------------------------------------------------------------------
food                100.00      99.60        0.40  within
------------------------------------------------------------------
month 2026-12; 'over' means the limit has been passed
```

Full command reference: `expenses help`.

Exit codes are `0` success, `1` the ledger rejected the operation (for example an
amount of zero), `2` the command line was wrong (for example an unknown option),
so a shell script can tell the two apart.

## Architecture

```
src/main/kotlin/ie/setu/expenses
├── domain            Model.kt, Errors.kt, ExpenseBook.kt
├── persistence       ExpenseRepository.kt, TsvExpenseRepository.kt
├── cli               Commands.kt, CommandParser.kt, Formatter.kt, Application.kt
└── Main.kt
```

* **domain** holds the only code allowed to compute a total or decide whether an
  expense is valid. `ExpenseBook` is the aggregate; it knows nothing about the
  terminal or the file format.
* **persistence** is one interface plus a text-file implementation. The whole
  ledger is loaded and saved as a `LedgerSnapshot`, which is enough for a
  single-user tool and keeps the storage code small.
* **cli** parses arguments into a `Command` (`CommandParser`), renders results
  (`Formatter`) and maps failures onto exit codes (`Application`). Nothing in the
  CLI writes a file, and nothing in the domain prints.

Three data structures do real work rather than decorate the code:

| Structure | Where | Why it is there |
| --- | --- | --- |
| `TreeMap<YearMonth, List<Expense>>` | `ExpenseBook.byMonth` | Month-range listing and the monthly report need a contiguous, ordered key range; `subMap` gives it without scanning the ledger, and the ordered iteration also makes "six months including the empty ones" trivial. |
| `HashMap<String, MutableSet<Long>>` | `ExpenseBook.byToken` | An inverted index over note words behind `--search`. Query costs the size of the smallest posting list instead of the number of expenses, and the index is maintained on add and delete. |
| `EnumMap<Category, Long>` | totals and budgets | The category set is closed, so an array-backed map gives constant lookup, no risk of a misspelt key, and a stable report order. |

Money is a `Long` of minor units wrapped in a `Money` object that owns parsing
and formatting. `Double` was rejected because sums of `0.1` must not drift;
`BigDecimal` was rejected because nothing here needs scale or rounding rules.

The ledger file is line-oriented, starts with a `#expenses-v1` header, escapes
tabs and newlines inside a note, and is written to a temporary file and then
moved into place so an interrupted write cannot destroy the previous ledger.

## Results

| Item | Result |
| --- | --- |
| `./gradlew check` | green from a clean clone |
| Tests | 115, all passing (domain, persistence, parser, application) |
| Line coverage | 97.6% (497/509), gate at 80% |
| Branch coverage | 89.1% (238/267) |
| Static analysis | ktlint 1.3.1, no unresolved findings |

Reports are generated by the build, not stored: `build/reports/tests/test`,
`build/reports/jacoco/test/html`, `build/reports/ktlint`.

### Suppression

`Main.kt` is excluded from coverage in `build.gradle.kts`. It contains the
`main` function and the environment lookup for the ledger path — code that either
runs the application or exits, with no branch that a test could meaningfully
assert. Everything it delegates to (`Application`, `ExpenseBook`,
`TsvExpenseRepository`) is covered. No ktlint rule is disabled anywhere in the
project; `.editorconfig` only sets the official code style and a 120-column
limit.

## Version control

`main` is protected in spirit and in practice: every branch below was merged
through a pull request with a `--no-ff` merge, so the history shows the review
points rather than a single upload.

| Branch | Pull request | What it added |
| --- | --- | --- |
| `feature/domain-model` | #1 | `Category`, `Money`, `Expense`, typed errors, `ExpenseBook` |
| `feature/persistence-layer` | #2 | repository interface, TSV storage, atomic write |
| `feature/command-line` | #3 | command model, parser, formatter, application, entry point |
| `feature/tests-and-analysis` | #4 | JUnit 5 suite, JaCoCo report and gate, ktlint |
| `feature/docs-and-release` | #5 | README, project record, report |
| `fix/clean-clone-newline` | #6 | A missing final newline in the build script, found by cloning the tag and running `check` |
| `docs/repository-url` | #7 | The placeholder repository URL replaced with the published one before the tag was pushed |

`docs/branching-model.md` states the rules; `PROJECT_RECORD.md` records the
decisions week by week, including the ones that were later reversed.

## Reflection

The toolchain changed three things about the way the work was done.

*Writing the test first was cheaper than not.* Because the parser is a pure
function from `List<String>` to `Command`, a failing case is a two-line test
rather than a manual run of the program with a wrong argument. Most of the thirty
parser tests were written before the parser handled the case, and every one of
them would have been a silent bug otherwise: a repeated `--amount` that quietly
took the last value, an option at the end of the line with no value.

*The coverage gate made me delete code.* Chasing the last few uncovered lines
showed that a `--format csv` path and a second repository implementation existed
only to be tested. Removing them raised coverage and reduced the surface. The
number was a prompt, not a target.

*ktlint was the cheapest review I had.* It caught unused imports, inconsistent
wrapping and a `const val` that could not be constant before any of it reached a
reviewer. Configured once in `.editorconfig`, it costs nothing per commit and
means the pull request discussions are about design rather than spacing.

The part that did not pay off immediately was the pinned JDK toolchain: it made
the first build slower and requires JDK 21 on the machine. It was kept because
"works on my laptop" is exactly the failure the brief is designed to catch, and
the wrapper plus the toolchain pin is what turns a clean clone into a build.

## References

* Gradle user guide — wrapper, version catalogs, JaCoCo and `check` wiring.
* JUnit 5 user guide — `@TempDir`, `assertThrows`, nested test naming.
* ktlint documentation — `ktlint_official` code style and `.editorconfig`.
* Kotlin standard library documentation — `TreeMap`, `EnumMap`, `YearMonth`.
* `git help merge` for `--no-ff` and annotated tags.

Third-party libraries used: Kotlin standard library, JUnit Jupiter (test only).
No application code was copied from tutorials; the structure follows the module
examples but every class here was written for this repository.
