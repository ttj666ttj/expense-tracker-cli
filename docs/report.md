# A command-line expense tracker delivered through a professional toolchain

**Software Development Tools — Assignment 1 (individual)**
NUIST–SETU Joint Programme, 2026–2027

| | |
| --- | --- |
| Student | Tao Tangjia (陶唐佳) |
| Student number | 202583930018 |
| Module | Software Development Tools (NUIST–SETU Joint Programme) |
| Domain assigned | Expense tracker with categories and monthly totals |
| Repository | https://github.com/ttj666ttj/expense-tracker-cli |
| Release assessed | tag `v1.0.0` — https://github.com/ttj666ttj/expense-tracker-cli/releases/tag/v1.0.0 |
| Report source | `docs/report.md` (this document), exported to PDF |
| Branching model | `docs/branching-model.md` |
| Project record | `PROJECT_RECORD.md` |

## 1. What was built

`expenses` is a command-line tool that records spending against a fixed set of
categories and reports it by month and by category. It performs five jobs:

- **Record** an expense with an amount, a category, a date and a free-text note,
  validating each field before it reaches the ledger.
- **List** expenses with optional filters: a month, a month range, a category, a
  word in the note, or a result limit.
- **Delete** an expense by identifier.
- **Report** monthly totals across a range of months, or a ranked breakdown of
  one month.
- **Budget** a category and compare a month's spend against that limit, warning
  at the moment an expense takes a category over.

The application persists to a single text file, is operated entirely from a
terminal, and has no runtime dependency beyond the Kotlin standard library.

The scope is deliberately small because the brief asks for the toolchain to be
the centre of the work. The parts that are not small are the parts a marker can
check cheaply: validation, error messages, exit codes, the file format and the
tests.

## 2. Design

### 2.1 Layers

```
src/main/kotlin/ie/setu/expenses
├── domain        Model.kt, Errors.kt, ExpenseBook.kt
├── persistence   ExpenseRepository.kt, TsvExpenseRepository.kt
├── cli           Commands.kt, CommandParser.kt, Formatter.kt, Application.kt
└── Main.kt
```

Three rules keep the layers apart, and each one earned its place by being broken
first:

1. **Only the domain computes a total.** Reports are methods on `ExpenseBook`;
   the CLI never sums a column. An earlier version summed the visible rows in the
   list formatter, which silently disagreed with the monthly report once a result
   limit was applied.
2. **Only the CLI prints.** The domain throws typed errors and returns data. That
   is what makes the whole ledger testable without capturing standard output.
3. **Only `Main.kt` reads the environment.** The ledger path is injected, so
   every test and the demonstration run against a scratch file.

### 2.2 Data structures, and why each one is there

The brief asks for at least two non-trivial structures used for a real purpose.
Three are used, and each answers a question the tool actually asks.

| Structure | Where | The query it serves | Why not a plain list |
| --- | --- | --- | --- |
| `TreeMap<YearMonth, MutableList<Expense>>` | `ExpenseBook.byMonth` | "everything between March and June", "the last six months" | A sorted map gives a contiguous key range through `subMap` and ordered iteration, so a month range costs the rows returned rather than every row stored. Generating months with no expenses is a side effect of the ordering. |
| `HashMap<String, MutableSet<Long>>` | `ExpenseBook.byToken` | `--search coffee` | An inverted index costs the size of the smallest posting list instead of scanning every note. The index is updated on add and delete, and a test asserts that a deleted expense disappears from search. |
| `EnumMap<Category, Long>` | totals and budgets | "spend per category" | The key set is closed, so an array-backed map gives constant lookup, cannot hold a misspelt category, and iterates in a stable order that the report relies on. |

Money is a `Long` of minor units, wrapped in a `Money` object that owns parsing
and formatting. `Double` was rejected because totals must not drift
(`0.1 + 0.2`); `BigDecimal` was rejected because nothing here needs scale or
rounding rules, and it invites a mismatch between `equals` and "same amount".

### 2.3 Validation and errors

Validation lives in the aggregate, not the parser: `ExpenseBook.add` rejects a
non-positive amount, an amount above a stated ceiling, a date before 2000 or more
than a year ahead, a blank note and a note over 120 characters. Parser-level
failures are separate: a malformed amount, an unknown category, a bad date, an
unknown option, a repeated option, an option with no value.

The distinction is visible to the caller as an exit code:

| Code | Meaning | Example |
| --- | --- | --- |
| `0` | success | `add`, `list`, `report` |
| `1` | the ledger rejected the operation | `add --amount 0` |
| `2` | the command line was wrong | `add --amount 12,50` |

Keeping them apart means a shell script can tell "you typed it wrong" from "the
rule says no", which a single non-zero code cannot express.

### 2.4 Persistence

The ledger is tab-separated text with a `#expenses-v1` header, one record per
line, and tabs, newlines and backslashes escaped inside a note so a record cannot
wrap. It is written to a temporary file in the same directory and then moved over
the ledger, so a process killed mid-save leaves the previous file intact; both
properties are tested.

Text was chosen over SQLite because the file must be readable by a marker with no
tooling, and over JSON because a correct JSON parser is a dependency that buys
nothing at this size. The header is not decoration: it is how a later format
change will be detected rather than silently misread.

## 3. Toolchain decisions

| Decision | Alternative rejected | Reason |
| --- | --- | --- |
| Gradle with the **wrapper committed** | Maven; a locally installed Gradle | `./gradlew build` has to work from a clean clone on a laboratory machine. A locally installed build tool is precisely the thing that does not travel. |
| All versions in `gradle/libs.versions.toml` | Versions inline in the build file | One place to change, and the diff of a version bump is one line rather than five. |
| JVM toolchain pinned to **Java 21** | Compiling with whatever JDK is default | A different default JDK on the marker's machine is a build that fails for a reason unrelated to the code. |
| JUnit 5 through the Gradle `test` task | A hand-rolled main-method harness | The brief requires the tests to be run by the build, and JUnit's `@TempDir` and `assertThrows` remove boilerplate from the storage and error tests. |
| JaCoCo report **and** a coverage gate in `check` | Report only | A report nobody enforces is decoration. The gate at 80% line coverage fails a regression instead of documenting it. |
| ktlint with the official code style | A tuned detekt rule set | One `.editorconfig`, no rule tuning, and every finding is a real style or consistency issue rather than a preference. Cost per commit is zero once configured. |
| `--no-ff` merges of short-lived branches | Rebasing onto `main` | The reviewer can see each change as a unit with its review comment, which is what the brief asks the history to show. |
| Annotated tag `v1.0.0` | A lightweight tag | The tag carries the scope of the release and the fact that `check` and `installDist` were green on that commit. |

## 4. Testing and static analysis

### 4.1 Strategy

Tests are grouped by the layer they exercise, and each group has a different
reason to exist:

| Suite | Tests | What it protects |
| --- | --- | --- |
| `MoneyTest` | 15 | Parsing and formatting, including the cases that must be rejected (`12.345`, `12.`, text) and a round trip. |
| `ExpenseBookTest` | 23 | Validation rules, identifier allocation, deletion, the search index, filters and ordering. |
| `ExpenseBookReportingTest` | 12 | Month ranges with gaps, reversed ranges, category totals that must report zero, top-N ranking, budgets and spend. |
| `TsvExpenseRepositoryTest` | 16 | Round trip, escaping, atomic replace, directory creation, and every malformed-record message with its line number. |
| `CommandParserTest` | 32 | Every valid form, and every rejection: unknown option, repeated option, missing value, missing required option, bad amount, date, month, limit, top. |
| `ApplicationTest` | 17 | Exit codes, the exact lines printed, the over-budget warning, and the help and version output. |
| **Total** | **115** | |

Run by the build:

```console
$ ./gradlew check
> Task :test
> Task :jacocoTestCoverageVerification
> Task :jacocoTestReport
> Task :ktlintMainSourceSetCheck
> Task :ktlintTestSourceSetCheck
BUILD SUCCESSFUL
```

### 4.2 Results

| Measure | Result |
| --- | --- |
| Tests | 115 passing, 0 failures, 0 skipped |
| Line coverage | 497 of 509 lines — **97.6%** |
| Branch coverage | 238 of 267 branches — **89.1%** |
| Instruction coverage | 4,325 of 4,524 — **95.6%** |
| Coverage gate | 80% line minimum, enforced by `check` |
| Static analysis | ktlint 1.3.1, no unresolved findings |

The uncovered lines are concentrated in the storage error paths that need a
filesystem failure to reach, and in `Main.kt`, which is excluded.

### 4.3 What the tests actually caught

Three defects were found by tests rather than by running the program:

- **A reversed month range crashed the report.** `report monthly --from 2026-12
  --to 2026-01` asked `TreeMap.subMap` for an inverted range. The parser now
  rejects it and the ledger returns an empty series.
- **Months with no expenses disappeared.** Totals were built by grouping what
  existed, so a quiet month was absent rather than zero and the bar chart lied by
  omission. The fix walks the month range instead of the data.
- **A deleted expense stayed searchable.** The token index was written on add and
  never cleaned on delete. The test that deletes an expense and searches for its
  word is now the regression guard.

A fourth defect was found by the toolchain rather than by a test. Cloning the tag
into a temporary directory and running `check` there failed on a missing final
newline in `build.gradle.kts` — the file had been edited after the last
`ktlintFormat`, so the working copy was dirty in a way the local build did not
show. The fix is pull request #6, and the lesson is that `./gradlew check` on the
machine that made the change is not the same evidence as `check` on a clone.

### 4.4 Suppression

`Main.kt` is excluded from the coverage counters in `build.gradle.kts`. It holds
the `main` function and the environment lookup for the ledger path: code that
either runs the application or exits, with no branch a test can meaningfully
assert. Everything it delegates to is covered. No ktlint rule is disabled
anywhere in the project; `.editorconfig` sets the official code style and a
120-column limit and nothing else.

## 5. Process and version control

The repository applies GitHub Flow with seven short-lived branches, each merged
through a pull request with a `--no-ff` merge so the branch stays visible as a
unit:

| Branch | Pull request | Contents |
| --- | --- | --- |
| `feature/domain-model` | #1 | Value types, typed errors, the repository port, the ledger aggregate |
| `feature/persistence-layer` | #2 | The text-file repository with an atomic replace |
| `feature/command-line` | #3 | Command model, parser, formatter, application, entry point |
| `feature/tests-and-analysis` | #4 | The test suite, the coverage report and gate, ktlint |
| `feature/docs-and-release` | #5 | README, report, project record, release tag |
| `fix/clean-clone-newline` | #6 | A missing final newline in the build script, found by cloning the tag |
| `docs/repository-url` | #7 | The placeholder repository URL replaced with the published one |

The commit history is meant to be read: commits are single-purpose and their
bodies explain the reason, not the mechanics. `PROJECT_RECORD.md` was written
week by week and records the decisions that were later reversed — the summing in
the formatter and the grouping-based monthly totals above are both in it, with
the reason they were wrong. A record written at the end would not have contained
them.

Each pull request states what changed, which deliverable it serves, and how it was
verified. On an individual assignment the review is a self-review against the
brief, and the merge message says so rather than implying a second reader.

## 6. Release

`v1.0.0` is an annotated tag on the commit for which `./gradlew clean check` and
`./gradlew installDist` both succeeded and from which the demonstration was run:

```console
$ ./gradlew clean check installDist
BUILD SUCCESSFUL
$ git tag -n1 v1.0.0
v1.0.0   1.0.0: ledger, reports, budgets, tests, coverage gate and analysis
```

The submitted tag, the submitted repository and this report all refer to the same
commit; the pipeline result quoted above is the result on that commit, not on a
later state of `main`.

**Items submitted for this assignment**

| Submitted item | Value |
| --- | --- |
| PDF report | `CA1_TaoTangjia_202583930018.pdf` (this document) |
| GitHub repository | https://github.com/ttj666ttj/expense-tracker-cli |
| Final tag (Release) | `v1.0.0` — https://github.com/ttj666ttj/expense-tracker-cli/releases/tag/v1.0.0 |

## 7. Reflection: what the toolchain changed

**The tests changed the design, not just the confidence.** Because the parser is
a pure function from `List<String>` to a `Command`, a rejected argument is a
two-line test instead of a manual run. Writing those tests first is why the parser
distinguishes a repeated option from an unknown one and reports the offending
text: those cases were cheap to specify and would have been invisible otherwise.

**The coverage gate made me delete code.** Chasing the last lines showed a
`--format csv` path and a second repository implementation that existed only to be
tested. Removing them raised coverage and shrank the surface. The number was a
prompt, not a target, and treating it as a target is how a project ends up with
tests that execute code without asserting anything.

**ktlint was the cheapest review available.** It found unused imports,
inconsistent wrapping and a `const val` that could not be constant before a
human read the diff. Once it is in `check`, the cost per commit is zero and pull
request discussion moves to design.

**The pinned toolchain was the change that felt worst and mattered most.** It made
the first build slower and it requires JDK 21 on the machine. It was kept because
"works on my laptop" is exactly the failure the brief is designed to catch, and
the wrapper plus the toolchain pin is what turns a clean clone into a build.

What I would do differently: write the storage tests before the storage code. The
escape rules for tabs and newlines were designed, then tested, and the first
version of the unescape routine passed the round-trip test while failing on a note
ending in a backslash — a case a test written first would have named.

## 8. References and academic integrity

Documentation consulted: the Gradle user guide (wrapper, version catalogs,
JaCoCo and `check` wiring); the JUnit 5 user guide (`@TempDir`, `assertThrows`);
the ktlint documentation (`ktlint_official`, `.editorconfig`); the Kotlin standard
library documentation for `TreeMap`, `EnumMap` and `YearMonth`; `git help merge`
for `--no-ff` and annotated tags.

Libraries used: the Kotlin standard library, and JUnit Jupiter for tests only. No
application code was copied from any source. The structure follows the examples
used in the laboratory sessions, but every class in this repository was written
for this assignment, and the commit history records it being written.
