package com.tortuga.statemachine;

import com.tortuga.statemachine.annotation.RobotStateConfig;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * A robotics-oriented finite state machine that extends {@link EnumStateMachine}
 * with safety, observability, and subsystem coordination features.
 *
 * <h2>Key additions over {@link EnumStateMachine}</h2>
 * <ul>
 *   <li><b>Emergency stop</b> — a designated fault state. Any call to
 *       {@link #triggerEmergencyStop()} immediately forces the machine to that
 *       state, bypassing minimum-time guards. The emergency state is auto-detected
 *       from {@link RobotStateConfig#isEmergencyState()} or set explicitly.</li>
 *   <li><b>Watchdog</b> — if {@link #execute()} is not called within
 *       {@code watchdogTimeoutMs}, the next call automatically triggers the
 *       emergency stop. Useful for detecting scheduler stalls or runaway loops.</li>
 *   <li><b>Enable/disable</b> — {@link #setEnabled(boolean)} suppresses normal
 *       transitions while keeping the machine alive. Only emergency-state entry
 *       is allowed when disabled.</li>
 *   <li><b>Telemetry listeners</b> — {@link TransitionListener} instances are
 *       notified synchronously on every state change.</li>
 *   <li><b>Priority transitions</b> — {@link #addEmergencyTransition(BooleanSupplier)}
 *       registers a guard that, when {@code true}, immediately redirects the machine
 *       to the emergency state from any state.</li>
 * </ul>
 *
 * <h2>Example</h2>
 * <pre>{@code
 * public enum DriveState {
 *     @RobotStateConfig(description = "Motors stopped")
 *     IDLE,
 *     @RobotStateConfig(description = "Driving forward", minTimeMs = 200)
 *     FORWARD,
 *     @RobotStateConfig(description = "E-stop", isEmergencyState = true)
 *     FAULT;
 *
 *     // Each constant carries its own velocity setpoints:
 *     public final double leftRpm;
 *     public final double rightRpm;
 *     DriveState(double l, double r) { leftRpm = l; rightRpm = r; }
 *     DriveState() { this(0, 0); }
 * }
 *
 * RoboticsStateMachine<DriveState> fsm = new RoboticsStateMachine<>(DriveState.class);
 * fsm.addTransitionListener((from, to, ts) ->
 *     telemetry.log(from + " → " + to));
 * fsm.setWatchdogTimeout(100); // trigger FAULT if execute() not called within 100 ms
 * fsm.addEmergencyTransition(bumpSensor::isTriggered);
 *
 * fsm.configure(DriveState.IDLE)
 *    .onEnter(() -> motors.stop())
 *    .transitionTo(DriveState.FORWARD, driveButton);
 * ...
 * }</pre>
 *
 * @param <E> the enum type whose constants serve as states
 */
public class RoboticsStateMachine<E extends Enum<E>> extends EnumStateMachine<E> {

    private E emergencyStateEnum = null;

    private long watchdogTimeoutMs = 0;
    private long lastExecuteTimeMs = -1;

    private boolean enabled = true;

    private final List<TransitionListener<E>> listeners = new ArrayList<>();
    private final List<BooleanSupplier> emergencyTriggers = new ArrayList<>();

    // -----------------------------------------------------------------------
    // Construction
    // -----------------------------------------------------------------------

    /**
     * Creates a {@code RoboticsStateMachine} for the given enum class.
     *
     * <p>Auto-detects the emergency state from the first enum constant annotated
     * with {@code @RobotStateConfig(isEmergencyState = true)}.
     *
     * @param enumType the enum class
     */
    public RoboticsStateMachine(Class<E> enumType) {
        super(enumType);
        detectEmergencyState();
    }

    private void detectEmergencyState() {
        for (E constant : enumType.getEnumConstants()) {
            try {
                Field field = enumType.getField(constant.name());
                RobotStateConfig cfg = field.getAnnotation(RobotStateConfig.class);
                if (cfg != null && cfg.isEmergencyState()) {
                    emergencyStateEnum = constant;
                    return;
                }
            } catch (NoSuchFieldException ignored) { /* continue */ }
        }
    }

    // -----------------------------------------------------------------------
    // Emergency stop
    // -----------------------------------------------------------------------

    /**
     * Designates a specific enum constant as the emergency/fault state.
     * Overrides any state detected via {@link RobotStateConfig#isEmergencyState()}.
     *
     * @param stateEnum the fault state
     * @return this machine for chaining
     */
    public RoboticsStateMachine<E> setEmergencyState(E stateEnum) {
        this.emergencyStateEnum = stateEnum;
        return this;
    }

    /** @return the designated emergency state, or {@code null} if none configured */
    public E getEmergencyState() {
        return emergencyStateEnum;
    }

    /**
     * Immediately forces the machine into the emergency state, bypassing all
     * guards. Invokes the current state's on-exit callback and the emergency
     * state's on-enter callback.
     *
     * <p>No-op if no emergency state is configured.
     */
    public void triggerEmergencyStop() {
        if (emergencyStateEnum != null) {
            forceState(emergencyStateEnum, true, true);
        }
    }

    /**
     * Registers a priority trigger. On every {@link #execute()} call, all
     * registered emergency triggers are evaluated <em>before</em> normal
     * transitions. If any returns {@code true}, the machine transitions to
     * the emergency state immediately.
     *
     * @param trigger evaluated each cycle; forces emergency stop when {@code true}
     * @return this machine for chaining
     */
    public RoboticsStateMachine<E> addEmergencyTransition(BooleanSupplier trigger) {
        emergencyTriggers.add(trigger);
        return this;
    }

    // -----------------------------------------------------------------------
    // Watchdog
    // -----------------------------------------------------------------------

    /**
     * Configures the watchdog timeout. If {@link #execute()} is not called within
     * {@code timeoutMs} milliseconds of the previous call, the machine automatically
     * triggers the emergency stop on the next call.
     *
     * <p>Set to {@code 0} (default) to disable the watchdog.
     *
     * @param timeoutMs watchdog timeout in milliseconds (0 = disabled)
     * @return this machine for chaining
     */
    public RoboticsStateMachine<E> setWatchdogTimeout(long timeoutMs) {
        this.watchdogTimeoutMs = timeoutMs;
        return this;
    }

    /** @return the watchdog timeout in milliseconds (0 = disabled) */
    public long getWatchdogTimeout() {
        return watchdogTimeoutMs;
    }

    // -----------------------------------------------------------------------
    // Enable / disable
    // -----------------------------------------------------------------------

    /**
     * Enables or disables normal state transitions.
     *
     * <p>When disabled:
     * <ul>
     *   <li>Normal transitions (condition, flag, timeout) are suppressed;</li>
     *   <li>Emergency stop still works;</li>
     *   <li>on-run callbacks and actions continue to execute.</li>
     * </ul>
     *
     * @param enabled {@code true} to resume normal operation
     * @return this machine for chaining
     */
    public RoboticsStateMachine<E> setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    /** @return {@code true} if the machine is currently enabled */
    public boolean isEnabled() {
        return enabled;
    }

    // -----------------------------------------------------------------------
    // Telemetry
    // -----------------------------------------------------------------------

    /**
     * Registers a {@link TransitionListener} that will be notified on every
     * state change.
     *
     * @param listener the listener to add
     * @return this machine for chaining
     */
    public RoboticsStateMachine<E> addTransitionListener(TransitionListener<E> listener) {
        listeners.add(listener);
        return this;
    }

    // -----------------------------------------------------------------------
    // Execution
    // -----------------------------------------------------------------------

    /**
     * Drives one execution cycle with robotics safety extensions.
     *
     * <p>Execution order:
     * <ol>
     *   <li>Watchdog check — triggers emergency stop if deadline missed;</li>
     *   <li>Priority/emergency trigger evaluation;</li>
     *   <li>If disabled, suppress normal transitions (run callbacks + actions only);</li>
     *   <li>Normal transition evaluation via {@link EnumStateMachine#execute()};</li>
     *   <li>Notify registered {@link TransitionListener}s on state change.</li>
     * </ol>
     *
     * @return {@code true} if a state transition occurred
     */
    @Override
    public boolean execute() {
        if (!delegate.isStarted()) {
            return false;
        }

        long now = System.currentTimeMillis();

        // Watchdog check
        if (watchdogTimeoutMs > 0 && lastExecuteTimeMs >= 0) {
            if ((now - lastExecuteTimeMs) > watchdogTimeoutMs) {
                lastExecuteTimeMs = now;
                triggerEmergencyStop();
                return false;
            }
        }
        lastExecuteTimeMs = now;

        // Priority emergency triggers (only when not already in emergency state)
        if (emergencyStateEnum == null || !isInState(emergencyStateEnum)) {
            for (BooleanSupplier trigger : emergencyTriggers) {
                if (trigger.getAsBoolean()) {
                    E before = getCurrentEnum();
                    triggerEmergencyStop();
                    E after = getCurrentEnum();
                    if (before != after) {
                        notifyListeners(before, after, now);
                    }
                    return before != after;
                }
            }
        }

        // If disabled, only run callbacks + actions; suppress normal transitions
        if (!enabled) {
            // Delegate to state's onRun and actions but skip transition evaluation
            State current = delegate.getCurrentState();
            if (current != null) {
                current.invokeOnRunning();
                if (current.hasActions()) {
                    current.runActions();
                }
            }
            return false;
        }

        // Normal execution
        E before = getCurrentEnum();
        boolean transitioned = delegate.execute();
        if (transitioned) {
            E after = getCurrentEnum();
            notifyListeners(before, after, now);
        }
        return transitioned;
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private void notifyListeners(E from, E to, long timestampMs) {
        for (TransitionListener<E> listener : listeners) {
            listener.onTransition(from, to, timestampMs);
        }
    }
}
