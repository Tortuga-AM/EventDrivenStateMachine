package com.tortuga.statemachine;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * Fluent configuration builder for a single enum-backed state in an
 * {@link EnumStateMachine}.
 *
 * <p>Obtain an instance via {@link EnumStateMachine#configure(Enum)}:
 * <pre>{@code
 * fsm.configure(ArmState.HOME)
 *    .onEnter(() -> setJoints(ArmState.HOME))
 *    .onRun(this::monitorJoints)
 *    .minTime(500);
 * }</pre>
 *
 * @param <E> the enum type whose constants represent states
 */
public class StateConfig<E extends Enum<E>> {

    private final EnumStateMachine<E> fsm;
    private final E enumConstant;
    private final State state;

    StateConfig(EnumStateMachine<E> fsm, E enumConstant, State state) {
        this.fsm = fsm;
        this.enumConstant = enumConstant;
        this.state = state;
    }

    // -----------------------------------------------------------------------
    // Lifecycle callbacks
    // -----------------------------------------------------------------------

    /**
     * Sets the callback invoked once when the state is entered.
     *
     * @param callback the on-enter handler (may be {@code null} to clear)
     * @return this builder for chaining
     */
    public StateConfig<E> onEnter(Runnable callback) {
        state.setOnEnter(callback);
        return this;
    }

    /**
     * Sets the callback invoked once when the state is exited.
     *
     * @param callback the on-exit handler (may be {@code null} to clear)
     * @return this builder for chaining
     */
    public StateConfig<E> onExit(Runnable callback) {
        state.setOnExit(callback);
        return this;
    }

    /**
     * Sets the callback invoked every {@link EnumStateMachine#execute()} cycle
     * while the state is active.
     *
     * @param callback the on-run handler (may be {@code null} to clear)
     * @return this builder for chaining
     */
    public StateConfig<E> onRun(Runnable callback) {
        state.setOnRun(callback);
        return this;
    }

    // -----------------------------------------------------------------------
    // Timing
    // -----------------------------------------------------------------------

    /**
     * Sets the minimum residence time. Transitions out of this state are
     * suppressed until this many milliseconds have elapsed.
     *
     * @param ms minimum time in milliseconds
     * @return this builder for chaining
     */
    public StateConfig<E> minTime(long ms) {
        state.setMinTime(ms);
        return this;
    }

    /**
     * Sets the maximum residence time. {@link State#isTimeout()} returns
     * {@code true} once this many milliseconds have elapsed.
     *
     * @param ms maximum time in milliseconds (0 = no timeout)
     * @return this builder for chaining
     */
    public StateConfig<E> maxTime(long ms) {
        state.setMaxTime(ms);
        return this;
    }

    // -----------------------------------------------------------------------
    // Inline transition shortcuts
    // -----------------------------------------------------------------------

    /**
     * Adds a transition from this state to {@code toState} guarded by a
     * {@link BooleanSupplier} condition.
     *
     * @param toState   destination enum constant
     * @param condition fires when it returns {@code true}
     * @return this builder for chaining
     */
    public StateConfig<E> transitionTo(E toState, BooleanSupplier condition) {
        fsm.addTransition(enumConstant, toState, condition);
        return this;
    }

    /**
     * Adds a transition from this state to {@code toState} guarded by an
     * {@link AtomicBoolean} flag.
     *
     * @param toState destination enum constant
     * @param flag    fires when the flag is {@code true}
     * @return this builder for chaining
     */
    public StateConfig<E> transitionTo(E toState, AtomicBoolean flag) {
        fsm.addTransition(enumConstant, toState, flag);
        return this;
    }

    /**
     * Adds a timeout transition from this state to {@code toState}.
     *
     * @param toState   destination enum constant
     * @param timeoutMs fires once the state has been active for this many ms
     * @return this builder for chaining
     */
    public StateConfig<E> transitionTo(E toState, long timeoutMs) {
        fsm.addTransition(enumConstant, toState, timeoutMs);
        return this;
    }

    // -----------------------------------------------------------------------
    // Inline action shortcuts
    // -----------------------------------------------------------------------

    /**
     * Adds an IEC-style action to this state.
     *
     * @param type    action qualifier
     * @param target  the boolean variable affected by the action
     * @return this builder for chaining
     */
    public StateConfig<E> action(Action.Type type, AtomicBoolean target) {
        state.addAction(type, target);
        return this;
    }

    /**
     * Adds a timed IEC-style action to this state.
     *
     * @param type    action qualifier
     * @param target  the boolean variable affected by the action
     * @param delayMs delay in milliseconds
     * @return this builder for chaining
     */
    public StateConfig<E> action(Action.Type type, AtomicBoolean target, long delayMs) {
        state.addAction(type, target, delayMs);
        return this;
    }

    // -----------------------------------------------------------------------
    // Navigation
    // -----------------------------------------------------------------------

    /**
     * Returns the owning {@link EnumStateMachine} for further configuration.
     *
     * @return the parent state machine
     */
    public EnumStateMachine<E> and() {
        return fsm;
    }

    // -----------------------------------------------------------------------
    // Package-private helpers
    // -----------------------------------------------------------------------

    /** @return the underlying {@link State} object */
    State getState() { return state; }

    /** @return the enum constant corresponding to this state configuration */
    E getEnum() { return enumConstant; }
}
