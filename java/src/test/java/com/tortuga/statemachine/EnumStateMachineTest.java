package com.tortuga.statemachine;

import com.tortuga.statemachine.annotation.RobotStateConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link EnumStateMachine}, {@link RoboticsStateMachine}, and
 * {@link SubsystemManager}.
 */
class EnumStateMachineTest {

    // ------------------------------------------------------------------
    // Simple enum for basic tests
    // ------------------------------------------------------------------

    enum SimpleState { A, B, C }

    // ------------------------------------------------------------------
    // Annotated enum (carries setpoints + timing metadata)
    // ------------------------------------------------------------------

    enum MotorState {
        @RobotStateConfig(description = "Idle", minTimeMs = 0)
        IDLE(0.0),

        @RobotStateConfig(description = "Running", minTimeMs = 100)
        RUN(1000.0),

        @RobotStateConfig(description = "Fault", isEmergencyState = true)
        FAULT(0.0);

        public final double velocityRpm;
        MotorState(double rpm) { this.velocityRpm = rpm; }
    }

    // ------------------------------------------------------------------
    // Second enum for SubsystemManager tests
    // ------------------------------------------------------------------

    enum LightState {
        OFF, ON,
        @RobotStateConfig(isEmergencyState = true) FAULT
    }

    // ------------------------------------------------------------------
    // Setup
    // ------------------------------------------------------------------

    private EnumStateMachine<SimpleState> simpleFsm;

    @BeforeEach
    void setUp() {
        simpleFsm = new EnumStateMachine<>(SimpleState.class);
    }

    // ------------------------------------------------------------------
    // EnumStateMachine — registration and initial state
    // ------------------------------------------------------------------

    @Test
    @DisplayName("All enum constants are registered automatically")
    void allConstantsRegistered() {
        assertEquals(3, simpleFsm.getStatesNumber());
    }

    @Test
    @DisplayName("First enum constant (ordinal 0) is the default initial state")
    void firstConstantIsInitialState() {
        simpleFsm.start();
        assertEquals(SimpleState.A, simpleFsm.getCurrentEnum());
    }

    @Test
    @DisplayName("setInitialState() selects a non-default starting constant")
    void setInitialStateWorks() {
        simpleFsm.setInitialState(SimpleState.C);
        simpleFsm.start();
        assertEquals(SimpleState.C, simpleFsm.getCurrentEnum());
    }

    @Test
    @DisplayName("isInState() correctly identifies the current state")
    void isInStateWorks() {
        simpleFsm.start();
        assertTrue(simpleFsm.isInState(SimpleState.A));
        assertFalse(simpleFsm.isInState(SimpleState.B));
    }

    // ------------------------------------------------------------------
    // EnumStateMachine — transitions
    // ------------------------------------------------------------------

    @Test
    @DisplayName("addTransition() with BooleanSupplier fires correctly")
    void transitionViaCondition() {
        simpleFsm.addTransition(SimpleState.A, SimpleState.B, () -> true);
        simpleFsm.start();
        assertTrue(simpleFsm.execute());
        assertEquals(SimpleState.B, simpleFsm.getCurrentEnum());
    }

    @Test
    @DisplayName("addTransition() with AtomicBoolean fires when flag is true")
    void transitionViaFlag() {
        AtomicBoolean flag = new AtomicBoolean(false);
        simpleFsm.addTransition(SimpleState.A, SimpleState.B, flag);
        simpleFsm.start();
        assertFalse(simpleFsm.execute());
        flag.set(true);
        assertTrue(simpleFsm.execute());
        assertEquals(SimpleState.B, simpleFsm.getCurrentEnum());
    }

    @Test
    @DisplayName("addTransition() with timeout fires after the specified duration")
    void transitionViaTimeout() throws InterruptedException {
        simpleFsm.addTransition(SimpleState.A, SimpleState.B, 100L);
        simpleFsm.start();
        assertFalse(simpleFsm.execute());
        Thread.sleep(150);
        assertTrue(simpleFsm.execute());
        assertEquals(SimpleState.B, simpleFsm.getCurrentEnum());
    }

    // ------------------------------------------------------------------
    // EnumStateMachine — configure() builder
    // ------------------------------------------------------------------

    @Test
    @DisplayName("configure().onEnter() callback fires on state entry")
    void configureOnEnterFires() {
        List<String> log = new ArrayList<>();
        simpleFsm.configure(SimpleState.B).onEnter(() -> log.add("entered B"));
        simpleFsm.addTransition(SimpleState.A, SimpleState.B, () -> true);
        simpleFsm.start();
        log.clear(); // ignore start() entry
        simpleFsm.execute();
        assertEquals(List.of("entered B"), log);
    }

    @Test
    @DisplayName("configure().onRun() callback fires every cycle the state is active")
    void configureOnRunFires() {
        List<String> log = new ArrayList<>();
        simpleFsm.configure(SimpleState.A).onRun(() -> log.add("run A"));
        simpleFsm.addTransition(SimpleState.A, SimpleState.A, () -> false);
        simpleFsm.start();
        log.clear();
        simpleFsm.execute();
        simpleFsm.execute();
        assertEquals(2, log.size());
    }

    @Test
    @DisplayName("configure().transitionTo() adds a transition from the configure subject")
    void configureTransitionToWorks() {
        simpleFsm.configure(SimpleState.A)
                 .transitionTo(SimpleState.C, () -> true);
        simpleFsm.start();
        simpleFsm.execute();
        assertEquals(SimpleState.C, simpleFsm.getCurrentEnum());
    }

    // ------------------------------------------------------------------
    // @RobotStateConfig — annotation-driven timing
    // ------------------------------------------------------------------

    @Test
    @DisplayName("@RobotStateConfig minTimeMs is applied to the state automatically")
    void annotationMinTimeSetsMinTime() {
        EnumStateMachine<MotorState> fsm = new EnumStateMachine<>(MotorState.class);
        State runState = fsm.getState(MotorState.RUN);
        assertEquals(100L, runState.getMinTime());
    }

    @Test
    @DisplayName("Enum constant fields (setpoints) are accessible from getCurrentEnum()")
    void enumSetpointsAccessible() {
        EnumStateMachine<MotorState> fsm = new EnumStateMachine<>(MotorState.class);
        fsm.setInitialState(MotorState.RUN);
        fsm.start();
        MotorState current = fsm.getCurrentEnum();
        assertEquals(MotorState.RUN, current);
        assertEquals(1000.0, current.velocityRpm);
    }

    // ------------------------------------------------------------------
    // forceState
    // ------------------------------------------------------------------

    @Test
    @DisplayName("forceState() immediately changes the current state")
    void forceStateChangesState() {
        simpleFsm.start();
        simpleFsm.forceState(SimpleState.C);
        assertEquals(SimpleState.C, simpleFsm.getCurrentEnum());
    }

    @Test
    @DisplayName("forceState() fires lifecycle callbacks")
    void forceStateFiresCallbacks() {
        List<String> log = new ArrayList<>();
        simpleFsm.configure(SimpleState.A).onExit(() -> log.add("exit A"));
        simpleFsm.configure(SimpleState.C).onEnter(() -> log.add("enter C"));
        simpleFsm.start();
        log.clear();
        simpleFsm.forceState(SimpleState.C);
        assertEquals(List.of("exit A", "enter C"), log);
    }

    // ------------------------------------------------------------------
    // RoboticsStateMachine — emergency state auto-detection
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Emergency state is auto-detected from @RobotStateConfig(isEmergencyState=true)")
    void emergencyStateAutoDetected() {
        RoboticsStateMachine<MotorState> fsm = new RoboticsStateMachine<>(MotorState.class);
        assertEquals(MotorState.FAULT, fsm.getEmergencyState());
    }

    @Test
    @DisplayName("triggerEmergencyStop() forces transition to the fault state")
    void triggerEmergencyStopForcesFault() {
        RoboticsStateMachine<MotorState> fsm = new RoboticsStateMachine<>(MotorState.class);
        fsm.setInitialState(MotorState.RUN);
        fsm.start();
        fsm.triggerEmergencyStop();
        assertEquals(MotorState.FAULT, fsm.getCurrentEnum());
    }

    // ------------------------------------------------------------------
    // RoboticsStateMachine — priority emergency transitions
    // ------------------------------------------------------------------

    @Test
    @DisplayName("addEmergencyTransition() fires before normal transitions")
    void emergencyTransitionHasPriority() {
        RoboticsStateMachine<MotorState> fsm = new RoboticsStateMachine<>(MotorState.class);
        AtomicBoolean normalTrigger    = new AtomicBoolean(true);
        AtomicBoolean emergencyTrigger = new AtomicBoolean(false);

        fsm.addTransition(MotorState.IDLE, MotorState.RUN, normalTrigger);
        fsm.addEmergencyTransition(emergencyTrigger::get);
        fsm.start();

        // Emergency trigger fires first: should land in FAULT, not RUN
        emergencyTrigger.set(true);
        fsm.execute();
        assertEquals(MotorState.FAULT, fsm.getCurrentEnum());
    }

    // ------------------------------------------------------------------
    // RoboticsStateMachine — enable / disable
    // ------------------------------------------------------------------

    @Test
    @DisplayName("setEnabled(false) suppresses normal transitions")
    void disabledSuppressesTransitions() {
        RoboticsStateMachine<MotorState> fsm = new RoboticsStateMachine<>(MotorState.class);
        fsm.addTransition(MotorState.IDLE, MotorState.RUN, () -> true);
        fsm.setEnabled(false);
        fsm.start();
        fsm.execute();
        assertEquals(MotorState.IDLE, fsm.getCurrentEnum());
    }

    @Test
    @DisplayName("setEnabled(true) re-enables normal transitions")
    void enabledResumesTransitions() {
        RoboticsStateMachine<MotorState> fsm = new RoboticsStateMachine<>(MotorState.class);
        fsm.addTransition(MotorState.IDLE, MotorState.RUN, () -> true);
        fsm.setEnabled(false);
        fsm.start();
        fsm.execute();
        assertEquals(MotorState.IDLE, fsm.getCurrentEnum());
        fsm.setEnabled(true);
        fsm.execute();
        assertEquals(MotorState.RUN, fsm.getCurrentEnum());
    }

    // ------------------------------------------------------------------
    // RoboticsStateMachine — TransitionListener
    // ------------------------------------------------------------------

    @Test
    @DisplayName("TransitionListener is notified with correct from/to constants")
    void transitionListenerNotified() {
        RoboticsStateMachine<MotorState> fsm = new RoboticsStateMachine<>(MotorState.class);
        List<String> log = new ArrayList<>();
        fsm.addTransitionListener((from, to, ts) -> log.add(from + "->" + to));
        fsm.addTransition(MotorState.IDLE, MotorState.RUN, () -> true);
        fsm.start();
        fsm.execute();
        assertEquals(List.of("IDLE->RUN"), log);
    }

    // ------------------------------------------------------------------
    // RoboticsStateMachine — watchdog
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Watchdog triggers emergency stop when execute() is delayed too long")
    void watchdogTriggersEmergencyStop() throws InterruptedException {
        RoboticsStateMachine<MotorState> fsm = new RoboticsStateMachine<>(MotorState.class);
        fsm.setWatchdogTimeout(100);
        fsm.start();
        fsm.execute(); // prime the last-call timer
        Thread.sleep(150);
        fsm.execute(); // watchdog fires
        assertEquals(MotorState.FAULT, fsm.getCurrentEnum());
    }

    // ------------------------------------------------------------------
    // SubsystemManager
    // ------------------------------------------------------------------

    @Test
    @DisplayName("SubsystemManager.startAll() starts all subsystems")
    void subsystemManagerStartsAll() {
        EnumStateMachine<MotorState> motor = new EnumStateMachine<>(MotorState.class);
        EnumStateMachine<LightState> light = new EnumStateMachine<>(LightState.class);

        SubsystemManager mgr = new SubsystemManager();
        mgr.addSubsystem("motor", motor);
        mgr.addSubsystem("light", light);
        mgr.startAll();

        assertTrue(motor.isStarted());
        assertTrue(light.isStarted());
    }

    @Test
    @DisplayName("SubsystemManager.executeAll() drives all subsystems and returns true on transition")
    void subsystemManagerExecutesAll() {
        EnumStateMachine<MotorState> motor = new EnumStateMachine<>(MotorState.class);
        motor.addTransition(MotorState.IDLE, MotorState.RUN, () -> true);

        EnumStateMachine<LightState> light = new EnumStateMachine<>(LightState.class);

        SubsystemManager mgr = new SubsystemManager();
        mgr.addSubsystem("motor", motor);
        mgr.addSubsystem("light", light);
        mgr.startAll();

        boolean any = mgr.executeAll();
        assertTrue(any);
        assertEquals(MotorState.RUN, motor.getCurrentEnum());
    }

    @Test
    @DisplayName("SubsystemManager.triggerGlobalEmergencyStop() stops all RoboticsStateMachines")
    void globalEmergencyStopStopsAll() {
        RoboticsStateMachine<MotorState> motor = new RoboticsStateMachine<>(MotorState.class);
        motor.setInitialState(MotorState.RUN);

        RoboticsStateMachine<LightState> light = new RoboticsStateMachine<>(LightState.class);
        light.setInitialState(LightState.ON);

        SubsystemManager mgr = new SubsystemManager();
        mgr.addSubsystem("motor", motor);
        mgr.addSubsystem("light", light);
        mgr.startAll();

        mgr.triggerGlobalEmergencyStop();
        assertEquals(MotorState.FAULT, motor.getCurrentEnum());
        assertEquals(LightState.FAULT, light.getCurrentEnum());
    }

    @Test
    @DisplayName("SubsystemManager rejects duplicate subsystem names")
    void subsystemManagerRejectsDuplicate() {
        SubsystemManager mgr = new SubsystemManager();
        mgr.addSubsystem("motor", new EnumStateMachine<>(MotorState.class));
        assertThrows(IllegalArgumentException.class,
                () -> mgr.addSubsystem("motor", new EnumStateMachine<>(MotorState.class)));
    }

    @Test
    @DisplayName("SubsystemManager.getSubsystem() retrieves by name and type")
    void subsystemManagerGetByNameAndType() {
        RoboticsStateMachine<MotorState> motor = new RoboticsStateMachine<>(MotorState.class);
        SubsystemManager mgr = new SubsystemManager();
        mgr.addSubsystem("motor", motor);
        RoboticsStateMachine<?> retrieved = mgr.getSubsystem("motor", RoboticsStateMachine.class);
        assertSame(motor, retrieved);
    }
}
