# Branching Model

The repository follows a trimmed version of **GitHub Flow**: `main` is always
releasable, every unit of work is a short-lived feature branch, and nothing
reaches `main` except through a pull request.

## Branches

| Branch | Lifetime | Purpose |
| --- | --- | --- |
| `main` | permanent | The only branch that is deployed or tagged. Protected: no direct pushes, one approving review, and a green `./gradlew check` before merge. |
| `feature/<topic>` | one task | A single deliverable-sized change, for example `feature/persistence-layer`. Cut from `main`, rebased onto `main` if it lives longer than a day. |
| `fix/<topic>` | one defect | A correction found during review, testing or the demonstration. Same rules as a feature branch. |
| `docs/<topic>` | one document | Report, README and project-record changes that do not touch production code. |

Branches are deleted after the merge, so the branch list is a list of work in
flight rather than a graveyard.

## Commit messages

`<type>: <imperative summary>` with `feat`, `fix`, `test`, `build`, `docs`,
`refactor` or `chore` as the type, for example:

```
feat: reject expense amounts that are zero or negative
```

The body explains *why* the change was made when the reason is not obvious from
the diff. Commits are small enough that each one can be described in a single
sentence; a commit that needs "and" to describe is split.

## Pull requests

Every merge into `main` is a `--no-ff` merge of a pull request, so the history
keeps the branch as a visible unit and the merge commit records the review.
A pull request is opened only when the branch builds and its own tests pass, and
it states:

1. what changed and why,
2. which deliverable in the brief it serves,
3. how it was verified (commands run, output observed).

## Releases

A release is an annotated tag on `main` after the pipeline is green, for example
`v1.0.0`. The tag message summarises the scope of the release, and the tag is the
exact commit that is assessed. No code is committed after a tag except through a
new branch and a new pull request.
