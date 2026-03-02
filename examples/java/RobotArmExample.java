package examples;

import com.tortuga.statemachine.Action;
import com.tortuga.statemachine.EnumStateMachine;
import com.tortuga.statemachine.RoboticsStateMachine;
import com.tortuga.statemachine.SubsystemManager;
import com.tortuga.statemachine.annotation.RobotStateConfig;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Robot Arm Example — demonstrates enum-backed states with embedded joint setpoints.
 *
 * <p>Models a 6-axis robot arm with four named poses. Each enum constant carries
 * its own joint-angle setpoints ({@code j1}–{@code j6} in degrees) so that the
 * controller simply reads the current state's fields rather than maintaining an
 * external lookup table.
 *
 * <p>Uses a {@link RoboticsStateMachine} with:
 * <ul>
 *   <li>An emergency {@code FAULT} state that fires on an overload signal;</li>
 *   <li>A watchdog (200 ms) so a scheduler stall triggers an automatic e-stop;</li>
 *   <li>A {@link com.tortuga.statemachine.TransitionListener} for telemetry.</li>
 * </ul>
 *
 * <p>The arm is managed alongside a simulated gripper FSM through a
 * {@link SubsystemManager} to show how multiple subsystems coordinate.
 *
 * <pre>
 * Arm state diagram:
 *
 *   [HOME]---pickReady--->[APPROACH]---atPick--->[PICK]---pickDone--->[PLACE]---placeDone--->[HOME]
 *
 *   Any state ---overload---> [FAULT]
 * </pre>
 */
public class RobotArmExample {

    // ------------------------------------------------------------------
    // Arm joint-angle setpoints (degrees) embedded directly in the enum.
    // Each constant IS its own configuration — no external map needed.
    // ------------------------------------------------------------------

    public enum ArmState {

        @RobotStateConfig(description = "Safe home — all joints at zero", minTimeMs = 300)
        HOME(0, 0, 0, 0, 0, 0),

        @RobotStateConfig(description = "Approach the pick position", minTimeMs = 200)
        APPROACH(30, -20, 45, 0, 15, 0),

        @RobotStateConfig(description = "Grip the object", minTimeMs = 500)
        PICK(45, -30, 90, 0, 30, 180),

        @RobotStateConfig(description = "Place the object at target", minTimeMs = 500)
        PLACE(90, -45, 60, 0, 20, 90),

        @RobotStateConfig(description = "Emergency stop — hold current position",
                isEmergencyState = true)
        FAULT(0, 0, 0, 0, 0, 0);

        /** Joint angles in degrees for joints 1–6. */
        public final double j1, j2, j3, j4, j5, j6;

        ArmState(double j1, double j2, double j3, double j4, double j5, double j6) {
            this.j1 = j1; this.j2 = j2; this.j3 = j3;
            this.j4 = j4; this.j5 = j5; this.j6 = j6;
        }
    }

    // ------------------------------------------------------------------
    // Gripper enum — carries grip-force setpoint
    // ------------------------------------------------------------------

    public enum GripperState {

        @RobotStateConfig(description = "Gripper open")
        OPEN(0),

        @RobotStateConfig(description = "Gripper closing", minTimeMs = 200)
        CLOSING(5),

        @RobotStateConfig(description = "Gripper gripping at setpoint", minTimeMs = 300)
        GRIPPING(30),

        @RobotStateConfig(description = "Gripper fault", isEmergencyState = true)
        FAULT(0);

        /** Grip force setpoint in Newtons. */
        public final double forceNewtons;

        GripperState(double force) { this.forceNewtons = force; }
    }

    // ------------------------------------------------------------------
    // Input signals (simulated)
    // ------------------------------------------------------------------

    private static final AtomicBoolean pickReady  = new AtomicBoolean(false);
    private static final AtomicBoolean atPick     = new AtomicBoolean(false);
    private static final AtomicBoolean pickDone   = new AtomicBoolean(false);
    private static final AtomicBoolean placeDone  = new AtomicBoolean(false);
    private static final AtomicBoolean overload   = new AtomicBoolean(false);
    private static final AtomicBoolean gripClose  = new AtomicBoolean(false);

    // ------------------------------------------------------------------
    // Output signals
    // ------------------------------------------------------------------

    private static final AtomicBoolean jointsBusy = new AtomicBoolean(false);

    // ------------------------------------------------------------------
    // State machine setup
    // ------------------------------------------------------------------

    private static RoboticsStateMachine<ArmState> armFsm;
    private static RoboticsStateMachine<GripperState> gripperFsm;

    private static void setupArm() {
        armFsm = new RoboticsStateMachine<>(ArmState.class);

        // Telemetry listener
        armFsm.addTransitionListener((from, to, ts) ->
                System.out.printf("[ARM TELEMETRY] %s → %s  (j1=%.0f° j2=%.0f° j3=%.0f°)%n",
                        from, to, to.j1, to.j2, to.j3));

        // Watchdog: trigger FAULT if execute() not called within 200 ms
        armFsm.setWatchdogTimeout(200);

        // Emergency trigger: overload sensor fires from any state
        armFsm.addEmergencyTransition(overload::get);

        // State callbacks — the controller reads joint setpoints from the enum constant itself
        armFsm.configure(ArmState.HOME)
                .onEnter(() -> moveArm(ArmState.HOME))
                .onRun(() -> waitForJoints(ArmState.HOME))
                .transitionTo(ArmState.APPROACH, pickReady);

        armFsm.configure(ArmState.APPROACH)
                .onEnter(() -> moveArm(ArmState.APPROACH))
                .transitionTo(ArmState.PICK, atPick);

        armFsm.configure(ArmState.PICK)
                .onEnter(() -> moveArm(ArmState.PICK))
                .action(Action.Type.N, jointsBusy)   // mark joints busy while picking
                .transitionTo(ArmState.PLACE, pickDone);

        armFsm.configure(ArmState.PLACE)
                .onEnter(() -> moveArm(ArmState.PLACE))
                .transitionTo(ArmState.HOME, placeDone);

        armFsm.configure(ArmState.FAULT)
                .onEnter(() -> System.out.println("[ARM] Emergency stop! Holding position."));

        armFsm.setInitialState(ArmState.HOME);
        armFsm.start();
    }

    private static void setupGripper() {
        gripperFsm = new RoboticsStateMachine<>(GripperState.class);

        gripperFsm.addTransitionListener((from, to, ts) ->
                System.out.printf("[GRIPPER TELEMETRY] %s → %s  (force=%.0f N)%n",
                        from, to, to.forceNewtons));

        gripperFsm.configure(GripperState.OPEN)
                .onEnter(() -> System.out.println("[GRIPPER] Opening..."))
                .transitionTo(GripperState.CLOSING, gripClose);

        gripperFsm.configure(GripperState.CLOSING)
                .onEnter(() -> System.out.println("[GRIPPER] Closing..."))
                .transitionTo(GripperState.GRIPPING, 300L);

        gripperFsm.configure(GripperState.GRIPPING)
                .onEnter(() -> System.out.println("[GRIPPER] Gripping at "
                        + GripperState.GRIPPING.forceNewtons + " N"));

        gripperFsm.setInitialState(GripperState.OPEN);
        gripperFsm.start();
    }

    // ------------------------------------------------------------------
    // Simulated hardware helpers
    // ------------------------------------------------------------------

    private static void moveArm(ArmState target) {
        System.out.printf("[ARM] Moving to %s: J1=%.0f° J2=%.0f° J3=%.0f° J4=%.0f° J5=%.0f° J6=%.0f°%n",
                target, target.j1, target.j2, target.j3, target.j4, target.j5, target.j6);
    }

    private static void waitForJoints(ArmState target) {
        // In a real system: poll encoder feedback here
    }

    // ------------------------------------------------------------------
    // Main loop
    // ------------------------------------------------------------------

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Robot Arm Example ===\n");

        setupArm();
        setupGripper();

        // Combine subsystems under a single manager
        SubsystemManager robot = new SubsystemManager();
        robot.addSubsystem("arm",     armFsm);
        robot.addSubsystem("gripper", gripperFsm);

        robot.printStatus();
        System.out.println();

        long start = System.currentTimeMillis();

        // Event script (ms after start → signal)
        // t=500:  pickReady (arm leaves HOME)
        // t=1200: atPick (arm reaches PICK position)
        // t=1400: gripClose (gripper starts closing)
        // t=1800: pickDone (arm moves to PLACE)
        // t=2800: placeDone (arm returns HOME)
        // t=3500: overload → triggers FAULT on both subsystems
        long runDuration = 5_000;
        boolean pickReadySent = false, atPickSent = false, gripCloseSent = false,
                pickDoneSent = false, placeDoneSent = false, overloadSent = false;

        while (System.currentTimeMillis() - start < runDuration) {
            long elapsed = System.currentTimeMillis() - start;

            if (!pickReadySent  && elapsed >= 500)  { pickReady.set(true);  pickReadySent  = true; }
            if (!atPickSent     && elapsed >= 1200) { atPick.set(true);     atPickSent     = true; }
            if (!gripCloseSent  && elapsed >= 1400) { gripClose.set(true);  gripCloseSent  = true; }
            if (!pickDoneSent   && elapsed >= 1800) { pickDone.set(true);   pickDoneSent   = true; }
            if (!placeDoneSent  && elapsed >= 2800) { placeDone.set(true);  placeDoneSent  = true; }
            if (!overloadSent   && elapsed >= 3500) {
                System.out.println("\n[SIM] Overload detected! Triggering global emergency stop.");
                overload.set(true);
                overloadSent = true;
            }

            boolean any = robot.executeAll();

            // Clear momentary signals after they are consumed
            if (armFsm.getCurrentEnum() != ArmState.HOME)    pickReady.set(false);
            if (armFsm.getCurrentEnum() == ArmState.PICK)    { atPick.set(false); }
            if (armFsm.getCurrentEnum() == ArmState.PLACE)   { pickDone.set(false); }
            if (armFsm.getCurrentEnum() == ArmState.HOME)    { placeDone.set(false); }

            Thread.sleep(20);
        }

        System.out.println();
        robot.printStatus();
        System.out.println("\n=== Example finished ===");
    }
}
