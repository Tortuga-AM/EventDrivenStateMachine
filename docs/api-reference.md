# API Reference

Full reference for the EventDrivenStateMachine Java library.

---

## `StateMachine`

The central orchestrator. Owns a list of states and drives execution.

### Constructors

```java
new StateMachine()
```

### State registration

| Method | Description |
|--------|-------------|
| `State addState(State state)` | Registers a pre-built state |
| `State addState(String name)` | Creates and registers a name-only state |
| `State addState(String name, Runnable onEnter)` | With on-enter callback |
| `State addState(String name, Runnable onEnter, Runnable onExit, Runnable onRun)` | With all callbacks |
| `State addState(String name, long minTimeMs, Runnable onEnter, Runnable onExit, Runnable onRun)` | With minimum residence time |
| `State addState(String name, long minTimeMs, long maxTimeMs, Runnable onEnter, Runnable onExit, Runnable onRun)` | Full constructor |

The **first** state added becomes the default initial state.

### Lifecycle

| Method | Description |
|--------|-------------|
| `void start()` | Starts the machine; invokes the initial state's `onEnter` callback |
| `void stop()` | Pauses execution; `execute()` becomes a no-op |
| `boolean execute()` | Drives one cycle; returns `true` on state change |

### State control

| Method | Description |
|--------|-------------|
| `void setInitialState(State state)` | Overrides the default initial state (call before `start()`) |
| `void setCurrentState(State state)` | Forces an immediate transition (callbacks invoked) |
| `void setCurrentState(State state, boolean callOnEnter, boolean callOnExit)` | Forced transition with callback control |

### Queries

| Method | Returns |
|--------|---------|
| `State getCurrentState()` | Currently active state |
| `String getActiveStateName()` | Name of the currently active state |
| `boolean isCurrentState(State state)` | `true` if the given state is active |
| `int getStatesNumber()` | Number of registered states |
| `List<State> getStates()` | Unmodifiable view of all states |
| `boolean isStarted()` | `true` after `start()`, `false` after `stop()` |

---

## `State`

Represents a node in the state machine graph.

### Constructors

```java
new State(String name)
new State(String name, Runnable onEnter)
new State(String name, Runnable onEnter, Runnable onExit, Runnable onRun)
new State(String name, long minTimeMs, Runnable onEnter, Runnable onExit, Runnable onRun)
new State(String name, long minTimeMs, long maxTimeMs, Runnable onEnter, Runnable onExit, Runnable onRun)
```

### Transition registration

| Method | Trigger type |
|--------|-------------|
| `Transition addTransition(State out, BooleanSupplier condition)` | Lambda / method reference |
| `Transition addTransition(State out, AtomicBoolean flag)` | Boolean flag |
| `Transition addTransition(State out, long timeoutMs)` | Elapsed time |
| `Transition addTransition(Transition t)` | Pre-built transition |

### Action registration

| Method | Description |
|--------|-------------|
| `Action addAction(Action.Type type, AtomicBoolean target)` | Timed types default to 0 ms delay |
| `Action addAction(Action.Type type, AtomicBoolean target, long delayMs)` | With explicit delay |
| `Action addAction(Action action)` | Pre-built action |

### Time management

| Method | Description |
|--------|-------------|
| `void setMinTime(long ms)` | Minimum residence time before transitions are evaluated |
| `void setMaxTime(long ms)` | Maximum residence time; `isTimeout()` triggers after this |
| `void resetEnterTime()` | Resets the entry clock (extends effective timeout) |
| `long getEnterTime()` | Entry timestamp in ms (from `System.currentTimeMillis()`) |
| `boolean isTimeout()` | `true` once `maxTimeMs` has elapsed |

### Accessors

| Method | Returns |
|--------|---------|
| `String getName()` | State name |
| `int getIndex()` | Zero-based registration index |
| `long getMinTime()` | Minimum time in ms |
| `long getMaxTime()` | Maximum time in ms |
| `List<Transition> getTransitions()` | Unmodifiable transition list |
| `List<Action> getActions()` | Unmodifiable action list |

---

## `Transition`

A directed edge from one state to another.

### Constructors

```java
new Transition(State outState, BooleanSupplier condition)
new Transition(State outState, AtomicBoolean flag)
new Transition(State outState, long timeoutMs)
```

### Methods

| Method | Description |
|--------|-------------|
| `boolean trigger(long enterTime)` | Returns `true` if the transition should fire |
| `State getOutputState()` | Destination state |

---

## `Action`

An IEC-style action that drives an `AtomicBoolean` output variable.

### Constructors

```java
new Action(State state, Action.Type type, AtomicBoolean target)
new Action(State state, Action.Type type, AtomicBoolean target, long delayMs)
```

### `Action.Type` enum

See [`action-types.md`](action-types.md) for full details.

| Constant | Meaning |
|----------|---------|
| `N`  | Non-stored: `true` while state active |
| `S`  | Set: latch `true` (not cleared on exit) |
| `R`  | Reset: latch `false` (not cleared on exit) |
| `L`  | Time-Limited: `true` for `delay` ms, then `false` |
| `D`  | Time-Delayed: `false` until `delay` ms, then `true` |
| `RE` | Rising-Edge: `true` for one cycle on entry |
| `FE` | Falling-Edge: `true` for one cycle on exit |

### Methods

| Method | Description |
|--------|-------------|
| `void execute()` | Runs one action cycle (called by the state machine) |
| `void clear()` | Clears the action on state exit (called by the state machine) |
| `Action.Type getType()` | Returns the action qualifier |
| `AtomicBoolean getTarget()` | Returns the target variable |
| `long getDelay()` | Returns the configured delay |

---

## Annotations (`com.tortuga.statemachine.annotation`)

| Annotation | Target | Description |
|------------|--------|-------------|
| `@OnEnter(value)` | Method | Documents a method as an on-enter handler |
| `@OnExit(value)` | Method | Documents a method as an on-exit handler |
| `@OnRun(value)` | Method | Documents a method as an on-run handler |
| `@StateDefinition(name, description)` | Field / Class | Documents a field or class as a state definition |

All annotations have `RetentionPolicy.RUNTIME` and can be read reflectively.
