# EventDrivenStateMachine — Java Port

A lightweight, event-driven **finite state machine (FSM)** library for Java, ported from the [AgileStateMachine](https://github.com/cotestatnt/AgileStateMachine) Arduino C++ library.

---

## Features

- **States** with optional `onEnter`, `onExit`, and `onRun` lifecycle callbacks
- **Transitions** triggered by:
  - A `BooleanSupplier` lambda / method reference
  - An `AtomicBoolean` flag (direct signal mapping)
  - A timeout duration (milliseconds)
- **IEC-style Actions** that drive `AtomicBoolean` output variables:  
  `N`, `S`, `R`, `L`, `D`, `RE`, `FE`
- **Minimum and maximum residence times** per state
- **Java annotations** (`@OnEnter`, `@OnExit`, `@OnRun`, `@StateDefinition`) for self-documenting state handler methods
- Zero external runtime dependencies; built with plain Java 17

---

## Quick Start

### 1. Build

```bash
cd java/
mvn package
```

### 2. Add to your project

Copy the compiled JAR from `java/target/event-driven-state-machine-1.0.0.jar`, or add the source files directly to your project.

### 3. Write your first state machine

```java
import com.tortuga.statemachine.*;
import java.util.concurrent.atomic.AtomicBoolean;

StateMachine fsm = new StateMachine();

State idle    = fsm.addState("IDLE",    () -> System.out.println("Entering IDLE"));
State running = fsm.addState("RUNNING", () -> System.out.println("Entering RUNNING"));

AtomicBoolean startSignal = new AtomicBoolean(false);
idle.addTransition(running, startSignal);
running.addTransition(idle, 5000L);   // auto-return after 5 s

fsm.setInitialState(idle);
fsm.start();

// Drive the FSM:
while (true) {
    startSignal.set(readHardwareInput());
    fsm.execute();
    Thread.sleep(10);
}
```

---

## Directory Structure

```
java/
├── pom.xml
└── src/
    ├── main/java/com/tortuga/statemachine/
    │   ├── StateMachine.java
    │   ├── State.java
    │   ├── Transition.java
    │   ├── Action.java
    │   └── annotation/
    │       ├── OnEnter.java
    │       ├── OnExit.java
    │       ├── OnRun.java
    │       └── StateDefinition.java
    └── test/java/com/tortuga/statemachine/
        └── StateMachineTest.java

examples/java/
├── BlinkyExample.java
├── StartStopMotorExample.java
└── TrafficLightExample.java

docs/
├── README.md          ← this file
├── getting-started.md
├── api-reference.md
├── action-types.md
└── improvements.md
```

---

## Examples

| Example | Description |
|---------|-------------|
| [BlinkyExample](../examples/java/BlinkyExample.java) | Four-speed LED blinker; button advances speed, timeout resets |
| [StartStopMotorExample](../examples/java/StartStopMotorExample.java) | Motor with start/stop signals and minimum run time |
| [TrafficLightExample](../examples/java/TrafficLightExample.java) | Pedestrian crossing light with IEC actions |

See [`getting-started.md`](getting-started.md) for a guided walkthrough.

---

## Running the Examples

Each example is a standalone `main` class. Compile against the library JAR:

```bash
# Build the library
cd java && mvn package && cd ..

JAR=java/target/event-driven-state-machine-1.0.0.jar

# Compile an example
javac -cp $JAR examples/java/BlinkyExample.java -d /tmp/examples

# Run it
java -cp $JAR:/tmp/examples examples.BlinkyExample
```

---

## License

Released into the public domain. See [`LICENSE`](../LICENSE).
