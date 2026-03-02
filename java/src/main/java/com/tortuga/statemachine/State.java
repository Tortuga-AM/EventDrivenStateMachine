package com.tortuga.statemachine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * Represents a single state in a {@link StateMachine}.
 *
 * <p>Each state has:
 * <ul>
 *   <li>an optional set of lifecycle callbacks ({@code onEnter}, {@code onExit},
 *       {@code onRun}) expressed as {@link Runnable} instances;</li>
 *   <li>an optional minimum residence time — the state will not transition out
 *       before {@code minTimeMs} has elapsed;</li>
 *   <li>an optional maximum residence time — {@link #isTimeout()} returns
 *       {@code true} once {@code maxTimeMs} has elapsed;</li>
 *   <li>a list of {@link Transition} objects that connect this state to successor
 *       states;</li>
 *   <li>a list of {@link Action} objects executed each cycle while this state is
 *       active.</li>
 * </ul>
 */
public class State {

    // -----------------------------------------------------------------------
    // Fields
    // -----------------------------------------------------------------------

    private final String name;
    private long minTimeMs;
    private long maxTimeMs;
    private long enterTime;
    private int index;
    private boolean timedOut;

    private Runnable onEntering;
    private Runnable onLeaving;
    private Runnable onRunning;

    private final List<Transition> transitions = new ArrayList<>();
    private final List<Action> actions = new ArrayList<>();

    // -----------------------------------------------------------------------
    // Constructors
    // -----------------------------------------------------------------------

    /**
     * Full constructor.
     *
     * @param name      human-readable state name
     * @param minTimeMs minimum residence time in ms (0 = no minimum)
     * @param maxTimeMs maximum residence time in ms (0 = no timeout)
     * @param onEntering callback invoked on state entry (may be {@code null})
     * @param onLeaving  callback invoked on state exit (may be {@code null})
     * @param onRunning  callback invoked every cycle while active (may be {@code null})
     */
    public State(String name, long minTimeMs, long maxTimeMs,
                 Runnable onEntering, Runnable onLeaving, Runnable onRunning) {
        this.name = name;
        this.minTimeMs = minTimeMs;
        this.maxTimeMs = maxTimeMs;
        this.onEntering = onEntering;
        this.onLeaving = onLeaving;
        this.onRunning = onRunning;
    }

    /**
     * Constructor with lifecycle callbacks but no time constraints.
     *
     * @param name       human-readable state name
     * @param onEntering callback invoked on state entry (may be {@code null})
     * @param onLeaving  callback invoked on state exit (may be {@code null})
     * @param onRunning  callback invoked every cycle while active (may be {@code null})
     */
    public State(String name, Runnable onEntering, Runnable onLeaving, Runnable onRunning) {
        this(name, 0, 0, onEntering, onLeaving, onRunning);
    }

    /**
     * Constructor with only an on-enter callback.
     *
     * @param name       human-readable state name
     * @param onEntering callback invoked on state entry (may be {@code null})
     */
    public State(String name, Runnable onEntering) {
        this(name, 0, 0, onEntering, null, null);
    }

    /**
     * Constructor with no callbacks (name only).
     *
     * @param name human-readable state name
     */
    public State(String name) {
        this(name, 0, 0, null, null, null);
    }

    /**
     * Constructor with a minimum time and lifecycle callbacks.
     *
     * @param name       human-readable state name
     * @param minTimeMs  minimum residence time in ms
     * @param onEntering callback invoked on state entry (may be {@code null})
     * @param onLeaving  callback invoked on state exit (may be {@code null})
     * @param onRunning  callback invoked every cycle while active (may be {@code null})
     */
    public State(String name, long minTimeMs,
                 Runnable onEntering, Runnable onLeaving, Runnable onRunning) {
        this(name, minTimeMs, 0, onEntering, onLeaving, onRunning);
    }

    // -----------------------------------------------------------------------
    // Transition API
    // -----------------------------------------------------------------------

    /**
     * Adds a transition triggered by a {@link BooleanSupplier} condition (lambda-friendly).
     *
     * @param outState  destination state
     * @param condition fires when {@code true}
     * @return the newly created {@link Transition}
     */
    public Transition addTransition(State outState, BooleanSupplier condition) {
        Transition t = new Transition(outState, condition);
        transitions.add(t);
        return t;
    }

    /**
     * Adds a transition triggered by an {@link AtomicBoolean} flag.
     *
     * @param outState destination state
     * @param flag     fires when the flag is {@code true}
     * @return the newly created {@link Transition}
     */
    public Transition addTransition(State outState, AtomicBoolean flag) {
        Transition t = new Transition(outState, flag);
        transitions.add(t);
        return t;
    }

    /**
     * Adds a transition triggered by a state timeout.
     *
     * @param outState  destination state
     * @param timeoutMs fires once the state has been active for this many milliseconds
     * @return the newly created {@link Transition}
     */
    public Transition addTransition(State outState, long timeoutMs) {
        Transition t = new Transition(outState, timeoutMs);
        transitions.add(t);
        return t;
    }

    /**
     * Adds an already-constructed {@link Transition} directly.
     *
     * @param transition the transition to add
     * @return the same transition
     */
    public Transition addTransition(Transition transition) {
        transitions.add(transition);
        return transition;
    }

    // -----------------------------------------------------------------------
    // Action API
    // -----------------------------------------------------------------------

    /**
     * Adds an action with an explicit delay parameter.
     *
     * @param type    action qualifier
     * @param target  the boolean variable affected by the action
     * @param delayMs delay in milliseconds (for {@link Action.Type#L} and {@link Action.Type#D})
     * @return the newly created {@link Action}
     */
    public Action addAction(Action.Type type, AtomicBoolean target, long delayMs) {
        Action a = new Action(this, type, target, delayMs);
        actions.add(a);
        return a;
    }

    /**
     * Adds an action with no delay.
     *
     * @param type   action qualifier
     * @param target the boolean variable affected by the action
     * @return the newly created {@link Action}
     */
    public Action addAction(Action.Type type, AtomicBoolean target) {
        return addAction(type, target, 0);
    }

    /**
     * Adds an already-constructed {@link Action} directly.
     *
     * @param action the action to add
     * @return the same action
     */
    public Action addAction(Action action) {
        actions.add(action);
        return action;
    }

    // -----------------------------------------------------------------------
    // Internal execution (called by StateMachine)
    // -----------------------------------------------------------------------

    /**
     * Evaluates all transitions and returns the destination state of the first
     * triggered transition, or {@code null} if none fired.
     *
     * @return the next state, or {@code null}
     */
    State evaluateTransitions() {
        for (Transition t : transitions) {
            if (t.trigger(enterTime)) {
                return t.getOutputState();
            }
        }
        return null;
    }

    /** Executes all actions for the current cycle. */
    void runActions() {
        for (Action a : actions) {
            a.execute();
        }
    }

    /** Clears all actions (called when exiting the state). */
    void clearActions() {
        for (Action a : actions) {
            a.clear();
        }
    }

    /** Invokes the on-entering callback if one is registered. */
    void invokeOnEntering() {
        if (onEntering != null) {
            onEntering.run();
        }
    }

    /** Invokes the on-leaving callback if one is registered. */
    void invokeOnLeaving() {
        if (onLeaving != null) {
            onLeaving.run();
        }
    }

    /** Invokes the on-running callback if one is registered. */
    void invokeOnRunning() {
        if (onRunning != null) {
            onRunning.run();
        }
    }

    // -----------------------------------------------------------------------
    // Getters / setters
    // -----------------------------------------------------------------------

    /** @return the human-readable state name */
    public String getName() { return name; }

    /** @return the zero-based index of this state as added to the machine */
    public int getIndex() { return index; }

    /** Sets the zero-based index (called by {@link StateMachine}). */
    void setIndex(int index) { this.index = index; }

    /**
     * @return {@code true} if the state has been active longer than
     *         {@code maxTimeMs} (and {@code maxTimeMs > 0})
     */
    public boolean isTimeout() {
        if (maxTimeMs <= 0) return false;
        return (System.currentTimeMillis() - enterTime) >= maxTimeMs;
    }

    /** @return the {@link System#currentTimeMillis()} timestamp of the last state entry */
    public long getEnterTime() { return enterTime; }

    /** Resets the entry timestamp to now (extends the effective residence time). */
    public void resetEnterTime() { enterTime = System.currentTimeMillis(); }

    /** Sets the maximum residence time. */
    public void setMaxTime(long maxTimeMs) { this.maxTimeMs = maxTimeMs; }

    /** Sets the minimum residence time. */
    public void setMinTime(long minTimeMs) { this.minTimeMs = minTimeMs; }

    /** @return the minimum residence time in milliseconds */
    public long getMinTime() { return minTimeMs; }

    /** @return the maximum residence time in milliseconds */
    public long getMaxTime() { return maxTimeMs; }

    /** @return an unmodifiable view of the transitions registered on this state */
    public List<Transition> getTransitions() {
        return Collections.unmodifiableList(transitions);
    }

    /** @return an unmodifiable view of the actions registered on this state */
    public List<Action> getActions() {
        return Collections.unmodifiableList(actions);
    }

    // -----------------------------------------------------------------------
    // Package-private field access used by StateMachine
    // -----------------------------------------------------------------------

    /** Sets the on-enter callback (replaces any previously set value). */
    public void setOnEnter(Runnable callback) { this.onEntering = callback; }

    /** Sets the on-exit callback (replaces any previously set value). */
    public void setOnExit(Runnable callback) { this.onLeaving = callback; }

    /** Sets the on-run callback (replaces any previously set value). */
    public void setOnRun(Runnable callback) { this.onRunning = callback; }

    void setEnterTime(long time) { this.enterTime = time; }
    void setTimedOut(boolean value) { this.timedOut = value; }
    boolean hasActions() { return !actions.isEmpty(); }

    @Override
    public String toString() {
        return "State{name='" + name + "', index=" + index + "}";
    }
}
