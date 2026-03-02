package com.tortuga.statemachine;

/**
 * Observer interface for monitoring state transitions in an
 * {@link EnumStateMachine} or {@link RoboticsStateMachine}.
 *
 * <p>Register a listener via
 * {@link RoboticsStateMachine#addTransitionListener(TransitionListener)}.
 * The listener is notified synchronously inside {@link EnumStateMachine#execute()}
 * immediately after a transition completes, so implementations should be fast and
 * non-blocking.
 *
 * <p>Example — logging listener:
 * <pre>{@code
 * fsm.addTransitionListener((from, to, timestampMs) ->
 *     logger.info("[FSM] {} → {} at {}", from, to, timestampMs));
 * }</pre>
 *
 * @param <E> the enum type whose constants represent states
 */
@FunctionalInterface
public interface TransitionListener<E extends Enum<E>> {

    /**
     * Called after a state transition has completed.
     *
     * @param from        the state that was just exited
     * @param to          the state that was just entered
     * @param timestampMs {@link System#currentTimeMillis()} at the moment of the transition
     */
    void onTransition(E from, E to, long timestampMs);
}
