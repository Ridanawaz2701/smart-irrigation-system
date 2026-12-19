# Team Git workflow

We built and tested the project on our own computers first. Then we added it to GitHub in four parts, followed by a small bug fix. Each part has its
own branch and pull request, and the teammate who did not open it reviews it before it is merged.

## Who adds and who reviews

| # | Branch | Content | Opened by | Reviewed by |
|---|---|---|---|---|
| 1 | `feature/farm-model` | Readings, logs, zones, shared tank | Rida | Nida |
| 2 | `feature/rule-language` | Grammar, AST, parser, rule engine | Nida | Rida |
| 3 | `feature/farm-simulation` | Sensors, zone threads, `FarmSession` | Rida | Nida |
| 4 | `feature/dashboard` | Web dashboard, README, documents | Nida | Rida |
| 5 | `bugfix/flaky-race-test` | Small fix: test for Bug 1 no longer fails at random | Nida | Rida |

Note: Nida opened pull request 2, but its commits appear under Rida's account.
Every later fix gets its own `bugfix/*` branch and pull request.

## Rules

* Nobody pushes to `main` directly after the first commit.
* Every part builds and passes its tests before its pull request is opened.
* One commit holds one logical change. Prefixes: `feat:`, `fix:`, `test:`, `docs:`, `chore:`.
* The author answers every review comment and pushes fixes to the same branch.
* Each of us commits from her own GitHub account.

## Review checklist

- [ ] I downloaded the branch and `mvn test` passes on my computer
- [ ] Public methods state their precondition and postcondition
- [ ] No internal list or other mutable object is handed out
- [ ] Boundary values are tested
- [ ] Data used by several threads is locked, immutable, or used by one thread only
- [ ] Nothing in the pull request is unrelated to it
