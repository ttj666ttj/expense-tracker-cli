# Demonstration script (10 minutes)

Run from the repository root on a laboratory machine with JDK 21. The point is to
show the toolchain working, not to show finished output, so the build starts from
a clean state and a scratch ledger.

## 0. Clean state (30 s)

```bash
git status                     # clean working tree at tag v1.0.0
git log --oneline --graph -12  # the history: five branches, five merges
./gradlew clean
```

## 1. The build reproduces (2 min)

```bash
./gradlew build
```

Call out: the wrapper version, `gradle/libs.versions.toml` as the single source of
versions, and the toolchain pin to Java 21 that makes a different default JDK
irrelevant. Open `build/reports/tests/test/index.html` — 115 tests, 0 failures.

## 2. The tests and the coverage gate (2 min)

```bash
./gradlew test
./gradlew jacocoTestReport
```

Open `build/reports/jacoco/test/html/index.html`: 97.6% lines, 89.1% branches.
Then show that the gate is real:

```bash
./gradlew jacocoTestCoverageVerification
```

Explain the 80% floor and that `check` depends on it, so a merge that drops
coverage fails.

## 3. Static analysis (1 min)

```bash
./gradlew ktlintCheck
```

Then introduce a deliberate violation — an unused import in
`src/main/kotlin/ie/setu/expenses/domain/Model.kt` — and re-run:

```bash
./gradlew ktlintCheck     # FAILED, names file and line
./gradlew ktlintFormat    # fixes it
```

This is the evidence that analysis is configured rather than installed.

## 4. The application (3 min)

Use a scratch ledger so nothing on the machine is touched:

```bash
export EXPENSES_LEDGER=/tmp/demo.tsv     # Windows: $env:EXPENSES_LEDGER="C:\Temp\demo.tsv"
./gradlew installDist
./build/install/expenses/bin/expenses add --amount 4.60 --category food --date 2026-12-03 --note "canteen lunch"
./build/install/expenses/bin/expenses add --amount 420.00 --category housing --date 2026-12-01 --note "december rent"
./build/install/expenses/bin/expenses list --month 2026-12
./build/install/expenses/bin/expenses report monthly --from 2026-09 --to 2026-12
./build/install/expenses/bin/expenses report categories --month 2026-12 --top 3
```

Then the failure paths, showing the exit codes:

```bash
./build/install/expenses/bin/expenses add --amount 12,50 --category food; echo $?   # 2, usage
./build/install/expenses/bin/expenses add --amount 0 --category food; echo $?       # 1, rejected
./build/install/expenses/bin/expenses delete --id 99; echo $?                       # 1, unknown id
```

Finally `cat /tmp/demo.tsv` to show the format: a version header, one record per
line, escaped notes.

## 5. Questions (1 min 30 s)

Expect: why text and not SQLite; why `TreeMap` and not a sorted list; what the
coverage exclusion is and why; what happens if the process is killed during a
save; what would change for a second currency.
