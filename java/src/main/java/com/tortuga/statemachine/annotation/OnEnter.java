package com.tortuga.statemachine.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method as the callback to be invoked when a state is entered.
 *
 * <p>Use this annotation on zero-argument {@code void} methods to document that
 * the method serves as an on-enter lifecycle hook for a state. The annotation is
 * informational; wire the method up to the state via
 * {@link com.tortuga.statemachine.State#State(String, Runnable, Runnable, Runnable)}.
 *
 * <p>Example:
 * <pre>{@code
 * @OnEnter("RUNNING")
 * public void onEnterRunning() {
 *     System.out.println("Entered RUNNING state");
 * }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnEnter {
    /** Optional name of the state this handler belongs to. */
    String value() default "";
}
