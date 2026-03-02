package com.tortuga.statemachine;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Represents a qualified action that is executed while a state is active.
 *
 * <p>Actions affect an {@link AtomicBoolean} target variable according to a
 * {@link Type qualifier}. They are executed on every {@link StateMachine#execute()}
 * cycle while the owning state is current, and cleared automatically when the state
 * is exited.
 *
 * <h2>Action types</h2>
 * <table border="1">
 *   <caption>Action qualifier summary</caption>
 *   <tr><th>Type</th><th>Name</th><th>Effect on target</th><th>Duration</th></tr>
 *   <tr><td>N</td><td>Non-stored</td><td>{@code true} while state is active</td><td>No</td></tr>
 *   <tr><td>S</td><td>Set</td><td>Latches {@code true}; not cleared on exit</td><td>No</td></tr>
 *   <tr><td>R</td><td>Reset</td><td>Latches {@code false}; not cleared on exit</td><td>No</td></tr>
 *   <tr><td>L</td><td>Time-Limited</td><td>{@code true} for a fixed duration from entry, then {@code false}</td><td>Yes</td></tr>
 *   <tr><td>D</td><td>Time-Delayed</td><td>{@code false} until delay has elapsed, then {@code true}</td><td>Yes</td></tr>
 *   <tr><td>RE</td><td>Rising-Edge</td><td>{@code true} for one cycle on state entry</td><td>No</td></tr>
 *   <tr><td>FE</td><td>Falling-Edge</td><td>{@code true} for one cycle on state exit (*)</td><td>No</td></tr>
 * </table>
 * <p>(*) Since the state is no longer active after a falling-edge event, the caller
 * is responsible for clearing the target variable.
 */
public class Action {

    /**
     * Qualifier that controls how the action affects its target variable.
     */
    public enum Type {
        /** Non-stored: target is {@code true} as long as the state is active. */
        N,
        /** Set (Stored): latches the target to {@code true}; not cleared on exit. */
        S,
        /** Reset: latches the target to {@code false}; not cleared on exit. */
        R,
        /** Time-Limited: target is {@code true} from state entry until the delay elapses. */
        L,
        /** Time-Delayed: target becomes {@code true} after the delay from state entry. */
        D,
        /** Rising-Edge: target is {@code true} for exactly one cycle when the state is entered. */
        RE,
        /** Falling-Edge: target is set {@code true} once when the state is exited. */
        FE
    }

    private final State state;
    private final Type type;
    private final AtomicBoolean target;
    private final long delay;

    /** Timestamp of the first {@link #execute()} call; {@code -1} means not yet started. */
    private long startTime = -1;
    /** Tracks whether the one-shot edge has already fired. */
    private boolean edge = false;

    /**
     * Creates an action associated with a state.
     *
     * @param state  the owning state
     * @param type   the action qualifier
     * @param target the boolean variable affected by this action
     * @param delay  duration in milliseconds (only relevant for {@link Type#L} and {@link Type#D})
     */
    public Action(State state, Type type, AtomicBoolean target, long delay) {
        this.state = state;
        this.type = type;
        this.target = target;
        this.delay = delay;
    }

    /**
     * Creates an action with zero delay (for non-timed qualifiers).
     *
     * @param state  the owning state
     * @param type   the action qualifier
     * @param target the boolean variable affected by this action
     */
    public Action(State state, Type type, AtomicBoolean target) {
        this(state, type, target, 0);
    }

    // -----------------------------------------------------------------------
    // Accessors
    // -----------------------------------------------------------------------

    /** @return the owning state */
    public State getState() { return state; }

    /** @return the action qualifier */
    public Type getType() { return type; }

    /** @return the delay in milliseconds */
    public long getDelay() { return delay; }

    /** @return the target boolean variable */
    public AtomicBoolean getTarget() { return target; }

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    /**
     * Executes the action logic for one cycle.
     * Called by the owning state on every {@link StateMachine#execute()} tick.
     */
    public void execute() {
        long now = System.currentTimeMillis();
        switch (type) {
            case S:
                target.set(true);
                break;

            case R:
                target.set(false);
                break;

            case N:
                target.set(true);
                break;

            case L:
                // First tick: record start time and set target high
                if (!edge) {
                    target.set(true);
                    startTime = now;
                    edge = true;
                }
                // After the delay, bring target low
                if (edge && startTime >= 0 && (now - startTime) > delay) {
                    target.set(false);
                }
                break;

            case D:
                // First tick: record start time, target stays low
                if (!edge) {
                    startTime = now;
                    edge = true;
                    target.set(false);
                }
                // After the delay, latch target high
                if (edge && startTime >= 0 && (now - startTime) > delay) {
                    target.set(true);
                    startTime = -1; // prevent re-triggering
                }
                break;

            case RE:
                // High on the very first cycle, then immediately low
                target.set(false);
                if (!edge) {
                    edge = true;
                    target.set(true);
                }
                break;

            default:
                break;
        }
    }

    /**
     * Clears the action state when the owning state is exited.
     * Handles the falling-edge special case.
     */
    public void clear() {
        switch (type) {
            case N:
            case L:
            case D:
            case RE:
                target.set(false);
                edge = false;
                startTime = -1;
                break;

            case FE:
                // Falling edge: fire once on exit
                target.set(true);
                break;

            default:
                break;
        }
    }
}
