# Requirements mapping: course concept -> where it is in the project -> why

Use this as the "reasoning of concept mapping" part of your documentation.

## Phase 1: Core design and verification

| # | Concept | Where | Reasoning |
|---|---|---|---|
| 1 | UML diagrams and architectural specs | `docs/UML.md` | Class diagram (entities, agents, command hierarchy) and a sequence diagram for one reading. |
| 2 | Defensive contracts (pre/postconditions) | Javadoc of every public method, e.g. `WaterTank.tryDraw`, `ZoneState.addWater`, `RuleEvaluator.evaluate` | Each method states `@param`, `@return`, `@throws`, **Precondition** (what the caller must guarantee) and **Postcondition** (what the method guarantees). Postconditions are declarative ("the level decreased by exactly liters"), not step-by-step. Preconditions are checked with exceptions, so bad input is rejected instead of corrupting state. |
| 3 | Equivalence partitioning and test-first | Every test class starts with a **Testing strategy** comment listing partitions and boundaries (e.g. moisture: -1, 0, 50, 100, 101). See `TelemetryRecordTest`, `WaterTankTest`, `PolicyLoaderTest`. | Partitions give few but meaningful tests; boundary values (0, 100, "exactly equal to the tank level") are where bugs hide. |
| 4 | Immutability and defensive copying | `TelemetryRecord` (record), `EventLog` (copies in and out), `ParseResult` (`List.copyOf`), all `Ast` records, `PolicyEngine` (`List.copyOf(rules)`) | Immutable objects can be shared between threads with no locks and cannot be corrupted. Where a mutable `List` is involved (`EventLog`), the constructor stores a copy and the getter returns a copy. `TelemetryRecordTest.allFieldsAreFinal` checks it by reflection; `EventLogTest` checks the copying. |
| 5 | Recursive search / routing | `RuleEvaluator.evaluate` | A condition is a tree, so evaluating it is recursive. Base case: a `Comparison` leaf. Recursive case: `And` / `Or` call `evaluate` on their children. Termination proof is in the Javadoc (the tree gets strictly shallower at each call; depth is a natural number). `RuleEvaluatorTest.veryDeepTreeStillTerminates` tests a depth-500 tree. |
| - | Bug fix sprint | `docs/BUG_LOG.md`, `BugReproductionTest` | Two bugs reproduced, localized with runtime assertions, fixed. |

## Phase 2: Data abstraction and parsing

| # | Concept | Where | Reasoning |
|---|---|---|---|
| 6 | ADTs with Abstraction Function and Rep Invariant | `ZoneState`, `WaterTank` (and shorter versions in `TelemetryRecord`, `EventLog`, `ActionLog`) | Class Javadoc states **AF** (what the concrete fields *mean*) and **RI** (what must always be true about them). Clients only use the operations, never the fields, so the representation could change without breaking them. |
| 7 | `checkRep()` | private `checkRep()` in `ZoneState`, `WaterTank`, `EventLog` | `assert checkRep();` is the first and last statement of every public method. It throws `AssertionError` with the broken part of the RI. Assertions are on in tests (Maven) and `Main` switches them on at start-up, so you can see them work. |
| 8 | Prevention of representation exposure | `ZoneState.getHistory()` returns a copy; `EventLog` copies both ways; `ActionLog.snapshot()` returns an immutable `EventLog`. | Whitebox tests try to corrupt the object from outside: `ZoneStateTest.noRepExposureThroughGetHistory`, `EventLogTest.changingReturnedListDoesNotChangeLog`. If a reference to the internal list leaked, those tests would fail. |
| 9 | ANTLR grammar (.g4) | `src/main/antlr4/irrigation/parser/Policy.g4` | Defines the policy language: rules `IF condition THEN command;`, AND/OR with precedence (AND first), parentheses, comparison operators, IRRIGATE and ALERT. A catch-all lexer rule makes unknown characters into syntax errors. |
| 10 | AST construction and parse-tree traversal | `AstBuilder` (visitor), `Ast` (the node types) | ANTLR gives a parse tree (every grammar rule is a node). `AstBuilder` walks it with the **Visitor pattern**; each `visitXxx` method turns one parse-tree node into one clean AST object. |
| 11 | Error handling and recovery | `CollectingErrorListener`, `AstBuilder.hasSyntaxError`, `PolicyLoader` | Syntax errors are collected as messages (not printed, not thrown). A statement that contains a repaired error is skipped, valid statements are kept, and `PolicyLoader.parse` never throws for bad text. `rules/broken.rules` and `PolicyLoaderTest` demonstrate it. |

## Phase 3: Concurrency and integration

| # | Concept | Where | Reasoning |
|---|---|---|---|
| 12 | Shared-memory / message-passing model | Shared memory: `WaterTank` and `ActionLog` are shared by all `ZoneAgentWorker` threads. | We chose shared memory because the zones really compete for one resource (the tank). Message passing (a `BlockingQueue` between a sensor thread and a worker) would be a natural extension. |
| 13 | Thread safety and race-condition proofs | `WaterTank` (lock), `ActionLog`/`ZoneState` (`synchronized`), `docs/THREAD_SAFETY.md` | Check-then-act is done in one critical section; written proof by invariant and induction; the race without the lock is reproduced in `BugReproductionTest`. |
| 14 | DSL execution engine (code as data) | `PolicyEngine` | The rules are objects (the AST). The engine interprets them at run time against each live reading. Edit `rules/farm.rules` and behaviour changes without touching Java. |
| + | Live dashboard (user interface) | `ui/FarmSession`, `ui/DashboardServer`, `engine/EngineListener` | `FarmSession` is an ADT (AF, RI, `checkRep()`) for one run. The engine reports to an `EngineListener` (observer pattern), so it does not depend on the UI. Web threads only receive immutable `FarmSnapshot` copies. |
| 15 | Team Git flow and peer code reviews | `docs/GIT_WORKFLOW.md` | Feature branches, atomic commits, pull requests with review comments. The pull requests and reviews are on GitHub. |

## Rubric checklist

| Criterion | Evidence |
|---|---|
| Idea submission and brainstorming (10%) | Your own: domain choice + `README.md` idea description. |
| Architectural specs and immutability (15%) | Javadoc contracts, `TelemetryRecord`, `EventLog`, defensive-copy tests |
| Testing, assertions, bug localization (10%) | Test classes with strategies, `checkRep()` assertions, `BUG_LOG.md` |
| ADT design and invariants (15%) | AF/RI in `ZoneState` and `WaterTank`, `checkRep()` in every public method |
| Grammar, ANTLR, AST (10%) | `Policy.g4`, `AstBuilder`, `PolicyLoaderTest`, `broken.rules` demo |
| Concurrency, Git, teamwork (10%) | `THREAD_SAFETY.md`, concurrent tests, your GitHub PR history |
| Documentation (10%) | This folder |
| Demo and viva (10%) | The dashboard (`mvn compile exec:java -Pui`), `docs/EXPLAIN_SIMPLY.md` |
