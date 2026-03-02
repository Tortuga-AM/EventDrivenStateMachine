package com.tortuga.statemachine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the EventDrivenStateMachine Java library.
 *
 * <p>Tests cover:
 * <ul>
 *   <li>State registration and initial state selection</li>
 *   <li>State transitions (condition callback, AtomicBoolean flag, timeout)</li>
 *   <li>Lifecycle callbacks (onEnter, onExit, onRun)</li>
 *   <li>Minimum and maximum residence times</li>
 *   <li>Action types (N, S, R, L, D, RE, FE)</li>
 *   <li>Forced state changes via {@code setCurrentState()}</li>
 *   <li>Start/stop behaviour</li>
 * </ul>
 */
class StateMachineTest {

    private StateMachine fsm;

    @BeforeEach
    void setUp() {
        fsm = new StateMachine();
    }

    // -----------------------------------------------------------------------
    // Basic state registration
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("First state added becomes the default initial state")
    void firstStateIsInitialState() {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        assertEquals(a, fsm.getCurrentState());
    }

    @Test
    @DisplayName("States are assigned sequential zero-based indices")
    void statesGetSequentialIndices() {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        State c = fsm.addState("C");
        assertEquals(0, a.getIndex());
        assertEquals(1, b.getIndex());
        assertEquals(2, c.getIndex());
    }

    @Test
    @DisplayName("getStatesNumber() returns correct count")
    void statesNumberIsCorrect() {
        fsm.addState("A");
        fsm.addState("B");
        assertEquals(2, fsm.getStatesNumber());
    }

    @Test
    @DisplayName("setInitialState() overrides the default initial state")
    void setInitialStateOverridesDefault() {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        fsm.setInitialState(b);
        assertEquals(b, fsm.getCurrentState());
    }

    // -----------------------------------------------------------------------
    // Start / stop
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("execute() returns false and performs no transition before start()")
    void executeDoesNothingBeforeStart() {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        a.addTransition(b, () -> true);
        assertFalse(fsm.execute());
        assertEquals(a, fsm.getCurrentState());
    }

    @Test
    @DisplayName("start() invokes the on-enter callback of the initial state")
    void startInvokesOnEnterCallback() {
        List<String> log = new ArrayList<>();
        State a = fsm.addState("A", () -> log.add("entered A"));
        fsm.start();
        assertEquals(List.of("entered A"), log);
    }

    @Test
    @DisplayName("execute() returns false after stop()")
    void executeDoesNothingAfterStop() {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        a.addTransition(b, () -> true);
        fsm.start();
        fsm.stop();
        assertFalse(fsm.execute());
        assertEquals(a, fsm.getCurrentState());
    }

    // -----------------------------------------------------------------------
    // Transitions — condition callback
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Transition with BooleanSupplier fires when condition returns true")
    void transitionFiresOnConditionTrue() {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        a.addTransition(b, () -> true);
        fsm.start();
        assertTrue(fsm.execute());
        assertEquals(b, fsm.getCurrentState());
    }

    @Test
    @DisplayName("Transition with BooleanSupplier does not fire when condition returns false")
    void transitionDoesNotFireWhenConditionFalse() {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        a.addTransition(b, () -> false);
        fsm.start();
        assertFalse(fsm.execute());
        assertEquals(a, fsm.getCurrentState());
    }

    // -----------------------------------------------------------------------
    // Transitions — AtomicBoolean flag
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Transition with AtomicBoolean flag fires when flag is true")
    void transitionFiresOnAtomicBooleanTrue() {
        AtomicBoolean flag = new AtomicBoolean(false);
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        a.addTransition(b, flag);
        fsm.start();

        assertFalse(fsm.execute());
        flag.set(true);
        assertTrue(fsm.execute());
        assertEquals(b, fsm.getCurrentState());
    }

    // -----------------------------------------------------------------------
    // Transitions — timeout
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Timeout transition fires after the specified duration")
    void timeoutTransitionFiresAfterDelay() throws InterruptedException {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        a.addTransition(b, 100L); // 100 ms
        fsm.start();

        assertFalse(fsm.execute());
        Thread.sleep(150);
        assertTrue(fsm.execute());
        assertEquals(b, fsm.getCurrentState());
    }

    @Test
    @DisplayName("Timeout transition does not fire before the specified duration")
    void timeoutTransitionDoesNotFireBeforeDelay() throws InterruptedException {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        a.addTransition(b, 500L);
        fsm.start();

        Thread.sleep(50);
        assertFalse(fsm.execute());
        assertEquals(a, fsm.getCurrentState());
    }

    // -----------------------------------------------------------------------
    // Lifecycle callbacks
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("onExit fires before onEnter during a transition")
    void callbackOrderIsExitThenEnter() {
        List<String> log = new ArrayList<>();
        State a = fsm.addState("A",
                () -> log.add("enter A"),
                () -> log.add("exit A"),
                null);
        State b = fsm.addState("B",
                () -> log.add("enter B"),
                null, null);
        a.addTransition(b, () -> true);
        fsm.start();
        log.clear();          // ignore start() entry
        fsm.execute();
        assertEquals(List.of("exit A", "enter B"), log);
    }

    @Test
    @DisplayName("onRun callback fires every cycle the state is active")
    void onRunCallbackFiresEachCycle() {
        List<String> log = new ArrayList<>();
        State a = fsm.addState("A", null, null, () -> log.add("run A"));
        a.addTransition(a, () -> false); // never transitions
        fsm.start();
        log.clear();
        fsm.execute();
        fsm.execute();
        assertEquals(List.of("run A", "run A"), log);
    }

    // -----------------------------------------------------------------------
    // Minimum residence time
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("State with minTime does not transition before minTime has elapsed")
    void minTimeBlocksEarlyTransition() throws InterruptedException {
        State a = fsm.addState("A", 300L, null, null, null);
        State b = fsm.addState("B");
        a.addTransition(b, () -> true);
        fsm.start();

        assertFalse(fsm.execute());
        assertEquals(a, fsm.getCurrentState());
        Thread.sleep(350);
        assertTrue(fsm.execute());
        assertEquals(b, fsm.getCurrentState());
    }

    // -----------------------------------------------------------------------
    // isTimeout
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("isTimeout() returns true once maxTime has elapsed")
    void isTimeoutReturnsTrueAfterMaxTime() throws InterruptedException {
        State a = fsm.addState("A", 0L, 100L, null, null, null);
        fsm.start();
        assertFalse(a.isTimeout());
        Thread.sleep(150);
        assertTrue(a.isTimeout());
    }

    // -----------------------------------------------------------------------
    // Actions — Type.N (Non-stored)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Action.N sets target true while state is active, false on exit")
    void actionNSetsTargetWhileActive() {
        AtomicBoolean target = new AtomicBoolean(false);
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        AtomicBoolean trigger = new AtomicBoolean(false);
        a.addTransition(b, trigger);
        a.addAction(Action.Type.N, target);

        fsm.start();
        fsm.execute(); // no transition; action runs
        assertTrue(target.get());

        trigger.set(true);
        fsm.execute(); // transition fires; action clears
        assertFalse(target.get());
    }

    // -----------------------------------------------------------------------
    // Actions — Type.S (Set)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Action.S latches target to true and does not clear it on exit")
    void actionSLatchesTargetTrue() {
        AtomicBoolean target = new AtomicBoolean(false);
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        AtomicBoolean trigger = new AtomicBoolean(false);
        a.addTransition(b, trigger);
        a.addAction(Action.Type.S, target);

        fsm.start();
        fsm.execute();
        assertTrue(target.get());

        trigger.set(true);
        fsm.execute(); // exits state A
        assertTrue(target.get()); // S is not cleared on exit
    }

    // -----------------------------------------------------------------------
    // Actions — Type.R (Reset)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Action.R latches target to false")
    void actionRLatchesTargetFalse() {
        AtomicBoolean target = new AtomicBoolean(true);
        State a = fsm.addState("A");
        a.addAction(Action.Type.R, target);
        fsm.start();
        fsm.execute();
        assertFalse(target.get());
    }

    // -----------------------------------------------------------------------
    // Actions — Type.RE (Rising Edge)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Action.RE is true only on the first execute() cycle")
    void actionREFiresOnceOnEntry() {
        AtomicBoolean target = new AtomicBoolean(false);
        State a = fsm.addState("A");
        a.addAction(Action.Type.RE, target);
        fsm.start();

        fsm.execute();
        assertTrue(target.get()); // first cycle: true

        fsm.execute();
        assertFalse(target.get()); // second cycle: false
    }

    // -----------------------------------------------------------------------
    // Actions — Type.FE (Falling Edge)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Action.FE sets target true when the state is exited")
    void actionFEFiresOnExit() {
        AtomicBoolean target = new AtomicBoolean(false);
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        AtomicBoolean trigger = new AtomicBoolean(false);
        a.addTransition(b, trigger);
        a.addAction(Action.Type.FE, target);

        fsm.start();
        fsm.execute();
        assertFalse(target.get()); // still in A

        trigger.set(true);
        fsm.execute(); // transition fires → FE fires
        assertTrue(target.get());
    }

    // -----------------------------------------------------------------------
    // Actions — Type.D (Time Delayed)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Action.D sets target true after the delay has elapsed")
    void actionDSetsTargetAfterDelay() throws InterruptedException {
        AtomicBoolean target = new AtomicBoolean(false);
        State a = fsm.addState("A");
        a.addAction(Action.Type.D, target, 100L);
        fsm.start();

        fsm.execute();
        assertFalse(target.get()); // delay not yet elapsed
        Thread.sleep(150);
        fsm.execute();
        assertTrue(target.get());
    }

    // -----------------------------------------------------------------------
    // Actions — Type.L (Time Limited)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Action.L sets target true immediately then clears it after the duration")
    void actionLClearsTargetAfterDuration() throws InterruptedException {
        AtomicBoolean target = new AtomicBoolean(false);
        State a = fsm.addState("A");
        a.addAction(Action.Type.L, target, 100L);
        fsm.start();

        fsm.execute();
        assertTrue(target.get()); // immediately true
        Thread.sleep(150);
        fsm.execute();
        assertFalse(target.get()); // cleared after duration
    }

    // -----------------------------------------------------------------------
    // Forced state change
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("setCurrentState() forces an immediate state change with callbacks")
    void setCurrentStateWithCallbacks() {
        List<String> log = new ArrayList<>();
        State a = fsm.addState("A",
                () -> log.add("enter A"),
                () -> log.add("exit A"),
                null);
        State b = fsm.addState("B",
                () -> log.add("enter B"),
                null, null);
        fsm.start();
        log.clear();
        fsm.setCurrentState(b, true, true);
        assertEquals(List.of("exit A", "enter B"), log);
        assertEquals(b, fsm.getCurrentState());
    }

    @Test
    @DisplayName("setCurrentState() without callbacks skips lifecycle hooks")
    void setCurrentStateWithoutCallbacks() {
        List<String> log = new ArrayList<>();
        State a = fsm.addState("A",
                () -> log.add("enter A"),
                () -> log.add("exit A"),
                null);
        State b = fsm.addState("B",
                () -> log.add("enter B"),
                null, null);
        fsm.start();
        log.clear();
        fsm.setCurrentState(b, false, false);
        assertTrue(log.isEmpty());
        assertEquals(b, fsm.getCurrentState());
    }

    // -----------------------------------------------------------------------
    // getActiveStateName
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("getActiveStateName() returns the name of the current state")
    void getActiveStateNameReturnsCurrentName() {
        fsm.addState("IDLE");
        fsm.start();
        assertEquals("IDLE", fsm.getActiveStateName());
    }

    @Test
    @DisplayName("isCurrentState() correctly identifies the active state")
    void isCurrentStateIdentifiesActiveState() {
        State a = fsm.addState("A");
        State b = fsm.addState("B");
        fsm.start();
        assertTrue(fsm.isCurrentState(a));
        assertFalse(fsm.isCurrentState(b));
    }

    // -----------------------------------------------------------------------
    // resetEnterTime
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("resetEnterTime() extends the effective residence time past maxTime")
    void resetEnterTimeExtendsTimeout() throws InterruptedException {
        State a = fsm.addState("A", 0L, 100L, null, null, null);
        fsm.start();
        Thread.sleep(80);
        a.resetEnterTime();
        Thread.sleep(80); // 80 ms after reset — not yet timed out
        assertFalse(a.isTimeout());
    }
}
