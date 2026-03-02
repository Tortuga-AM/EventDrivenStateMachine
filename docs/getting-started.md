# Getting Started

This guide walks you through building a simple finite state machine with the Java library.

---

## Prerequisites

- Java 17 or later
- Maven 3.6+ (or any build tool that can consume a JAR)

---

## Step 1 — Model your states

Think about the distinct **situations** your system can be in. For a motor controller:

```
IDLE → RUN → STOP → IDLE
```

---

## Step 2 — Create the `StateMachine` and add states

```java
import com.tortuga.statemachine.*;

StateMachine fsm = new StateMachine();

State stIdle = fsm.addState("IDLE");
State stRun  = fsm.addState("RUN");
State stStop = fsm.addState("STOP");
```

The first state added becomes the default initial state.

---

## Step 3 — Add lifecycle callbacks (optional)

Each state supports three callbacks:

| Hook      | When it fires                             |
|-----------|-------------------------------------------|
| `onEnter` | Once, when the machine enters the state   |
| `onExit`  | Once, when the machine leaves the state   |
| `onRun`   | Every `execute()` cycle while active      |

```java
State stIdle = fsm.addState("IDLE",
        () -> System.out.println("Entered IDLE"),   // onEnter
        () -> System.out.println("Leaving IDLE"),   // onExit
        null);                                       // onRun — not needed
```

You can annotate your handler methods with `@OnEnter`, `@OnExit`, and `@OnRun`
to make the intent obvious:

```java
@OnEnter("IDLE")
void onEnterIdle() {
    System.out.println("Entered IDLE");
}
```

---

## Step 4 — Define transitions

Transitions connect states and fire when their condition is true.

### Lambda / method reference

```java
stIdle.addTransition(stRun, () -> startButton.isPressed());
```

### `AtomicBoolean` flag

```java
AtomicBoolean inStart = new AtomicBoolean(false);
stIdle.addTransition(stRun, inStart);
```

### Timeout

```java
stStop.addTransition(stIdle, 1000L); // after 1000 ms
```

---

## Step 5 — Add actions (optional)

Actions drive `AtomicBoolean` output variables using IEC-style qualifiers.
See [`action-types.md`](action-types.md) for a full reference.

```java
import java.util.concurrent.atomic.AtomicBoolean;
import com.tortuga.statemachine.Action;

AtomicBoolean motorOutput = new AtomicBoolean(false);

stRun .addAction(Action.Type.S, motorOutput); // SET — motor on when RUN starts
stStop.addAction(Action.Type.R, motorOutput); // RESET — motor off when STOP starts
```

---

## Step 6 — Start and drive the machine

```java
fsm.setInitialState(stIdle); // optional if stIdle was added first
fsm.start();

// Main loop
while (running) {
    inStart.set(readStartButton());
    inStop .set(readStopButton());
    fsm.execute();
    Thread.sleep(10);
}
```

`execute()` returns `true` whenever a state transition occurs, which is useful for logging:

```java
if (fsm.execute()) {
    System.out.println("Now in: " + fsm.getActiveStateName());
}
```

---

## Step 7 — Annotate for documentation (optional)

Use the provided annotations to make your state handler methods self-documenting:

```java
import com.tortuga.statemachine.annotation.*;

@StateDefinition(name = "RUN", description = "Motor running at full speed")
private State stRun;

@OnEnter("RUN")
private void onEnterRun() { ... }

@OnExit("RUN")
private void onExitRun() { ... }

@OnRun("RUN")
private void whileRunning() { ... }
```

---

## Complete Example

See [`StartStopMotorExample.java`](../examples/java/StartStopMotorExample.java) for the full, runnable version of this tutorial.
