package com.tortuga.statemachine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A lightweight, event-driven finite state machine (FSM).
 *
 * <p>This is a Java port of the <a href="https://github.com/cotestatnt/AgileStateMachine">
 * AgileStateMachine</a> Arduino C++ library. It retains the same design philosophy
 * (pointer-free, allocation-efficient state transitions) while adopting idiomatic
 * Java constructs: {@link java.util.function.BooleanSupplier} for conditions,
 * {@link java.util.concurrent.atomic.AtomicBoolean} for mutable boolean signals,
 * {@link Runnable} for lifecycle callbacks, and standard {@code ArrayList} for
 * internal collections.
 *
 * <h2>Minimal usage example</h2>
 * <pre>{@code
 * StateMachine fsm = new StateMachine();
 *
 * State idle = fsm.addState("IDLE", () -> System.out.println("Entering IDLE"));
 * State run  = fsm.addState("RUN",  () -> System.out.println("Entering RUN"));
 *
 * AtomicBoolean startSignal = new AtomicBoolean(false);
 * idle.addTransition(run, startSignal);
 * run.addTransition(idle, 5000L);   // timeout after 5 s
 *
 * fsm.setInitialState(idle);
 * fsm.start();
 *
 * // In your main loop:
 * while (true) {
 *     startSignal.set(readStartButton());
 *     fsm.execute();
 * }
 * }</pre>
 */
public class StateMachine {

    private boolean started = false;
    private State currentState = null;
    private final List<State> states = new ArrayList<>();

    // -----------------------------------------------------------------------
    // State registration
    // -----------------------------------------------------------------------

    /**
     * Registers a pre-built {@link State} with the machine.
     *
     * <p>The first state added becomes the default initial state.
     *
     * @param state the state to register
     * @return the same state (for fluent chaining)
     */
    public State addState(State state) {
        state.setIndex(states.size());
        states.add(state);
        if (states.size() == 1) {
            currentState = state;
        }
        return state;
    }

    /**
     * Creates and registers a state with a full set of lifecycle callbacks and
     * time constraints.
     *
     * @param name       human-readable state name
     * @param minTimeMs  minimum residence time in ms (0 = no minimum)
     * @param maxTimeMs  maximum residence time in ms (0 = no timeout)
     * @param onEntering invoked on state entry (may be {@code null})
     * @param onLeaving  invoked on state exit (may be {@code null})
     * @param onRunning  invoked every cycle while active (may be {@code null})
     * @return the newly created state
     */
    public State addState(String name, long minTimeMs, long maxTimeMs,
                          Runnable onEntering, Runnable onLeaving, Runnable onRunning) {
        return addState(new State(name, minTimeMs, maxTimeMs, onEntering, onLeaving, onRunning));
    }

    /**
     * Creates and registers a state with lifecycle callbacks but no time constraints.
     *
     * @param name       human-readable state name
     * @param onEntering invoked on state entry (may be {@code null})
     * @param onLeaving  invoked on state exit (may be {@code null})
     * @param onRunning  invoked every cycle while active (may be {@code null})
     * @return the newly created state
     */
    public State addState(String name, Runnable onEntering, Runnable onLeaving, Runnable onRunning) {
        return addState(new State(name, onEntering, onLeaving, onRunning));
    }

    /**
     * Creates and registers a state with only an on-enter callback.
     *
     * @param name       human-readable state name
     * @param onEntering invoked on state entry (may be {@code null})
     * @return the newly created state
     */
    public State addState(String name, Runnable onEntering) {
        return addState(new State(name, onEntering));
    }

    /**
     * Creates and registers a state with the given name and no callbacks.
     *
     * @param name human-readable state name
     * @return the newly created state
     */
    public State addState(String name) {
        return addState(new State(name));
    }

    /**
     * Creates and registers a state with a minimum residence time and lifecycle
     * callbacks.
     *
     * @param name       human-readable state name
     * @param minTimeMs  minimum residence time in ms
     * @param onEntering invoked on state entry (may be {@code null})
     * @param onLeaving  invoked on state exit (may be {@code null})
     * @param onRunning  invoked every cycle while active (may be {@code null})
     * @return the newly created state
     */
    public State addState(String name, long minTimeMs,
                          Runnable onEntering, Runnable onLeaving, Runnable onRunning) {
        return addState(new State(name, minTimeMs, onEntering, onLeaving, onRunning));
    }

    // -----------------------------------------------------------------------
    // Lifecycle control
    // -----------------------------------------------------------------------

    /**
     * Sets the initial state. Must be called before {@link #start()} if a state
     * other than the first-added state should be the starting point.
     *
     * @param state the desired initial state
     */
    public void setInitialState(State state) {
        currentState = state;
    }

    /**
     * Starts the state machine. {@link #execute()} has no effect until this is called.
     */
    public void start() {
        started = true;
        if (currentState != null) {
            currentState.setEnterTime(System.currentTimeMillis());
            currentState.setTimedOut(false);
            currentState.invokeOnEntering();
        }
    }

    /**
     * Stops the state machine. {@link #execute()} returns {@code false} immediately
     * while stopped.
     */
    public void stop() {
        started = false;
    }

    // -----------------------------------------------------------------------
    // Execution
    // -----------------------------------------------------------------------

    /**
     * Evaluates the current state's transitions and, if one fires, performs the
     * state change. Also executes the current state's on-run callback and actions.
     *
     * <p>Must be called repeatedly (e.g. in a main loop) to drive the machine.
     *
     * @return {@code true} if a state transition occurred during this call
     */
    public boolean execute() {
        if (!started || currentState == null) {
            return false;
        }

        // Respect the minimum residence time
        if (currentState.getMinTime() > 0) {
            if ((System.currentTimeMillis() - currentState.getEnterTime()) < currentState.getMinTime()) {
                currentState.invokeOnRunning();
                if (currentState.hasActions()) {
                    currentState.runActions();
                }
                return false;
            }
        }

        // Evaluate transitions
        State nextState = currentState.evaluateTransitions();
        if (nextState != null) {
            // Clear actions before leaving
            if (currentState.hasActions()) {
                currentState.clearActions();
            }
            // Fire on-exit callback
            currentState.invokeOnLeaving();

            // Activate the new state
            currentState = nextState;
            currentState.setEnterTime(System.currentTimeMillis());
            currentState.setTimedOut(false);

            // Fire on-enter callback
            currentState.invokeOnEntering();

            return true;
        }

        // No transition fired — run the current state
        currentState.invokeOnRunning();
        if (currentState.hasActions()) {
            currentState.runActions();
        }

        return false;
    }

    // -----------------------------------------------------------------------
    // State forcing
    // -----------------------------------------------------------------------

    /**
     * Forces the machine into a specific state, optionally invoking the outgoing
     * and incoming lifecycle callbacks.
     *
     * @param newState        the state to transition to
     * @param callOnEntering  whether to invoke the new state's on-enter callback
     * @param callOnLeaving   whether to invoke the current state's on-exit callback
     */
    public void setCurrentState(State newState, boolean callOnEntering, boolean callOnLeaving) {
        if (currentState != null && callOnLeaving) {
            currentState.invokeOnLeaving();
        }
        currentState = newState;
        currentState.setEnterTime(System.currentTimeMillis());
        currentState.setTimedOut(false);
        if (callOnEntering) {
            currentState.invokeOnEntering();
        }
    }

    /**
     * Forces the machine into a specific state, invoking both lifecycle callbacks.
     *
     * @param newState the state to transition to
     */
    public void setCurrentState(State newState) {
        setCurrentState(newState, true, true);
    }

    // -----------------------------------------------------------------------
    // Queries
    // -----------------------------------------------------------------------

    /** @return the currently active state, or {@code null} before {@link #start()} */
    public State getCurrentState() { return currentState; }

    /**
     * @return the name of the currently active state, or {@code "(none)"} if
     *         no state is active
     */
    public String getActiveStateName() {
        return currentState != null ? currentState.getName() : "(none)";
    }

    /**
     * @param state the state to test
     * @return {@code true} if {@code state} is the currently active state
     */
    public boolean isCurrentState(State state) {
        return currentState == state;
    }

    /** @return the number of states registered with the machine */
    public int getStatesNumber() { return states.size(); }

    /** @return an unmodifiable view of all registered states */
    public List<State> getStates() { return Collections.unmodifiableList(states); }

    /** @return {@code true} if the machine has been started */
    public boolean isStarted() { return started; }
}
