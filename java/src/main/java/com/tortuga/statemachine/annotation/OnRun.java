package com.tortuga.statemachine.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method as the callback to be invoked repeatedly while a state is active.
 *
 * <p>Use this annotation on zero-argument {@code void} methods to document that
 * the method serves as an on-run lifecycle hook for a state. The annotated method
 * is called on every {@code execute()} cycle as long as the state remains active.
 *
 * <p>Example:
 * <pre>{@code
 * @OnRun("RUNNING")
 * public void whileRunning() {
 *     System.out.println("Still in RUNNING state...");
 * }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnRun {
    /** Optional name of the state this handler belongs to. */
    String value() default "";
}
