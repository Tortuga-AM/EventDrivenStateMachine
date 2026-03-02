package com.tortuga.statemachine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages a collection of named {@link EnumStateMachine} subsystems and drives
 * them in a single coordinated update loop.
 *
 * <p>Large robotic systems (e.g. manipulator arm + drivetrain + gripper + camera)
 * require multiple independent state machines running in parallel. {@code SubsystemManager}
 * provides a single point of control:
 *
 * <ul>
 *   <li>Register subsystems with human-readable names.</li>
 *   <li>Call {@link #executeAll()} once per control loop to update every subsystem.</li>
 *   <li>Call {@link #startAll()} / {@link #stopAll()} to collectively start or halt all machines.</li>
 *   <li>Trigger a global emergency stop across all {@link RoboticsStateMachine} subsystems
 *       via {@link #triggerGlobalEmergencyStop()}.</li>
 * </ul>
 *
 * <h2>Example</h2>
 * <pre>{@code
 * SubsystemManager robot = new SubsystemManager();
 * robot.addSubsystem("arm",       armFsm);
 * robot.addSubsystem("drivetrain", driveFsm);
 * robot.addSubsystem("gripper",   gripperFsm);
 *
 * robot.startAll();
 *
 * // In the control loop (e.g. 10 ms tick):
 * while (true) {
 *     updateSensors();
 *     robot.executeAll();
 *     applyOutputs();
 *     Thread.sleep(10);
 * }
 * }</pre>
 */
public class SubsystemManager {

    /**
     * Holds a registered subsystem with its name and the set of flags that were
     * transitioned during the last {@link #executeAll()} call.
     */
    public static class SubsystemEntry {
        private final String name;
        private final EnumStateMachine<?> fsm;
        private boolean lastTransitioned;

        SubsystemEntry(String name, EnumStateMachine<?> fsm) {
            this.name = name;
            this.fsm = fsm;
        }

        /** @return the subsystem name */
        public String getName() { return name; }

        /** @return the state machine */
        public EnumStateMachine<?> getFsm() { return fsm; }

        /** @return {@code true} if a transition occurred in the most recent {@link #executeAll()} call */
        public boolean didTransition() { return lastTransitioned; }
    }

    private final Map<String, SubsystemEntry> subsystems = new LinkedHashMap<>();

    // -----------------------------------------------------------------------
    // Registration
    // -----------------------------------------------------------------------

    /**
     * Registers a subsystem.
     *
     * @param name name used to retrieve the subsystem (e.g. {@code "arm"})
     * @param fsm  the state machine managing this subsystem
     * @return this manager for chaining
     * @throws IllegalArgumentException if a subsystem with the same name already exists
     */
    public SubsystemManager addSubsystem(String name, EnumStateMachine<?> fsm) {
        if (subsystems.containsKey(name)) {
            throw new IllegalArgumentException("Subsystem already registered: " + name);
        }
        subsystems.put(name, new SubsystemEntry(name, fsm));
        return this;
    }

    /**
     * Retrieves a registered subsystem by name.
     *
     * @param name the subsystem name
     * @return the {@link SubsystemEntry}, or {@code null} if not found
     */
    public SubsystemEntry getSubsystem(String name) {
        return subsystems.get(name);
    }

    /**
     * Retrieves the typed state machine for a named subsystem.
     *
     * @param name     the subsystem name
     * @param fsmClass the expected class of the FSM
     * @param <E>      the enum type
     * @param <F>      the FSM type
     * @return the typed state machine
     * @throws IllegalArgumentException if not found or the type does not match
     */
    @SuppressWarnings("unchecked")
    public <E extends Enum<E>, F extends EnumStateMachine<E>> F getSubsystem(
            String name, Class<F> fsmClass) {
        SubsystemEntry entry = subsystems.get(name);
        if (entry == null) {
            throw new IllegalArgumentException("No subsystem registered with name: " + name);
        }
        if (!fsmClass.isInstance(entry.getFsm())) {
            throw new IllegalArgumentException(
                    "Subsystem '" + name + "' is not of type " + fsmClass.getSimpleName());
        }
        return (F) entry.getFsm();
    }

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    /**
     * Starts all registered subsystems.
     */
    public void startAll() {
        for (SubsystemEntry entry : subsystems.values()) {
            entry.fsm.start();
        }
    }

    /**
     * Stops all registered subsystems.
     */
    public void stopAll() {
        for (SubsystemEntry entry : subsystems.values()) {
            entry.fsm.stop();
        }
    }

    // -----------------------------------------------------------------------
    // Execution
    // -----------------------------------------------------------------------

    /**
     * Calls {@link EnumStateMachine#execute()} on every registered subsystem
     * in registration order.
     *
     * @return {@code true} if <em>any</em> subsystem transitioned during this call
     */
    public boolean executeAll() {
        boolean anyTransitioned = false;
        for (SubsystemEntry entry : subsystems.values()) {
            entry.lastTransitioned = entry.fsm.execute();
            anyTransitioned |= entry.lastTransitioned;
        }
        return anyTransitioned;
    }

    // -----------------------------------------------------------------------
    // Emergency stop
    // -----------------------------------------------------------------------

    /**
     * Triggers the emergency stop on every subsystem that is a
     * {@link RoboticsStateMachine}.
     */
    public void triggerGlobalEmergencyStop() {
        for (SubsystemEntry entry : subsystems.values()) {
            if (entry.fsm instanceof RoboticsStateMachine) {
                ((RoboticsStateMachine<?>) entry.fsm).triggerEmergencyStop();
            }
        }
    }

    // -----------------------------------------------------------------------
    // Queries
    // -----------------------------------------------------------------------

    /** @return the number of registered subsystems */
    public int size() {
        return subsystems.size();
    }

    /** @return an unmodifiable view of all registered subsystem entries */
    public List<SubsystemEntry> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(subsystems.values()));
    }

    /**
     * Prints a one-line status summary of all subsystems to {@link System#out}.
     */
    public void printStatus() {
        System.out.println("=== SubsystemManager status ===");
        for (SubsystemEntry entry : subsystems.values()) {
            System.out.printf("  %-20s  state=%-20s  started=%b%n",
                    entry.getName(),
                    entry.fsm.getActiveStateName(),
                    entry.fsm.isStarted());
        }
    }
}
