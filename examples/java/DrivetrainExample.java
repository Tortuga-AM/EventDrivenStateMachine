package examples;

import com.tortuga.statemachine.Action;
import com.tortuga.statemachine.RoboticsStateMachine;
import com.tortuga.statemachine.SubsystemManager;
import com.tortuga.statemachine.annotation.RobotStateConfig;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Drivetrain Example — demonstrates a differential-drive robot using
 * {@link RoboticsStateMachine} with velocity setpoints embedded in enum constants.
 *
 * <p>Each {@code DriveState} constant carries {@code leftRpm} and {@code rightRpm}
 * setpoints that the controller applies directly — no external map or switch statement
 * required.  A second {@link RoboticsStateMachine} manages the onboard LEDs as a
 * separate subsystem.  Both are coordinated through a {@link SubsystemManager}.
 *
 * <p>Key robotics features demonstrated:
 * <ul>
 *   <li>Enum constants carry numeric setpoints (velocity, turn rate).</li>
 *   <li>{@link RoboticsStateMachine#addEmergencyTransition} — obstacle sensor
 *       triggers e-stop from any drive state.</li>
 *   <li>Robot is held in IDLE while initialization runs.</li>
 *   <li>Telemetry listener logs every transition with the new velocity setpoints.</li>
 *   <li>IEC {@link com.tortuga.statemachine.Action.Type#N} action drives a
 *       {@code motorEnabled} flag while in motion states.</li>
 *   <li>{@link SubsystemManager#triggerGlobalEmergencyStop()} stops all subsystems.</li>
 * </ul>
 *
 * <pre>
 * Drive state diagram:
 *
 *   [IDLE]---enable--->[FORWARD (min 300ms)]---turnSignal--->[TURN_LEFT]---doneSignal--->[FORWARD]
 *                                                  |
 *                                              stopSignal
 *                                                  |
 *                                              [IDLE]
 *
 *   Any state ---obstacle---> [FAULT]
 * </pre>
 */
public class DrivetrainExample {

    // ------------------------------------------------------------------
    // Drive enum — velocity setpoints in RPM embedded per-constant
    // ------------------------------------------------------------------

    public enum DriveState {

        @RobotStateConfig(description = "Motors stopped, robot stationary")
        IDLE(0, 0),

        @RobotStateConfig(description = "Full-speed forward", minTimeMs = 300)
        FORWARD(500, 500),

        @RobotStateConfig(description = "Point turn left — right motor drives", minTimeMs = 200)
        TURN_LEFT(-200, 200),

        @RobotStateConfig(description = "Point turn right — left motor drives", minTimeMs = 200)
        TURN_RIGHT(200, -200),

        @RobotStateConfig(description = "Reverse at half speed", minTimeMs = 300)
        REVERSE(-300, -300),

        @RobotStateConfig(description = "Emergency stop", isEmergencyState = true)
        FAULT(0, 0);

        /** Left and right motor velocity setpoints in RPM. */
        public final double leftRpm;
        public final double rightRpm;

        DriveState(double left, double right) {
            this.leftRpm = left;
            this.rightRpm = right;
        }
    }

    // ------------------------------------------------------------------
    // LED indicator enum
    // ------------------------------------------------------------------

    public enum LedState {

        @RobotStateConfig(description = "All LEDs off")
        OFF,

        @RobotStateConfig(description = "Green — robot active")
        GREEN,

        @RobotStateConfig(description = "Yellow — manoeuvring")
        YELLOW,

        @RobotStateConfig(description = "Red — fault / stopped", isEmergencyState = true)
        RED;
    }

    // ------------------------------------------------------------------
    // Input signals (simulated)
    // ------------------------------------------------------------------

    private static final AtomicBoolean enableSignal   = new AtomicBoolean(false);
    private static final AtomicBoolean stopSignal     = new AtomicBoolean(false);
    private static final AtomicBoolean turnLeftSig    = new AtomicBoolean(false);
    private static final AtomicBoolean doneTurnSig    = new AtomicBoolean(false);
    private static final AtomicBoolean reverseSig     = new AtomicBoolean(false);
    private static final AtomicBoolean doneReverseSig = new AtomicBoolean(false);
    private static final AtomicBoolean obstacleSensor = new AtomicBoolean(false);

    // ------------------------------------------------------------------
    // Output signals
    // ------------------------------------------------------------------

    private static final AtomicBoolean motorEnabled = new AtomicBoolean(false);

    // ------------------------------------------------------------------
    // State machine setup
    // ------------------------------------------------------------------

    private static RoboticsStateMachine<DriveState> driveFsm;
    private static RoboticsStateMachine<LedState>   ledFsm;

    private static void setupDrivetrain() {
        driveFsm = new RoboticsStateMachine<>(DriveState.class);

        // Telemetry — log new velocity setpoints on every transition
        driveFsm.addTransitionListener((from, to, ts) ->
                System.out.printf("[DRIVE] %-12s → %-12s  L=%-6.0f rpm  R=%-6.0f rpm%n",
                        from, to, to.leftRpm, to.rightRpm));

        // Emergency trigger: obstacle sensor trips from any state
        driveFsm.addEmergencyTransition(obstacleSensor::get);

        // State configuration — callbacks read setpoints from the enum constant
        driveFsm.configure(DriveState.IDLE)
                .onEnter(() -> applyMotorSpeeds(DriveState.IDLE))
                .transitionTo(DriveState.FORWARD, enableSignal);

        driveFsm.configure(DriveState.FORWARD)
                .onEnter(() -> applyMotorSpeeds(DriveState.FORWARD))
                .action(Action.Type.N, motorEnabled)     // motor-enabled flag is true while in motion
                .transitionTo(DriveState.TURN_LEFT,  turnLeftSig)
                .transitionTo(DriveState.REVERSE,    reverseSig)
                .transitionTo(DriveState.IDLE,       stopSignal);

        driveFsm.configure(DriveState.TURN_LEFT)
                .onEnter(() -> applyMotorSpeeds(DriveState.TURN_LEFT))
                .action(Action.Type.N, motorEnabled)
                .transitionTo(DriveState.FORWARD, doneTurnSig);

        driveFsm.configure(DriveState.TURN_RIGHT)
                .onEnter(() -> applyMotorSpeeds(DriveState.TURN_RIGHT))
                .action(Action.Type.N, motorEnabled)
                .transitionTo(DriveState.FORWARD, doneTurnSig);

        driveFsm.configure(DriveState.REVERSE)
                .onEnter(() -> applyMotorSpeeds(DriveState.REVERSE))
                .action(Action.Type.N, motorEnabled)
                .transitionTo(DriveState.FORWARD, doneReverseSig);

        driveFsm.configure(DriveState.FAULT)
                .onEnter(() -> {
                    applyMotorSpeeds(DriveState.FAULT);
                    System.out.println("[DRIVE] E-STOP — motors halted!");
                });

        driveFsm.setInitialState(DriveState.IDLE);
        // Hold disabled until initialization is complete (simulated below)
        driveFsm.setEnabled(false);
        driveFsm.start();
    }

    private static void setupLeds() {
        ledFsm = new RoboticsStateMachine<>(LedState.class);

        ledFsm.configure(LedState.OFF)
                .onEnter(() -> printLed(LedState.OFF, "OFF"))
                .transitionTo(LedState.GREEN, enableSignal);

        ledFsm.configure(LedState.GREEN)
                .onEnter(() -> printLed(LedState.GREEN, "GREEN"))
                .transitionTo(LedState.YELLOW, () -> driveFsm.isInState(DriveState.TURN_LEFT)
                                                          || driveFsm.isInState(DriveState.TURN_RIGHT))
                .transitionTo(LedState.OFF, stopSignal);

        ledFsm.configure(LedState.YELLOW)
                .onEnter(() -> printLed(LedState.YELLOW, "YELLOW"))
                .transitionTo(LedState.GREEN, () -> driveFsm.isInState(DriveState.FORWARD));

        ledFsm.configure(LedState.RED)
                .onEnter(() -> printLed(LedState.RED, "RED *** FAULT ***"));

        ledFsm.setInitialState(LedState.OFF);
        ledFsm.start();
    }

    // ------------------------------------------------------------------
    // Simulated hardware helpers
    // ------------------------------------------------------------------

    private static void applyMotorSpeeds(DriveState state) {
        System.out.printf("[MOTORS] L=%.0f rpm  R=%.0f rpm%n", state.leftRpm, state.rightRpm);
    }

    private static void printLed(LedState state, String label) {
        System.out.println("[LED]   " + label);
    }

    // ------------------------------------------------------------------
    // Main loop
    // ------------------------------------------------------------------

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Drivetrain Example ===\n");

        setupDrivetrain();
        setupLeds();

        SubsystemManager robot = new SubsystemManager();
        robot.addSubsystem("drivetrain", driveFsm);
        robot.addSubsystem("leds",       ledFsm);
        robot.printStatus();
        System.out.println();

        long start = System.currentTimeMillis();
        long runDuration = 6_000;

        // Simulated event script (ms after start):
        //  t=500:  initialization done — enable the drive FSM
        //  t=600:  enable signal (start moving forward)
        //  t=1500: turn left signal
        //  t=2000: done turning
        //  t=3000: reverse signal
        //  t=3500: done reversing
        //  t=4200: stop signal
        //  t=5000: obstacle detected — global emergency stop

        boolean initDone = false, enableSent = false, turnSent = false,
                doneTurnSent = false, reverseSent = false, doneRevSent = false,
                stopSent = false, obstacleSent = false;

        while (System.currentTimeMillis() - start < runDuration) {
            long elapsed = System.currentTimeMillis() - start;

            if (!initDone   && elapsed >= 500)  {
                System.out.println("[SIM] Initialization complete — enabling drivetrain.\n");
                driveFsm.setEnabled(true);
                initDone = true;
            }
            if (!enableSent && elapsed >= 600)  { enableSignal.set(true);   enableSent   = true; }
            if (!turnSent   && elapsed >= 1500) { turnLeftSig.set(true);    turnSent     = true; }
            if (!doneTurnSent && elapsed >= 2000) { doneTurnSig.set(true);  doneTurnSent = true; }
            if (!reverseSent  && elapsed >= 3000) { reverseSig.set(true);   reverseSent  = true; }
            if (!doneRevSent  && elapsed >= 3500) { doneReverseSig.set(true); doneRevSent = true; }
            if (!stopSent     && elapsed >= 4200) { stopSignal.set(true);   stopSent     = true; }
            if (!obstacleSent && elapsed >= 5000) {
                System.out.println("\n[SIM] Obstacle detected! Triggering global e-stop.");
                obstacleSensor.set(true);
                obstacleSent = true;
            }

            robot.executeAll();

            // Clear momentary signals after consumption
            if (driveFsm.isInState(DriveState.FORWARD))  { enableSignal.set(false); turnLeftSig.set(false);
                                                            doneTurnSig.set(false);  doneReverseSig.set(false); }
            if (driveFsm.isInState(DriveState.IDLE))      { stopSignal.set(false); }
            if (driveFsm.isInState(DriveState.REVERSE))   { reverseSig.set(false); }
            if (driveFsm.isInState(DriveState.FAULT))     { obstacleSensor.set(false); }

            Thread.sleep(20);
        }

        System.out.println();
        robot.printStatus();
        System.out.printf("%nMotor-enabled flag: %b%n", motorEnabled.get());
        System.out.println("\n=== Example finished ===");
    }
}
