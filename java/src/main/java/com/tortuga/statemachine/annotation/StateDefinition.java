package com.tortuga.statemachine.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Documents a class or field as a state definition within a finite state machine.
 *
 * <p>This annotation is informational and can be used to annotate fields or inner
 * classes that represent individual states, making the state machine topology
 * immediately visible from the source code.
 *
 * <p>Example:
 * <pre>{@code
 * @StateDefinition(name = "IDLE", description = "System waiting for input")
 * private State idleState;
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.TYPE})
public @interface StateDefinition {
    /** The name of the state. */
    String name();
    /** Optional human-readable description of the state's purpose. */
    String description() default "";
}
