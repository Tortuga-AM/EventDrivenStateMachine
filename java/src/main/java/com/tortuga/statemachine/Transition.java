package com.tortuga.statemachine;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * A directed edge in the finite state machine that connects a source state to a
 * destination state, and fires when its trigger condition becomes {@code true}.
 *
 * <p>Three kinds of trigger are supported:
 * <ol>
 *   <li><b>Condition callback</b> — a {@link BooleanSupplier} (or lambda) evaluated
 *       on every {@link StateMachine#execute()} cycle.</li>
 *   <li><b>Boolean flag</b> — an {@link AtomicBoolean} read on every cycle.</li>
 *   <li><b>Timeout</b> — fires once the owning state has been active for at least
 *       {@code timeoutMs} milliseconds.</li>
 * </ol>
 */
public class Transition {

    private final State outState;
    private final BooleanSupplier conditionCallback;
    private final AtomicBoolean conditionFlag;
    private final long timeoutMs;

    /**
     * Creates a transition triggered by a {@link BooleanSupplier} condition.
     *
     * @param outState  the destination state
     * @param condition evaluated each cycle; fires when it returns {@code true}
     */
    public Transition(State outState, BooleanSupplier condition) {
        this.outState = outState;
        this.conditionCallback = condition;
        this.conditionFlag = null;
        this.timeoutMs = 0;
    }

    /**
     * Creates a transition triggered by an {@link AtomicBoolean} flag.
     *
     * @param outState the destination state
     * @param flag     fires when the flag is {@code true}
     */
    public Transition(State outState, AtomicBoolean flag) {
        this.outState = outState;
        this.conditionCallback = null;
        this.conditionFlag = flag;
        this.timeoutMs = 0;
    }

    /**
     * Creates a transition triggered by a state timeout.
     *
     * @param outState  the destination state
     * @param timeoutMs fires once the owning state has been active for this many milliseconds
     */
    public Transition(State outState, long timeoutMs) {
        this.outState = outState;
        this.conditionCallback = null;
        this.conditionFlag = null;
        this.timeoutMs = timeoutMs;
    }

    // -----------------------------------------------------------------------
    // Accessors
    // -----------------------------------------------------------------------

    /** @return the destination state */
    public State getOutputState() {
        return outState;
    }

    // -----------------------------------------------------------------------
    // Evaluation
    // -----------------------------------------------------------------------

    /**
     * Evaluates whether this transition should fire.
     *
     * @param enterTime the {@link System#currentTimeMillis()} timestamp when the
     *                  current state was entered (used for timeout evaluation)
     * @return {@code true} if the transition condition is satisfied
     */
    public boolean trigger(long enterTime) {
        if (conditionCallback != null) {
            return conditionCallback.getAsBoolean();
        }
        if (conditionFlag != null) {
            return conditionFlag.get();
        }
        if (timeoutMs > 0) {
            return (System.currentTimeMillis() - enterTime) >= timeoutMs;
        }
        return false;
    }
}
