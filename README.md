# Smart Irrigation Agent

**A farm that waters itself by following rules a farmer can read.**

![Java 17](https://img.shields.io/badge/Java-17-0a6a9c)
![Maven](https://img.shields.io/badge/build-Maven-5c7480)
![ANTLR 4.13.2](https://img.shields.io/badge/parser-ANTLR%204.13.2-a83a0c)
![JUnit 5](https://img.shields.io/badge/tests-100%20JUnit%205-2f7132)

Three farm zones share one water tank. Sensors report how wet the soil is and how hot the air is. The farmer writes the
irrigation policy in a small language of our own, and the program follows it:

```
IF moisture < 20 THEN IRRIGATE 30;
IF temperature > 40 AND moisture < 50 THEN IRRIGATE 10;
IF temperature >= 46 THEN ALERT "Heat warning - crops at risk";
```

![The dashboard during a run: zone 2 is being irrigated](docs/images/dashboard-run.png)

| | |
|---|---|
| **Course** | SE-314 Software Construction, semester project |
| **Domain** | Smart Agriculture |
| **Team** | Rida Shah, Nida Shah |
| **Submitted to** | Dr. Sidra Sultana |

**Contents:** [Research paper](#research-paper) | [Screenshots](#screenshots) | [Run it](#run-it) |
[The rule language](#the-rule-language) | [How it works](#how-it-works) | [Course topics](#course-topics-in-the-code) |
[Tests](#tests) | [Project layout](#project-layout) | [References](#references)

---

## Research paper

> Q.-D. Nguyen, C. Roussey, M. Poveda-Villalón, C. de Vaulx and J.-P. Chanet,
> **"Development Experience of a Context-Aware System for Smart Irrigation Using CASO and IRRIG Ontologies,"**
> *Applied Sciences*, vol. 10, no. 5, article 1803, 2020.
> [doi.org/10.3390/app10051803](https://doi.org/10.3390/app10051803) (open access)

**The idea.** The paper turns an irrigation method that farmers apply by hand into a set of rules. A rule engine applies
those rules to sensor measurements and suggests whether to irrigate. The irrigation knowledge is therefore in the
rules, not in the program code. Our project is built around the same idea.

| | In the paper | In this project |
|---|---|---|
| Input | Soil moisture probes and rain gauges | Simulated soil moisture and air temperature |
| Rule language | SWRL, an existing rule language | Our own language, with an ANTLR grammar |
| Rule engine | Drools | Our own `PolicyEngine` and recursive `RuleEvaluator` |
| Knowledge model | Two ontologies, CASO and IRRIG | An abstract syntax tree of immutable Java records |
| Where it was used | Data from a maize plot in France | Three simulated zones |
| Result | A daily suggestion to the farmer | Irrigates or sends an alert at every reading |
| Checked with | 138 test scenarios | 100 JUnit tests |

**What we do differently.** The paper is about modelling irrigation knowledge. We concentrate on software construction:
a language with error recovery, data types with checked invariants, and zones that run in parallel and compete for one
limited tank without a race condition.

**What we leave out.** The paper also uses the growth stage of the crop and the rain. Our thresholds are examples for a
simulation, not agronomic advice.

Two more papers support the design:

* **Agents that follow rules:** Pargo et al. [2] design irrigation with sensors, a central agent and irrigation agents,
  and test the rules in a simulation. We also use agents and a simulation, with one agent thread per zone.
* **A language for the domain:** Groeneveld et al. [3] propose domain-specific languages for farm information systems.
  We apply the same principle to irrigation rules.

---

## Screenshots

### Ready to start
The tank is full. The 12 rules of `assignment2.rules` are loaded and checked.

![Dashboard before a run](docs/images/dashboard-ready.png)

### Run finished
The tank is empty, dry crops wilt, and the status line confirms that no water was lost: the liters that left the tank
equal the liters that reached the zones. The numbers beside the rules count how often each one fired.

![Dashboard after a run](docs/images/dashboard-finished.png)

### Activity
The list can be filtered, for example to alerts or to irrigation that was skipped because the tank was too low.

| Alerts | Skipped irrigation |
|---|---|
| ![Alerts only](docs/images/activity-alerts.png) | ![Skipped irrigation only](docs/images/activity-skipped.png) |

### Mistakes do not stop the program
`broken.rules` has deliberate mistakes. Each one is reported with its line, and the valid rules still run.

![Four mistakes reported in broken.rules](docs/images/error-recovery.png)

### Test a reading
Choose a reading and see the condition tree (AST) of a rule, with the value of every node.

This rule fires at 42 % moisture and 45 °C:

![Condition tree of a rule that fires](docs/images/dashboard-tree.png)

The same rule stays silent at 65 % moisture, because the soil is already wet:

![Condition tree of a rule that does not fire](docs/images/dashboard-tree-false.png)

### On a small screen

<img src="docs/images/phone.png" alt="The dashboard on a phone-sized screen" width="300">

---

## Run it

You need **JDK 17 or newer** and **Maven 3.8 or newer**. The first build needs internet; after that it works offline.

```bash
mvn test                      # build everything and run the 100 tests
mvn compile exec:java -Pui    # open the dashboard at http://localhost:8080
```

Press Ctrl+C in the terminal to stop the dashboard. There is also a console version:

```bash
mvn compile exec:java                                         # rules/farm.rules
mvn compile exec:java "-Dexec.args=rules/assignment2.rules"   # the 12 rules
mvn compile exec:java "-Dexec.args=rules/broken.rules"        # error recovery
```

```
zone2 [moisture=39, temp=47] -> IRRIGATE 10 L done
zone2 [moisture=39, temp=47] -> ALERT: Heat warning - crops at risk
zone1 [moisture=35, temp=46] -> IRRIGATE 15 L SKIPPED (tank too low)
...
Water accounting OK: 100 L left the tank and 100 L reached the zones.
```

The order of the lines can differ between runs, because the zones run at the same time.

<details>
<summary>VS Code says "package irrigation.parser does not exist"</summary>

Maven generates that package from `Policy.g4`. Run `mvn compile` once, then press Ctrl+Shift+P and choose
**Java: Clean Java Language Server Workspace**.
</details>

---

## The rule language

```
IF <condition> THEN <action>;
```

| Part | Allowed |
|---|---|
| Sensor values | `moisture` (0 to 100 %), `temperature` (-30 to 70 °C) |
| Comparisons | `<` `>` `<=` `>=` `==` with a whole number |
| Combining | `AND`, `OR`, parentheses; `AND` binds tighter than `OR` |
| Actions | `IRRIGATE <liters>` (1 to 1000) or `ALERT "<message>"` |
| Comments | everything after `#` |

The grammar is [`Policy.g4`](src/main/antlr4/irrigation/parser/Policy.g4). Our 12 rules are in
[`assignment2.rules`](rules/assignment2.rules) and explained in [`docs/ASSIGNMENT2.md`](docs/ASSIGNMENT2.md).

---

## How it works

```mermaid
flowchart LR
    A[Rules file] -->|ANTLR lexer and parser| B[Parse tree]
    B -->|AstBuilder| C[AST: list of rules]
    C --> E1[Zone 1 thread]
    C --> E2[Zone 2 thread]
    C --> E3[Zone 3 thread]
    E1 & E2 & E3 -->|IRRIGATE| T[(Shared water tank)]
    E1 & E2 & E3 -->|ALERT| L[Action log]
    E1 & E2 & E3 -->|events| S[FarmSession]
    S -->|immutable snapshots| D[Web dashboard]
```

1. `PolicyLoader` parses the text. Rules with mistakes are reported and skipped.
2. Each zone has its own thread, which takes a sensor reading and gives it to its `PolicyEngine`.
3. `RuleEvaluator` walks the condition tree recursively. Every rule that is true runs its action.
4. All zones take water from one `WaterTank`. A lock makes "is there enough?" and "take it" one step, so the tank can
   never go below zero.

The dashboard makes no decisions. It shows what these classes do, using the web server built into the JDK.

---

## Course topics in the code

| Topic | Where |
|---|---|
| Contracts (pre- and postconditions) | Javadoc of the public methods |
| Immutability, defensive copying | `TelemetryRecord`, `EventLog`, `FarmSnapshot`, all `Ast` records |
| ADTs with AF, RI and `checkRep()` | `ZoneState`, `WaterTank`, `FarmSession` |
| Recursion with a termination proof | `RuleEvaluator.evaluate` |
| Grammar, AST, visitor, error recovery | `Policy.g4`, `AstBuilder`, `PolicyLoader` |
| Concurrency and thread safety | `ZoneAgentWorker`, `WaterTank`, [`THREAD_SAFETY.md`](docs/THREAD_SAFETY.md) |
| Code as data | `PolicyEngine` runs the rules as objects |
| Debugging with assertions | [`BUG_LOG.md`](docs/BUG_LOG.md), `BugReproductionTest` |

The full mapping with reasons is in [`docs/REQUIREMENTS_MAPPING.md`](docs/REQUIREMENTS_MAPPING.md).

---

## Tests

![mvn test: 100 tests, no failures, build success](docs/images/tests-passing.png)

The tests use equivalence partitions and boundary values. They also check that callers cannot change an object's inside,
that water is conserved when zones run in parallel, and that the dashboard's web addresses answer correctly.

---

## Project layout

```
rules/                           policy files
src/main/antlr4/.../Policy.g4    grammar of the rule language
src/main/java/irrigation/
    Main.java                    console program
    model/                       readings, zones, tank, logs
    dsl/                         parsing, AST, error recovery
    engine/                      rule evaluation, sensors, zone threads
    ui/                          dashboard server and the run it shows
src/main/resources/web/          dashboard page
src/test/java/                   JUnit tests
docs/                            documentation and screenshots
```

| Document | Content |
|---|---|
| [`UML.md`](docs/UML.md) | Class and sequence diagrams |
| [`REQUIREMENTS_MAPPING.md`](docs/REQUIREMENTS_MAPPING.md) | Every course topic, where it is and why |
| [`THREAD_SAFETY.md`](docs/THREAD_SAFETY.md) | Race-condition argument |
| [`BUG_LOG.md`](docs/BUG_LOG.md) | Bugs reproduced, localized and fixed |
| [`EXPLAIN_SIMPLY.md`](docs/EXPLAIN_SIMPLY.md) | Plain-English walkthrough |
| [`GIT_WORKFLOW.md`](docs/GIT_WORKFLOW.md) | Who added and reviewed each part |

---

## References

1. Q.-D. Nguyen, C. Roussey, M. Poveda-Villalón, C. de Vaulx, J.-P. Chanet, "Development Experience of a Context-Aware
   System for Smart Irrigation Using CASO and IRRIG Ontologies," *Applied Sciences*, 10(5), 1803, 2020.
   [doi:10.3390/app10051803](https://doi.org/10.3390/app10051803)
2. T. A. Pargo, M. Akbarpour Shirazi, D. Fadai, "Smart and Efficient IoT-Based Irrigation System Design: Utilizing a
   Hybrid Agent-Based and System Dynamics Approach," arXiv:2502.18298, 2025.
   [arxiv.org/abs/2502.18298](https://arxiv.org/abs/2502.18298)
3. D. Groeneveld, B. Tekinerdogan, V. Garousi et al., "A domain-specific language framework for farm management
   information systems in precision agriculture," *Precision Agriculture*, 22, 1067-1106, 2021.
   [doi:10.1007/s11119-020-09770-y](https://doi.org/10.1007/s11119-020-09770-y)

Fonts: Barlow and IBM Plex Mono, under the SIL Open Font License (see `src/main/resources/web/fonts`).
