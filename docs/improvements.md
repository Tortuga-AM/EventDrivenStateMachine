# Improvements Roadmap

This document lists improvements that could be made to the Java port of
EventDrivenStateMachine, ranging from near-term quality-of-life enhancements to
longer-term architectural ideas.

---

## 1. Annotation-Driven Configuration

**Current state:** Annotations (`@OnEnter`, `@OnExit`, `@OnRun`, `@StateDefinition`)
exist for documentation but require manual wiring.

**Improvement:** Add a reflection-based `StateMachineBuilder` that scans a class
for annotated methods and fields, and auto-wires states and callbacks:

```java
@StateDefinition(name = "IDLE")
private State stIdle;

@OnEnter("IDLE")
private void onEnterIdle() { ... }

// Automatic wiring:
StateMachine fsm = StateMachineBuilder.fromAnnotations(this);
```

---

## 2. Builder / Fluent API

**Current state:** States and transitions are configured via procedural calls.

**Improvement:** Provide a fluent `StateMachineBuilder` for a more declarative style:

```java
StateMachine fsm = StateMachine.builder()
    .state("IDLE")
        .onEnter(() -> log("idle"))
        .transitionTo("RUN").when(startSignal)
    .state("RUN")
        .minTime(5000)
        .action(Action.Type.S, motorOutput)
        .transitionTo("STOP").when(stopSignal)
    .state("STOP")
        .action(Action.Type.R, motorOutput)
        .transitionTo("IDLE").afterMs(1000)
    .initialState("IDLE")
    .build();
```

---

## 3. Thread Safety

**Current state:** `StateMachine.execute()` is not thread-safe. Concurrent calls
from multiple threads will cause race conditions.

**Improvement:** Add a `SynchronizedStateMachine` decorator (or an option flag)
that wraps `execute()`, `setCurrentState()`, etc. with `synchronized` blocks or
a `ReentrantLock`.

---

## 4. Event Queue

**Current state:** Conditions are polled synchronously on every `execute()` call.

**Improvement:** Add an event-posting mechanism. External threads post typed events
to a `BlockingQueue`; `execute()` drains the queue and evaluates transitions based
on pending events. This is more robust in multi-threaded or UI-event-driven
environments:

```java
fsm.postEvent(new StartEvent());
```

---

## 5. Hierarchical States (HSM)

**Current state:** Flat state machine — each state is at the same level.

**Improvement:** Add support for nested/composite states (UML statecharts).
A parent state's transitions act as defaults for all child states, reducing
duplication for shared exit conditions (e.g., global "EMERGENCY STOP").

---

## 6. History States

**Improvement:** Allow a state to remember which sub-state was active when it was
last exited, and resume from there on re-entry (shallow or deep history).

---

## 7. State Machine Serialization / Export

**Improvement:** Provide a `StateMachineExporter` that can emit a machine's topology
as:
- **PlantUML** source (`@startuml … @enduml`)
- **DOT / Graphviz** format for visual diagrams
- **JSON** for runtime inspection / debugging tools

---

## 8. Timeout as a First-Class Transition Event

**Current state:** Timeout transitions rely on `System.currentTimeMillis()` polled
inside `Transition.trigger()`.

**Improvement:** Allow injection of a `Clock` interface so that:
- Unit tests can use a fake clock to control time precisely.
- Scheduled timeouts can be driven by a `ScheduledExecutorService` for better
  accuracy in long-running applications.

---

## 9. Metrics and Observability

**Improvement:** Add an optional `StateMachineListener` interface:

```java
public interface StateMachineListener {
    void onTransition(State from, State to);
    void onEnter(State state);
    void onExit(State state);
}
```

This enables logging, metrics (state dwell times, transition counts), and
debugging without coupling the core library to any specific framework.

---

## 10. Generics for State Data

**Improvement:** Allow each state to carry typed contextual data:

```java
State<MotorData> runState = new State<>("RUN", new MotorData());
MotorData data = fsm.getCurrentState().getData();
```

This eliminates the need for external shared variables and makes states more
self-contained.

---

## 11. Jakarta EE / Spring Integration

**Improvement:** Provide optional integration modules:
- `@StateMachineComponent` Spring annotation for declaring FSMs as beans
- Spring Boot auto-configuration for common patterns
- CDI-compatible lifecycle for Jakarta EE environments

---

## 12. Persistent State

**Improvement:** Allow the current state (and action internal timers) to be
serialized and restored across JVM restarts — useful for long-running industrial
processes.

---

## 13. Conditional Action Execution

**Current state:** Actions run unconditionally while the state is active.

**Improvement:** Allow a guard condition on actions:

```java
state.addAction(Action.Type.N, output, () -> sensor.isReady());
```

---

## 14. Richer `Action.Type` Set

**Improvement:** Consider adding:
- **P** (Pulse) — sets target `true` for exactly one cycle regardless of the
  configured delay, replacing `RE` with a more general form.
- **T** (Toggle) — flips the target value every `delay` ms.

---

## 15. Improved Test Infrastructure

**Current state:** Tests use `Thread.sleep()` for time-based assertions, which is
fragile on slow CI machines.

**Improvement:** Inject a `Clock` interface (see improvement #8) into the core
classes and replace all `Thread.sleep()` usages in tests with a controllable
`FakeClock` that advances time deterministically.
