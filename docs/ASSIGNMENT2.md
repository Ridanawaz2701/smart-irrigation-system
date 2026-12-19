# Assignment 2: rules in our little language

**Course:** SE314 Software Construction  **Task:** code at least 10 rules in the selected project's little language.
**Project:** Smart Irrigation Agent (Smart Agriculture)  **Rules file:** `rules/assignment2.rules` (**12 rules**)

## 1. Our little language in one page

| Component (from the assignment) | In our project |
|---|---|
| Kind of DSL | **External DSL**: its own syntax, lexer, parser and interpreter (not built inside Java) |
| Syntax and grammar | `src/main/antlr4/irrigation/parser/Policy.g4` (ANTLR) |
| Representation (AST / data types) | `Ast.java`: `Rule`, `Comparison`, `And`, `Or`, `Irrigate`, `Alert` (immutable records) |
| Semantics and evaluation | `RuleEvaluator` (recursive condition evaluation) and `PolicyEngine` (executes actions on live readings) |

Shape of a rule:

```
IF <condition> THEN <action>;

condition : moisture|temperature  (< | > | <= | >= | ==)  number
          | condition AND condition        (binds tighter than OR)
          | condition OR condition
          | ( condition )
action    : IRRIGATE <liters>   |   ALERT "<message>"
```

Comments start with `#`.

## 2. The 12 rules

| # | Rule | Meaning | Language features shown |
|---|---|---|---|
| R1 | `IF moisture < 20 THEN IRRIGATE 30;` | Critically dry: give 30 L | simple comparison `<` |
| R2 | `IF moisture >= 20 AND moisture < 30 THEN IRRIGATE 20;` | Dry band: 20 L | `AND`, `>=`, `<` (a range) |
| R3 | `IF moisture >= 30 AND moisture < 40 THEN IRRIGATE 10;` | Slightly dry band: 10 L | range |
| R4 | `IF temperature > 40 AND moisture < 50 THEN IRRIGATE 10;` | Hot day and soil not wet: 10 L | two different fields, `>` |
| R5 | `IF temperature >= 44 AND moisture <= 45 THEN IRRIGATE 15;` | Heat wave: 15 L | `>=` and `<=` |
| R6 | `IF moisture <= 15 AND temperature > 35 THEN IRRIGATE 25;` | Very dry and warm: 25 L | field order reversed |
| R7 | `IF moisture == 0 THEN ALERT "...";` | Soil bone dry or sensor fault | `==`, `ALERT` |
| R8 | `IF temperature >= 46 THEN ALERT "Heat warning ...";` | Heat warning | `ALERT` on temperature |
| R9 | `IF temperature > 45 OR moisture < 10 THEN ALERT "Emergency ...";` | Emergency if either is true | `OR` |
| R10 | `IF (temperature > 40 OR moisture < 25) AND moisture < 60 THEN ALERT "Zone needs attention";` | Hot or dry, but only if not already wet | **parentheses**: OR inside AND |
| R11 | `IF moisture > 85 THEN ALERT "Soil very wet ...";` | No irrigation needed | `>` |
| R12 | `IF temperature < 25 AND moisture > 70 THEN ALERT "Cool and wet ...";` | Watering can wait | `AND` with `<` and `>` |

Design notes:

* **R1 to R3 are mutually exclusive bands** (below 20, 20 to 29, 30 to 39), so the same dryness never triggers two
  band rules. This is tested (`irrigationBandsDoNotOverlap`).
* R4 to R6 are *extra* weather rules. They can fire together with a band rule on purpose (a hot, dry zone needs more water).
* The water tank is shared and limited (100 L in `Main`), so late IRRIGATE actions may be `SKIPPED (tank too low)`.
  That is intended behaviour, not a bug.
* All five operators, both fields, AND, OR, parentheses and both actions are used at least once.

## 3. How to run and verify

```bash
mvn compile exec:java -Dexec.args="rules/assignment2.rules"     # run the 12 rules on live (simulated) readings
mvn -Dtest=Assignment2RulesTest test                           # prove each rule works
```

`Assignment2RulesTest` checks that the file has at least 10 rules, parses with zero errors, uses every language
feature, and that **each rule fires on a matching reading and does not fire just outside its boundary**
(for example R4 fires at temperature 41 but not at 40).

In VS Code you can also use *Run and Debug > Run Assignment 2 (12 rules)*.

## 4. Benefits and trade-offs, seen in this project

**Benefits we got**

* *Readability:* `IF moisture < 20 THEN IRRIGATE 30;` can be read by a farmer who does not know Java.
* *Faster domain changes:* editing a line in the rules file changes behaviour with no recompiling.
  Twelve rules are 12 short lines; the same logic in Java would need if-statements, loops and boilerplate.
* *Fewer boilerplate errors:* syntax mistakes are reported with line numbers and the other rules still run.

**Trade-offs we met**

* *Upfront cost:* grammar, AST classes, visitor, evaluator and tests had to be written before the first rule worked.
* *Learning curve:* users must learn the notation (for example that AND binds tighter than OR).
* *Language creep risk:* every new idea (rain forecast, time of day, REFILL command) tempts us to extend the grammar.
  We kept it small on purpose.

**Was building a little language justified?** Yes: the problem is *repeated domain rules that change often*,
which is exactly when a declarative notation shines. For a one-off calculation, plain Java would have been better.
