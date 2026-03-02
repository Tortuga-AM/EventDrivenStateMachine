package examples;

import com.tortuga.statemachine.State;
import com.tortuga.statemachine.StateMachine;
import com.tortuga.statemachine.annotation.OnEnter;
import com.tortuga.statemachine.annotation.OnExit;
import com.tortuga.statemachine.annotation.StateDefinition;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Blinky Example — Java port of the Arduino Blinky sketch.
 *
 * <p>Simulates a four-speed LED blinker controlled by a "next" button.
 * Each state represents a different blink interval. Pressing the button
 * (simulated here with keyboard input or an AtomicBoolean) advances to
 * the next blink rate. After 5 seconds in the fastest state, it cycles
 * back to the first state automatically via a timeout transition.
 *
 * <p>The LED state is printed to stdout in lieu of actual hardware I/O.
 *
 * <pre>
 * State diagram:
 *
 *   [Blink0]---button--->[Blink1]---button--->[Blink2]---button--->[Blink3]
 *      ^                                                               |
 *      +---------------------------5 s timeout------------------------+
 * </pre>
 */
public class BlinkyExample {

    // Blink intervals for each state (0 = LED off)
    private static final long[] BLINK_TIMES = {0, 1000, 300, 150};

    private static long blinkInterval = 0;
    private static boolean ledState = false;
    private static long lastBlinkTime = 0;

    // Simulated "next" button — toggled by the main loop
    private static final AtomicBoolean nextButton = new AtomicBoolean(false);

    // The state machine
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
        System.out.println("Entered state:  " + fsm.getActiveStateName());
        blinkInterval = BLINK_TIMES[fsm.getCurrentState().getIndex()];
        System.out.println("Blink interval: " + blinkInterval + " ms");
    }

    // -----------------------------------------------------------------------
    // State machine setup
    // -----------------------------------------------------------------------

    @StateDefinition(name = "Blink0", description = "LED off")
    private static State blink0;

    @StateDefinition(name = "Blink1", description = "Slow blink (1 s)")
    private static State blink1;

    @StateDefinition(name = "Blink2", description = "Medium blink (300 ms)")
    private static State blink2;

    @StateDefinition(name = "Blink3", description = "Fast blink (150 ms)")
    private static State blink3;

    private static void setupStateMachine() {
        blink0 = fsm.addState("Blink0", 1000L,
                BlinkyExample::onEntering, BlinkyExample::onLeaving, null);
        blink1 = fsm.addState("Blink1", 1000L,
                BlinkyExample::onEntering, BlinkyExample::onLeaving, null);
        blink2 = fsm.addState("Blink2", 1000L,
                BlinkyExample::onEntering, BlinkyExample::onLeaving, null);
        blink3 = fsm.addState("Blink3", 1000L,
                BlinkyExample::onEntering, BlinkyExample::onLeaving, null);

        // Button transitions — minimum time prevents bounce
        blink0.addTransition(blink1, nextButton);
        blink1.addTransition(blink2, nextButton);
        blink2.addTransition(blink3, nextButton);

        // Timeout transition: Blink3 resets to Blink0 after 5 seconds
        blink3.addTransition(blink0, 5000L);

        fsm.setInitialState(blink0);
        fsm.start();
    }

    // -----------------------------------------------------------------------
    // LED simulation
    // -----------------------------------------------------------------------

    private static void blink() {
        long now = System.currentTimeMillis();
        if (blinkInterval > 0 && (now - lastBlinkTime) >= blinkInterval) {
            lastBlinkTime = now;
            ledState = !ledState;
            System.out.println("  LED: " + (ledState ? "ON " : "OFF"));
        }
    }

    // -----------------------------------------------------------------------
    // Main loop
    // -----------------------------------------------------------------------

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Blinky Example ===\n");
        setupStateMachine();
        System.out.println("Active state: " + fsm.getActiveStateName() + "\n");

        // Simulate three button presses at 2-second intervals, then wait for timeout
        long startTime = System.currentTimeMillis();
        long[] buttonPressAt = {2000, 4000, 6000}; // ms after start
        int buttonIdx = 0;

        long runDuration = 16_000; // run for 16 seconds total
        while (System.currentTimeMillis() - startTime < runDuration) {
            long elapsed = System.currentTimeMillis() - startTime;

            // Simulate a momentary button press
            if (buttonIdx < buttonPressAt.length && elapsed >= buttonPressAt[buttonIdx]) {
                System.out.println("\n[Simulated button press]");
                nextButton.set(true);
                buttonIdx++;
            }

            if (fsm.execute()) {
                // Release button after successful transition
                nextButton.set(false);
                System.out.println();
            }

            blink();
            Thread.sleep(10);
        }

        System.out.println("\n=== Example finished ===");
    }
}
