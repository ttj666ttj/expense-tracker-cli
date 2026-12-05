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