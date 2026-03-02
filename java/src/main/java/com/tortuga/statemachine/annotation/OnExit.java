package com.tortuga.statemachine.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method as the callback to be invoked when a state is exited.
 *
 * <p>Use this annotation on zero-argument {@code void} methods to document that
 * the method serves as an on-exit lifecycle hook for a state.
 *
 * <p>Example:
 * <pre>{@code
 * @OnExit("RUNNING")
 * public void onExitRunning() {
 *     System.out.println("Exited RUNNING state");
 * }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnExit {
    /** Optional name of the state this handler belongs to. */
    String value() default "";
}
