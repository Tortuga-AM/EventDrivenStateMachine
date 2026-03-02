# Action Types

Actions are IEC 61131-3 inspired output qualifiers that drive an `AtomicBoolean`
variable while a state is active. They are declared on a state and executed
automatically on every `StateMachine.execute()` cycle.

---

## Summary Table

| Type | Name | Effect on target | Duration param |
|:----:|------|-----------------|:--------------:|
| **N**  | Non-stored     | `true` while state is active; `false` on exit | No |
| **S**  | Set (Stored)   | Latches to `true`; **not cleared on exit** | No |
| **R**  | Reset          | Latches to `false`; **not cleared on exit** | No |
| **L**  | Time-Limited   | `true` from entry until `delay` ms elapses; `false` after | Yes |
| **D**  | Time-Delayed   | `false` until `delay` ms elapses; then `true` until exit | Yes |
| **RE** | Rising-Edge    | `true` for exactly **one cycle** on state entry | No |
| **FE** | Falling-Edge   | `true` for exactly **one cycle** on state exit (*) | No |

> (*) Since the state is no longer active after a falling-edge fires, the caller is responsible for clearing the target variable.

---

## Detailed Descriptions

### N — Non-Stored

The target variable mirrors the state's active status.

```
State active:  ▁▁▁████████████▁▁▁
Target (N):    ▁▁▁████████████▁▁▁
```

```java
state.addAction(Action.Type.N, outputFlag);
```

**Use case:** Drive an output (motor, LED, valve) exactly as long as the state is running.

---

### S — Set (Stored)

Sets the target to `true` on the first execute cycle. The value is **not cleared** when the state exits, so it persists until a Reset action or external code clears it.

```
State active:  ▁▁▁▁████▁▁▁▁
Target (S):    ▁▁▁▁█████████  ← latched high
```

```java
state.addAction(Action.Type.S, motorOutput);
```

**Use case:** Latch an output on (e.g., start a conveyor) and rely on a downstream Reset action to turn it off.

---

### R — Reset

Sets the target to `false` on every cycle the state is active. Complementary to Set.

```java
stopState.addAction(Action.Type.R, motorOutput);
```

**Use case:** Unconditionally turn an output off when entering a stop/idle state.

---

### L — Time-Limited

The target is `true` from state entry until `delayMs` milliseconds have elapsed, then drops to `false`. The target is also cleared on state exit.

```
State active:  ▁▁████████████▁▁
Target (L):    ▁▁████▁▁▁▁▁▁▁▁▁▁   (delay = 2 units)
```

```java
state.addAction(Action.Type.L, pulseOutput, 500L); // high for 500 ms
```

**Use case:** Generate a fixed-duration pulse at state entry (e.g., energise a solenoid for 500 ms).

---

### D — Time-Delayed

The target is `false` from state entry. After `delayMs` milliseconds it becomes `true` and stays `true` until state exit.

```
State active:  ▁▁████████████▁▁
Target (D):    ▁▁▁▁▁▁████████▁▁   (delay = 2 units)
```

```java
state.addAction(Action.Type.D, delayedOutput, 2000L); // rises after 2 s
```

**Use case:** Activate an output after a stabilisation delay (e.g., wait for a sensor to settle).

---

### RE — Rising-Edge

The target is `true` for **exactly one** `execute()` cycle immediately after the state is entered, then immediately drops to `false`.

```
State active:  ▁▁████████████▁▁
Target (RE):   ▁▁█▁▁▁▁▁▁▁▁▁▁▁▁   (one cycle)
```

```java
state.addAction(Action.Type.RE, triggerPulse);
```

**Use case:** Send a one-shot trigger (e.g., reset a counter) when entering a state.

---

### FE — Falling-Edge

The target is set to `true` **once** when the state is **exited**. Because the state is no longer active, the caller must clear the variable manually.

```
State active:  ▁▁████████████▁▁
Target (FE):   ▁▁▁▁▁▁▁▁▁▁▁▁▁█▁   (one cycle on exit)
```

```java
state.addAction(Action.Type.FE, exitFlag);
// Later, clear it:
exitFlag.set(false);
```

**Use case:** Trigger a downstream process (e.g., log an event) exactly when a state finishes.

---

## Combining Actions

Multiple actions can be added to the same state:

```java
AtomicBoolean motorOutput = new AtomicBoolean(false);
AtomicBoolean statusLed   = new AtomicBoolean(false);

runState.addAction(Action.Type.S, motorOutput);       // latch motor on
runState.addAction(Action.Type.N, statusLed);         // status LED on while running
runState.addAction(Action.Type.D, warningLed, 4000L); // warning after 4 s
```
