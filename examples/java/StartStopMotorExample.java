package examples;

import com.tortuga.statemachine.Action;
import com.tortuga.statemachine.State;
import com.tortuga.statemachine.StateMachine;
import com.tortuga.statemachine.annotation.OnEnter;
import com.tortuga.statemachine.annotation.OnExit;
import com.tortuga.statemachine.annotation.StateDefinition;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * StartStopMotor Example — Java port of the Arduino StartStopMotor sketch.
 *
 * <p>Models a simple motor controller with three states:
 * <ul>
 *   <li><b>IDLE</b>  — waiting for a start signal</li>
 *   <li><b>RUN</b>   — motor running; transitions to STOP on stop signal
 *                       (minimum run time of 5 s prevents premature shutdown)</li>
 *   <li><b>STOP</b>  — motor stopping; automatically returns to IDLE after 1 s</li>
 * </ul>
 *
 * <p>The motor output ({@code outMotor}) is controlled by IEC-style
 * {@link Action} qualifiers rather than callback logic:
 * <ul>
 *   <li>RUN state: {@code Action.Type.S} — sets motor output to {@code true}</li>
 *   <li>STOP state: {@code Action.Type.R} — resets motor output to {@code false}</li>
 * </ul>
 *
 * <pre>
 * State diagram:
 *
 *   [IDLE]---inStart--->[RUN (min 5 s)]---inStop--->[STOP]---1 s--->[IDLE]
 * </pre>
 */
public class StartStopMotorExample {

    // Input signals
    private static final AtomicBoolean inStart = new AtomicBoolean(false);
    private static final AtomicBoolean inStop  = new AtomicBoolean(false);

    // Output signal
    private static final AtomicBoolean outMotor = new AtomicBoolean(false);

    // State machine
    private static final StateMachine fsm = new StateMachine();

    // -----------------------------------------------------------------------
    // Lifecycle callbacks
    // -----------------------------------------------------------------------

    @OnExit
    private static void onLeaving() {
        System.out.println("Leaving state: " + fsm.getActiveStateName());
    }

    @OnEnter
    private static void onEntering() {
        System.out.println("Entered state: " + fsm.getActiveStateName());
    }

    // -----------------------------------------------------------------------
    // State machine setup
    // -----------------------------------------------------------------------

    @StateDefinition(name = "IDLE",  description = "Waiting for start signal")
    private static State stIdle;

    @StateDefinition(name = "RUN",   description = "Motor running (min 5 s)")
    private static State stRun;

    @StateDefinition(name = "STOP",  description = "Motor stopping (1 s cooldown)")
    private static State stStop;

    private static void setupStateMachine() {
        stIdle = fsm.addState("IDLE", StartStopMotorExample::onEntering,
                                      StartStopMotorExample::onLeaving, null);
        stRun  = fsm.addState("RUN",  5000L,
                              StartStopMotorExample::onEntering,
                              StartStopMotorExample::onLeaving, null);
        stStop = fsm.addState("STOP", 1000L,
                              StartStopMotorExample::onEntering,
                              StartStopMotorExample::onLeaving, null);

        // Transitions
        stIdle.addTransition(stRun,  inStart);
        stRun .addTransition(stStop, inStop);
        stStop.addTransition(stIdle, 1000L);

        // IEC-style actions — no callback code required to drive the output
        stRun .addAction(Action.Type.S, outMotor); // SET motor on RUN entry
        stStop.addAction(Action.Type.R, outMotor); // RESET motor on STOP entry

        fsm.setInitialState(stIdle);
        fsm.start();
    }

    // -----------------------------------------------------------------------
    // Main loop
    // -----------------------------------------------------------------------

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== StartStopMotor Example ===\n");
        setupStateMachine();
        System.out.println("Active state: " + fsm.getActiveStateName() + "\n");

        long startTime = System.currentTimeMillis();

        // Event script: start at t=1 s, stop at t=7 s
        boolean startSent = false;
        boolean stopSent  = false;

        long runDuration = 12_000;
        while (System.currentTimeMillis() - startTime < runDuration) {
            long elapsed = System.currentTimeMillis() - startTime;

            // Simulate start button press at t = 1 s
            if (!startSent && elapsed >= 1000 && !outMotor.get()) {
                System.out.println("\n[Simulated START button press]");
                inStart.set(true);
                startSent = true;
            }

            // Simulate stop button press at t = 7 s
            if (!stopSent && elapsed >= 7000 && outMotor.get()) {
                System.out.println("\n[Simulated STOP button press]");
                inStop.set(true);
                stopSent = true;
            }

            if (fsm.execute()) {
                // Clear momentary signals after transition
                inStart.set(false);
                inStop.set(false);
                System.out.println("  Motor output: " + outMotor.get() + "\n");
            }

            Thread.sleep(50);
        }

        System.out.println("\n=== Example finished ===");
    }
}
