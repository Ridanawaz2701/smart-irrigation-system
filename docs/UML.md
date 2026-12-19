# UML class diagram

Mermaid diagram. It shows in GitHub automatically, and in VS Code with the
"Markdown Preview Mermaid Support" extension (recommended in `.vscode/extensions.json`).
For your report you can also paste the code at https://mermaid.live and export a PNG.

```mermaid
classDiagram
    direction LR

    class TelemetryRecord {
        <<record, immutable>>
        +String zoneId
        +int moisture
        +int temperature
        +long timestampMillis
    }
    class EventLog {
        <<immutable>>
        -List~String~ entries
        +getEntries() List~String~
        +size() int
    }
    class ZoneState {
        <<ADT, thread-safe>>
        -String zoneId
        -int moisture
        -int totalLiters
        -List~Integer~ history
        +applyReading(TelemetryRecord)
        +addWater(int)
        +getHistory() List~Integer~
        -checkRep() boolean
    }
    class WaterTank {
        <<ADT, thread-safe>>
        -int capacity
        -int level
        -ReentrantLock lock
        +tryDraw(int) boolean
        +getLevel() int
        -checkRep() boolean
    }
    class ActionLog {
        <<thread-safe>>
        +record(String)
        +snapshot() EventLog
    }

    class Ast {
        <<holder of AST types>>
    }
    class Condition { <<interface>> }
    class Comparison { Field field; Op op; int value }
    class And { Condition left; Condition right }
    class Or { Condition left; Condition right }
    class Action { <<interface>> }
    class Irrigate { int liters }
    class Alert { String message }
    class Rule { Condition condition; Action action; int line }

    class PolicyLoader {
        +parse(String) ParseResult$
    }
    class AstBuilder {
        <<ANTLR visitor>>
    }
    class ParseResult {
        <<record>>
        +List~Rule~ rules
        +List~String~ errors
    }

    class RuleEvaluator {
        +evaluate(Condition, TelemetryRecord) boolean$
    }
    class PolicyEngine {
        +process(TelemetryRecord)
    }
    class SensorSimulator {
        +next(int) TelemetryRecord
    }
    class ZoneAgentWorker {
        <<Runnable, one per zone>>
        +run()
    }

    class EngineListener {
        <<interface>>
        +readingReceived(TelemetryRecord)
        +ruleFired(Rule, TelemetryRecord, Outcome)
    }
    class FarmSession {
        <<ADT, thread-safe>>
        -List~FarmEvent~ events
        +start()
        +stop()
        +snapshot() FarmSnapshot
        -checkRep() boolean
    }
    class FarmSnapshot {
        <<record, immutable>>
    }
    class FarmEvent {
        <<record, immutable>>
    }
    class DashboardServer {
        +start()
        +close()
    }

    Condition <|.. Comparison
    Condition <|.. And
    Condition <|.. Or
    Action <|.. Irrigate
    Action <|.. Alert
    And o-- Condition
    Or o-- Condition
    Rule o-- Condition
    Rule o-- Action

    PolicyLoader ..> AstBuilder : uses
    PolicyLoader ..> ParseResult : returns
    ParseResult o-- Rule
    AstBuilder ..> Rule : builds

    ZoneAgentWorker --> SensorSimulator
    ZoneAgentWorker --> PolicyEngine
    ZoneAgentWorker --> ZoneState
    SensorSimulator ..> TelemetryRecord : creates
    PolicyEngine --> Rule
    PolicyEngine --> ZoneState
    PolicyEngine --> WaterTank : shared
    PolicyEngine --> ActionLog : shared
    PolicyEngine ..> RuleEvaluator : uses
    ActionLog ..> EventLog : snapshot
    PolicyEngine --> EngineListener : reports to
    FarmSession ..> EngineListener : implements (inner class)
    FarmSession o-- ZoneAgentWorker : one thread each
    FarmSession o-- WaterTank
    FarmSession o-- FarmEvent
    FarmSession ..> FarmSnapshot : creates
    DashboardServer --> FarmSession : current run
    DashboardServer ..> PolicyLoader : uses
    DashboardServer ..> RuleEvaluator : uses
```

## Command hierarchy

`Ast.Action` is the command hierarchy: `Irrigate` and `Alert` implement it. Adding a new command
(for example `STOP`) means adding one grammar alternative, one record implementing `Action`,
one `visit...` method in `AstBuilder`, and one branch in `PolicyEngine.execute`.

## Agent structure

One `ZoneAgentWorker` (thread) per zone. Each worker owns its `ZoneState`, `SensorSimulator`
and `PolicyEngine`. All workers share one `WaterTank` and one `ActionLog`.

## Sequence of one reading

```mermaid
sequenceDiagram
    participant W as ZoneAgentWorker
    participant S as SensorSimulator
    participant E as PolicyEngine
    participant R as RuleEvaluator
    participant T as WaterTank
    participant Z as ZoneState
    participant L as ActionLog
    W->>S: next(currentMoisture)
    S-->>W: TelemetryRecord
    W->>E: process(reading)
    E->>Z: applyReading(reading)
    loop for each rule
        E->>R: evaluate(rule.condition, reading)
        R-->>E: true / false
        alt true and action is IRRIGATE
            E->>T: tryDraw(liters)
            T-->>E: true / false
            E->>Z: addWater(liters) (only if true)
            E->>L: record(message)
        end
    end
```
