# Project Record

Kept in the repository and updated as the work happened, not after it. Each
week records decisions and their reasons, what was done, and the state of the
toolchain.

## Week 2 — repository and branching model

- Domain assigned: **expense tracker with categories and monthly totals**.
  Chosen over the reading list because the domain has a natural aggregate
  (spend per category per month) that a reviewer can check by hand.
- Decision: `main` is protected and every change arrives through a pull
  request. Reason: the brief judges the history, so the workflow has to be the
  default way of working rather than something added at the end.
- Decision: no direct pushes to `main`, including the initial scaffold.
  Reason: keeps the rule honest and gives the reviewer a first pull request to
  read.
- Toolchain state: repository created, `docs/branching-model.md` written,
  `.gitignore` covers `build/`, `.gradle/` and local `*.tsv` data files.

## Week 3 — build baseline

- Decision: Gradle with the **wrapper committed** and all versions pinned in
  `gradle/libs.versions.toml`. Reason: `./gradlew build` must succeed from a
  clean clone on a laboratory machine, which rules out anything installed on
  one person's laptop.
- Decision: Kotlin JVM toolchain pinned to **Java 21**. Reason: the laboratory
  image has JDK 21; pinning the toolchain makes a different default JDK on a
  marker's machine irrelevant.
- Verified: `./gradlew --version` and `./gradlew build` from a fresh clone in a
  temporary directory.
- Toolchain state: wrapper 8.10.2, Kotlin 2.0.21, JUnit 5.11.3.

## Week 4 — domain model, CLI and persistence

- Decision: money is stored as **integer minor units** (`Long`, pence), not
  `Double` and not `BigDecimal`. Reason: `0.1 + 0.2` must not become
  `0.30000000000000004` in a total, and integer sums are exactly reproducible in
  tests. A `Money` object owns parsing and formatting so the rest of the code
  never sees the raw integer.
- Decision: the ledger keeps a `TreeMap<YearMonth, MutableList<Expense>>` month
  index and an inverted `Map<String, Set<Long>>` token index over note words.
  Reason: the two queries the tool actually answers are "everything in this
  month range" and "which expenses mention this word"; both are linear scans
  without the indexes, and both are used by the CLI rather than added for show.
- Decision: persistence is a line-oriented TSV file with a version header,
  written to a temporary file and then moved into place. Reason: an interrupted
  write must not destroy the ledger, and a plain-text file can be inspected by a
  marker without the tool.
- Verified: `add`, `list`, `report monthly`, `report categories` on a scratch
  ledger; file re-read after restart.

## Week 5 — tests, coverage and static analysis

- Decision: JUnit 5 through the Gradle `test` task, with JaCoCo producing the
  HTML/XML report as part of `check`. Reason: the brief asks for a coverage
  report generated *as a build task*, not a screenshot.
- Decision: a coverage floor of 80% line coverage enforced by
  `jacocoTestCoverageVerification`, wired into `check`. Reason: without a floor
  the report is decoration; the floor makes a regression fail the build.
- Decision: ktlint as the static analysis step, run by `ktlintCheck` inside
  `check`. Reason: it needs no configuration beyond `.editorconfig`, so every
  finding is a real style or correctness issue rather than a tuned rule set.
- Suppression: `Main.kt` is excluded from the coverage counters. It holds the
  entry point and the ledger-path lookup — code that either runs the application
  or exits, with no branch a test could assert. The justification is repeated in
  `README.md` and in the report.
- Verified: `./gradlew clean check` green; coverage 97.6% lines, 89.1% branches;
  115 tests passing; no ktlint findings.

## Week 6 — documentation and release

- Decision: README carries purpose, build, run, architecture, results and a
  reflection, in that order, because those are the five things the brief lists.
- Decision: the report is written in Markdown in `docs/report.md` and exported to
  PDF, so the submitted PDF and the repository cannot drift apart.
- Release: annotated tag `v1.0.0` on the commit whose `./gradlew check` and
  `./gradlew installDist` both succeeded.
- Toolchain state: clean clone → `./gradlew check` → green; `installDist`
  produces a runnable distribution; tag pushed.
