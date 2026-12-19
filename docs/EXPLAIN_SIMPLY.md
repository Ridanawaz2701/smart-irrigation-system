# The project explained simply

## The story

A farm has 3 fields (zones). Each field has a sensor that says how wet the soil is and how hot it is.
There is one water tank for the whole farm. The farmer writes rules like
`IF moisture < 30 THEN IRRIGATE 20;` ("if the soil is drier than 30%, give 20 liters").
Our program reads the rules, then watches all 3 fields at the same time and follows the rules.

## The flow, in 8 steps

1. `Main` reads `rules/farm.rules` (plain text).
2. `PolicyLoader` sends the text to the ANTLR **lexer** (splits text into words/tokens like `IF`, `moisture`, `<`, `30`).
3. The ANTLR **parser** checks the words follow the grammar `Policy.g4` and builds a **parse tree**.
4. `AstBuilder` (a **visitor**) turns the parse tree into our own clean objects: the **AST**
   (`Rule`, `And`, `Or`, `Comparison`, `Irrigate`, `Alert`). If a rule is broken, it is skipped and an error
   message is saved. The program does not crash.
5. `Main` creates one `ZoneState` per zone, one shared `WaterTank`, one shared `ActionLog`, and starts one
   **thread** (`ZoneAgentWorker`) per zone.
6. Each worker loop: get a fake sensor reading (`SensorSimulator`) -> `PolicyEngine.process(reading)`.
7. `PolicyEngine` checks each rule with `RuleEvaluator.evaluate` (**recursive**: AND/OR check their children).
   If true, it executes the action: IRRIGATE takes water from the tank (`tryDraw`), then waters the zone.
8. When all threads finish, `Main` prints a summary and checks that water taken from the tank equals water
   received by the zones.

The dashboard does steps 5 to 8 in `FarmSession` instead of `Main`. The browser asks the Java program five times a
second "what does the farm look like now?" and draws the answer.

## Key ideas in one sentence each

* **Immutable**: an object that can never change after creation (`TelemetryRecord`). Safe to share.
* **Defensive copy**: when a class holds a list, give out/accept a *copy* so outsiders cannot change the inside.
* **Precondition / postcondition**: "you must give me X" / "I promise Y afterwards".
* **ADT**: a type defined by what you can *do* with it, not how it is stored (`WaterTank`).
* **Abstraction function (AF)**: how the private fields map to the real-world meaning.
* **Representation invariant (RI)**: what must always be true about the private fields (`0 <= level <= capacity`).
* **checkRep()**: a method that tests the RI. Called with `assert` at the start and end of public methods.
* **Rep exposure**: leaking a reference to a private mutable object so outsiders can break the RI.
* **Grammar**: rules that describe which texts are valid programs in our language.
* **AST**: the program as a tree of objects, so we can *run* it ("code as data").
* **Race condition**: result depends on timing of threads. Prevented here with a **lock**.
* **Recursion**: a method that calls itself on a smaller problem, with a **base case** that stops it.

## Likely viva questions (with short answers)

**Why is `TelemetryRecord` immutable, and how do you know?**
All fields are `private final` (a Java `record`), there are no setters, and its fields are immutable types.
So it can be shared by threads safely. `TelemetryRecordTest.allFieldsAreFinal` checks it.

**What is the abstraction function / rep invariant of `WaterTank`?**
AF: a tank that holds `capacity` liters and now contains `level` liters. RI: `capacity > 0` and `0 <= level <= capacity`.

**Where is `checkRep()` called and why?**
At the start and end of every public method (`assert checkRep();`). If a method breaks the RI, the assertion fails
right there and shows which part broke, which makes bugs easy to localize.

**How do you prevent rep exposure?**
`ZoneState.getHistory()` returns a new copy of the list, `EventLog` copies in the constructor and in the getter.
Tests modify the returned list and check the object is unchanged.

**Show the recursion. What is the base case? Why does it terminate?**
`RuleEvaluator.evaluate`. Base case: a `Comparison` (leaf). Recursive case: `And`/`Or` call `evaluate` on left and
right children. Each call is on a smaller subtree; a finite tree has finite depth, so it must stop.

**How does your parser handle errors?**
The ANTLR error listener collects messages instead of printing. ANTLR repairs the parse tree; `AstBuilder` skips
statements that contain a repair and keeps the good ones. `PolicyLoader.parse` never throws for bad text.

**Why does AND bind tighter than OR?**
In `Policy.g4` the AND alternative is written before the OR alternative; ANTLR gives earlier alternatives higher
precedence. `PolicyLoaderTest.andBindsTighterThanOr` proves it.

**What is the race condition and how did you fix it?**
Two threads could both check "enough water?" before either took water, driving the level negative. `tryDraw` now
does check and update inside one lock, so they cannot interleave. See `docs/THREAD_SAFETY.md`.

**Could your program deadlock?**
No thread holds one lock while asking for another (tank lock, zone lock and log lock are used one after another,
never nested), so there is no circular wait.

**What is "code as data" here?**
The rules are not Java code; they are text turned into AST objects that the engine interprets at run time.
Changing the rules file changes behaviour without recompiling.

**Why Visitor and not Listener?**
A visitor returns a value from each node, which is what we need to build a tree bottom-up
(each `visit` returns an AST node to its parent).

**Why `synchronized` in some classes and `ReentrantLock` in `WaterTank`?**
Both give mutual exclusion. `ReentrantLock` is the explicit lock and makes the lock/unlock (and the `finally`) visible,
which is nice for the key shared object. `synchronized` is simpler and enough for the others.

**How does the dashboard get its data?**
`PolicyEngine` tells an `EngineListener` about each reading and each rule that fires. `FarmSession` listens and stores
immutable `FarmEvent` objects. `DashboardServer` turns a `FarmSnapshot` into JSON, and the page draws it.

**Why does the engine not call the dashboard directly?**
Then the engine would depend on the UI. With the listener interface (observer pattern) the console program uses the same
engine without any UI.

**Could the dashboard break the farm's state?**
No. The web threads only get immutable copies. `FarmSessionTest.snapshotDoesNotExposeTheRep` checks this.

**What would you add next?**
Message passing (a sensor thread sending readings through a `BlockingQueue`), a `REFILL` command, more fields (rain forecast).
