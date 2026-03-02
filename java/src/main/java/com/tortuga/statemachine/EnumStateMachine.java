package com.tortuga.statemachine;

import com.tortuga.statemachine.annotation.RobotStateConfig;

import java.lang.reflect.Field;
import java.util.EnumMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * A finite state machine where states are represented by enum constants.
 *
 * <p>Benefits over the untyped {@link StateMachine}:
 * <ul>
 *   <li><b>Compile-time safety</b> — only valid enum constants can be used as states;</li>
 *   <li><b>State data</b> — enum constants carry fields (setpoints, gains, flags)
 *       directly, eliminating external lookup maps;</li>
 *   <li><b>Auto-registration</b> — all constants are registered automatically on
 *       construction, in ordinal order;</li>
 *   <li><b>Annotation-driven timing</b> — {@link RobotStateConfig} on enum constant
 *       fields sets up {@code minTime}/{@code maxTime} without boilerplate;</li>
 *   <li><b>Fluent configuration</b> — {@link #configure(Enum)} returns a
 *       {@link StateConfig} builder for callbacks, timing, transitions, and actions.</li>
 * </ul>
 *
 * <h2>Minimal usage</h2>
 * <pre>{@code
 * public enum MotorState {
 *     @RobotStateConfig(description = "Waiting for start")
 *     IDLE,
 *     @RobotStateConfig(description = "Motor running", minTimeMs = 5000)
 *     RUN,
 *     STOP;
 *
 *     // Enum can carry any data:
 *     // public final double velocityRpm = ...;
 * }
 *
 * EnumStateMachine<MotorState> fsm = new EnumStateMachine<>(MotorState.class);
 *
 * AtomicBoolean startSig = new AtomicBoolean();
 * AtomicBoolean stopSig  = new AtomicBoolean();
 *
 * fsm.configure(MotorState.IDLE)
 *    .onEnter(() -> System.out.println("IDLE"))
 *    .transitionTo(MotorState.RUN, startSig);
 *
 * fsm.configure(MotorState.RUN)
 *    .onEnter(() -> System.out.println("RUN"))
 *    .transitionTo(MotorState.STOP, stopSig);
 *
 * fsm.configure(MotorState.STOP)
 *    .transitionTo(MotorState.IDLE, 1000L);
 *
 * fsm.setInitialState(MotorState.IDLE);
 * fsm.start();
 *
 * while (true) {
 *     startSig.set(readStart());
 *     stopSig.set(readStop());
 *     fsm.execute();
 * }
 * }</pre>
 *
 * @param <E> the enum type whose constants serve as states
 */
public class EnumStateMachine<E extends Enum<E>> {

    protected final Class<E> enumType;
    protected final EnumMap<E, State> stateMap;
    protected final StateMachine delegate;

    // -----------------------------------------------------------------------
    // Construction
    // -----------------------------------------------------------------------

    /**
     * Creates an {@code EnumStateMachine} for the given enum class.
     *
     * <p>All enum constants are registered as states in ordinal order.
     * {@link RobotStateConfig} annotations are read from each constant's field
     * to configure timing automatically.
     *
     * @param enumType the enum class (e.g. {@code MotorState.class})
     */
    public EnumStateMachine(Class<E> enumType) {
        this.enumType = enumType;
        this.stateMap = new EnumMap<>(enumType);
        this.delegate = new StateMachine();
        for (E constant : enumType.getEnumConstants()) {
            registerConstant(constant);
        }
    }

    private void registerConstant(E constant) {
        long minTime = 0;
        long maxTime = 0;
        try {
            Field field = enumType.getField(constant.name());
            RobotStateConfig cfg = field.getAnnotation(RobotStateConfig.class);
            if (cfg != null) {
                minTime = cfg.minTimeMs();
                maxTime = cfg.maxTimeMs();
            }
        } catch (NoSuchFieldException ignored) {
            // Enum constant not accessible as a field — use defaults
        }
        State state = new State(constant.name(), minTime, maxTime, null, null, null);
        stateMap.put(constant, state);
        delegate.addState(state);
    }

    // -----------------------------------------------------------------------
    // Configuration
    // -----------------------------------------------------------------------

    /**
     * Returns a fluent {@link StateConfig} builder for the given enum constant,
     * allowing callbacks, timing, transitions, and actions to be configured.
     *
     * @param stateEnum the enum constant to configure
     * @return a {@link StateConfig} for chaining
     * @throws IllegalArgumentException if the constant is not registered
     */
    public StateConfig<E> configure(E stateEnum) {
        State state = requireState(stateEnum);
        return new StateConfig<>(this, stateEnum, state);
    }

    // -----------------------------------------------------------------------
    // Transitions
    // -----------------------------------------------------------------------

    /**
     * Adds a transition from {@code from} to {@code to} guarded by a
     * {@link BooleanSupplier} condition.
     *
     * @param from      source state
     * @param to        destination state
     * @param condition fires when {@code true}
     * @return the newly created {@link Transition}
     */
    public Transition addTransition(E from, E to, BooleanSupplier condition) {
        return requireState(from).addTransition(requireState(to), condition);
    }

    /**
     * Adds a transition from {@code from} to {@code to} guarded by an
     * {@link AtomicBoolean} flag.
     *
     * @param from source state
     * @param to   destination state
     * @param flag fires when the flag is {@code true}
     * @return the newly created {@link Transition}
     */
    public Transition addTransition(E from, E to, AtomicBoolean flag) {
        return requireState(from).addTransition(requireState(to), flag);
    }

    /**
     * Adds a timeout transition from {@code from} to {@code to}.
     *
     * @param from      source state
     * @param to        destination state
     * @param timeoutMs fires once the source state has been active for this many ms
     * @return the newly created {@link Transition}
     */
    public Transition addTransition(E from, E to, long timeoutMs) {
        return requireState(from).addTransition(requireState(to), timeoutMs);
    }

    // -----------------------------------------------------------------------
    // Actions
    // -----------------------------------------------------------------------

    /**
     * Adds an IEC-style action to the given state.
     *
     * @param stateEnum the state to attach the action to
     * @param type      the action qualifier
     * @param target    the boolean variable driven by the action
     * @return the newly created {@link Action}
     */
    public Action addAction(E stateEnum, Action.Type type, AtomicBoolean target) {
        return requireState(stateEnum).addAction(type, target);
    }

    /**
     * Adds a timed IEC-style action to the given state.
     *
     * @param stateEnum the state to attach the action to
     * @param type      the action qualifier
     * @param target    the boolean variable driven by the action
     * @param delayMs   delay in milliseconds
     * @return the newly created {@link Action}
     */
    public Action addAction(E stateEnum, Action.Type type, AtomicBoolean target, long delayMs) {
        return requireState(stateEnum).addAction(type, target, delayMs);
    }

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    /**
     * Sets the initial state. Call before {@link #start()}.
     *
     * @param stateEnum the desired initial state
     */
    public void setInitialState(E stateEnum) {
        delegate.setInitialState(requireState(stateEnum));
    }

    /**
     * Starts the machine. {@link #execute()} has no effect until this is called.
     */
    public void start() {
        delegate.start();
    }

    /**
     * Stops the machine. {@link #execute()} returns {@code false} while stopped.
     */
    public void stop() {
        delegate.stop();
    }

    /**
     * Drives one execution cycle: evaluates transitions, runs callbacks and actions.
     *
     * @return {@code true} if a state transition occurred
     */
    public boolean execute() {
        return delegate.execute();
    }

    /**
     * Forces an immediate transition to {@code stateEnum}, invoking lifecycle callbacks.
     *
     * @param stateEnum the state to force
     */
    public void forceState(E stateEnum) {
        delegate.setCurrentState(requireState(stateEnum));
    }

    /**
     * Forces an immediate transition to {@code stateEnum} with callback control.
     *
     * @param stateEnum     the state to force
     * @param callOnEnter   whether to invoke the new state's on-enter callback
     * @param callOnExit    whether to invoke the current state's on-exit callback
     */
    public void forceState(E stateEnum, boolean callOnEnter, boolean callOnExit) {
        delegate.setCurrentState(requireState(stateEnum), callOnEnter, callOnExit);
    }

    // -----------------------------------------------------------------------
    // Queries
    // -----------------------------------------------------------------------

    /**
     * @return the currently active enum constant, or {@code null} before {@link #start()}
     */
    public E getCurrentEnum() {
        State current = delegate.getCurrentState();
        if (current == null) return null;
        for (EnumMap.Entry<E, State> entry : stateMap.entrySet()) {
            if (entry.getValue() == current) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * @return the underlying {@link State} object for the currently active enum constant
     */
    public State getCurrentState() {
        return delegate.getCurrentState();
    }

    /**
     * @param stateEnum the enum constant to test
     * @return {@code true} if the given enum constant is the currently active state
     */
    public boolean isInState(E stateEnum) {
        return delegate.getCurrentState() == stateMap.get(stateEnum);
    }

    /**
     * @return the name of the currently active state
     */
    public String getActiveStateName() {
        return delegate.getActiveStateName();
    }

    /**
     * @return the number of states (equal to the number of enum constants)
     */
    public int getStatesNumber() {
        return delegate.getStatesNumber();
    }

    /**
     * @return {@code true} if the machine has been started
     */
    public boolean isStarted() {
        return delegate.isStarted();
    }

    /**
     * Returns the {@link State} object for the given enum constant.
     *
     * @param stateEnum the enum constant
     * @return the corresponding {@link State}
     * @throws IllegalArgumentException if the constant is not registered
     */
    public State getState(E stateEnum) {
        return requireState(stateEnum);
    }

    // -----------------------------------------------------------------------
    // Internal helpers
    // -----------------------------------------------------------------------

    /** Looks up the {@link State} for {@code e}, throwing if absent. */
    protected State requireState(E e) {
        State s = stateMap.get(e);
        if (s == null) {
            throw new IllegalArgumentException("Unknown state: " + e);
        }
        return s;
    }
}
