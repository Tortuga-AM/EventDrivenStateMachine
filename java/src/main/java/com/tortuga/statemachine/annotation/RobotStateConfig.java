package com.tortuga.statemachine.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Configures timing and metadata for an enum-constant state used with
 * {@link com.tortuga.statemachine.EnumStateMachine}.
 *
 * <p>Place this annotation on the enum constant field of any enum whose constants
 * serve as states. The {@link com.tortuga.statemachine.EnumStateMachine} constructor
 * reads these values automatically to set up each state's timing constraints.
 *
 * <p>Example:
 * <pre>{@code
 * public enum ArmState {
 *
 *     @RobotStateConfig(description = "Safe home position", minTimeMs = 500)
 *     HOME,
 *
 *     @RobotStateConfig(description = "Picking an object", minTimeMs = 200)
 *     PICK,
 *
 *     @RobotStateConfig(description = "Emergency stop — all joints to home", isEmergencyState = true)
 *     FAULT;
 * }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface RobotStateConfig {

    /** Human-readable description of this state's purpose. */
    String description() default "";

    /**
     * Minimum residence time in milliseconds.
     * The machine will not evaluate transitions out of this state until
     * at least this many ms have elapsed.
     */
    long minTimeMs() default 0;

    /**
     * Maximum residence time in milliseconds (0 = no timeout).
     * {@link com.tortuga.statemachine.State#isTimeout()} returns {@code true}
     * once this duration has elapsed.
     */
    long maxTimeMs() default 0;

    /**
     * When {@code true} this state is treated as the emergency/fault state by
     * {@link com.tortuga.statemachine.RoboticsStateMachine}. Only one enum
     * constant should be marked with {@code isEmergencyState = true} per enum.
     */
    boolean isEmergencyState() default false;
}
