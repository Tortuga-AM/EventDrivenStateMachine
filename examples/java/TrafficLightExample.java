package examples;

import com.tortuga.statemachine.Action;
import com.tortuga.statemachine.State;
import com.tortuga.statemachine.StateMachine;
import com.tortuga.statemachine.annotation.OnEnter;
import com.tortuga.statemachine.annotation.OnExit;
import com.tortuga.statemachine.annotation.StateDefinition;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TrafficLight Example — Java port of the Arduino PedestrianLight sketch.
 *
 * <p>Simulates a pedestrian-crossing traffic light with four states:
 * <ul>
 *   <li><b>GREEN</b>  — vehicles have right-of-way; waits for a pedestrian call</li>
 *   <li><b>CALL</b>   — pedestrian button registered; 5 s delay before switching</li>
 *   <li><b>YELLOW</b> — warning phase; 5 s duration</li>
 *   <li><b>RED</b>    — pedestrians crossing; 10 s duration, then back to GREEN</li>
 * </ul>
 *
 * <p>Light outputs are controlled by IEC-style {@link Action} qualifiers:
 * <ul>
 *   <li>GREEN: {@code Action.Type.S} sets the green output high</li>
 *   <li>YELLOW: {@code Action.Type.R} resets green and {@code Action.Type.N} drives yellow</li>
 *   <li>RED: {@code Action.Type.N} drives the red output while the state is active</li>
 * </ul>
 *
 * <pre>
 * State diagram:
 *
 *   [GREEN]---call button--->[CALL]---5 s--->[YELLOW]---5 s--->[RED]---10 s--->[GREEN]
 * </pre>
 */
public class TrafficLightExample {

    // Timing constants (milliseconds)
    private static final long CALL_DELAY   = 5_000;
    private static final long YELLOW_TIME  = 5_000;
    private static final long RED_TIME     = 10_000;

    // Input signal
    private static final AtomicBoolean inCallButton = new AtomicBoolean(false);

    // Output signals (simulated LED states)
    private static final AtomicBoolean outRed    = new AtomicBoolean(false);
    private static final AtomicBoolean outGreen  = new AtomicBoolean(false);
    private static final AtomicBoolean outYellow = new AtomicBoolean(false);

    // State machine
    private static final StateMachine fsm = new StateMachine();

    // -----------------------------------------------------------------------
    // Lifecycle callbacks
    // -----------------------------------------------------------------------

    @OnEnter
    private static void onEnter() {
        System.out.println(fsm.getActiveStateName() + " light ON");
    }

    @OnExit
    private static void onExit() {
        System.out.println(fsm.getActiveStateName() + " light OFF\n");
    }

    private static void onEnterCall() {
        System.out.println("Call registered — please wait " + (CALL_DELAY / 1000) + " seconds.");
    }

    // -----------------------------------------------------------------------
    // State definitions
    // -----------------------------------------------------------------------

    @StateDefinition(name = "Green",  description = "Vehicles have right-of-way")
    private static State stGreen;

    @StateDefinition(name = "Call",   description = "Pedestrian call registered")
    private static State stCall;

    @StateDefinition(name = "Yellow", description = "Warning phase")
    private static State stYellow;

    @StateDefinition(name = "Red",    description = "Pedestrians crossing")
    private static State stRed;

    private static void setupStateMachine() {
        stGreen  = fsm.addState("Green",
                TrafficLightExample::onEnter, TrafficLightExample::onExit, null);
        stCall   = fsm.addState("Call",
                TrafficLightExample::onEnterCall, TrafficLightExample::onExit, null);
        stYellow = fsm.addState("Yellow",
                TrafficLightExample::onEnter, TrafficLightExample::onExit, null);
        stRed    = fsm.addState("Red",
                TrafficLightExample::onEnter, TrafficLightExample::onExit, null);

        // Transitions
        stGreen .addTransition(stCall,   inCallButton);
        stCall  .addTransition(stYellow, CALL_DELAY);
        stYellow.addTransition(stRed,    YELLOW_TIME);
        stRed   .addTransition(stGreen,  RED_TIME);

        // IEC-style output actions
        stGreen .addAction(Action.Type.S, outGreen);   // SET green on entry
        stYellow.addAction(Action.Type.R, outGreen);   // RESET green when yellow starts
        stYellow.addAction(Action.Type.N, outYellow);  // Drive yellow while active
        stRed   .addAction(Action.Type.N, outRed);     // Drive red while active

        fsm.setInitialState(stGreen);
        fsm.start();
    }

    // -----------------------------------------------------------------------
    // Helper: print light strip
    // -----------------------------------------------------------------------

    private static void printLights() {
        System.out.printf("  Lights:  RED=%-5s  YELLOW=%-5s  GREEN=%-5s%n",
                outRed.get(), outYellow.get(), outGreen.get());
    }

    // -----------------------------------------------------------------------
    // Main loop
    // -----------------------------------------------------------------------

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== TrafficLight (Pedestrian) Example ===\n");
        setupStateMachine();
        System.out.println("Active state: " + fsm.getActiveStateName() + "\n");

        long startTime = System.currentTimeMillis();
        boolean callSent = false;
        long runDuration = 40_000; // enough for a full cycle

        while (System.currentTimeMillis() - startTime < runDuration) {
            long elapsed = System.currentTimeMillis() - startTime;

            // Simulate pedestrian button press at t = 2 s
            if (!callSent && elapsed >= 2000) {
                System.out.println("\n[Simulated pedestrian button press]");
                inCallButton.set(true);
                callSent = true;
            }

            if (fsm.execute()) {
                inCallButton.set(false); // release after successful transition
                printLights();
            }

            Thread.sleep(100);
        }

        System.out.println("\n=== Example finished ===");
    }
}
