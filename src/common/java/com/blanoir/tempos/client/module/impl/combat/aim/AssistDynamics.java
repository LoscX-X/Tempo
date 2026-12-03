package com.blanoir.tempos.client.module.impl.combat.aim;

import com.blanoir.tempos.client.utils.rotation.Rotation;

import java.util.Random;

import net.minecraft.world.phys.Vec3;

/**
 * Continuous aim dynamics adapted from openslinky aim_assist.cpp and util/random.hpp at
 * bc954c537f65d07662fab4f93cd414815885f020.
 */
final class AssistDynamics {
    enum Mode {
        REGULAR,
        LINEAR,
        SILENT
    }

    record Delta(double yaw, double pitch) {}

    private static final Delta NO_MOVEMENT = new Delta(0.0D, 0.0D);
    private static final double MAX_FRAME_SECONDS = .05D;

    private static final int[] PERLIN_PERMUTATION = {
        151, 160, 137, 91, 90, 15, 131, 13, 201, 95, 96, 53, 194, 233, 7, 225,
        140, 36, 103, 30, 69, 142, 8, 99, 37, 240, 21, 10, 23, 190, 6, 148,
        247, 120, 234, 75, 0, 26, 197, 62, 94, 252, 219, 203, 117, 35, 11, 32,
        57, 177, 33, 88, 237, 149, 56, 87, 174, 20, 125, 136, 171, 168, 68, 175,
        74, 165, 71, 134, 139, 48, 27, 166, 77, 146, 158, 231, 83, 111, 229, 122,
        60, 211, 133, 230, 220, 105, 92, 41, 55, 46, 245, 40, 244, 102, 143, 54,
        65, 25, 63, 161, 1, 216, 80, 73, 209, 76, 132, 187, 208, 89, 18, 169,
        200, 196, 135, 130, 116, 188, 159, 86, 164, 100, 109, 198, 173, 186, 3, 64,
        52, 217, 226, 250, 124, 123, 5, 202, 38, 147, 118, 126, 255, 82, 85, 212,
        207, 206, 59, 227, 47, 16, 58, 17, 182, 189, 28, 42, 223, 183, 170, 213,
        119, 248, 152, 2, 44, 154, 163, 70, 221, 153, 101, 155, 167, 43, 172, 9,
        129, 22, 39, 253, 19, 98, 108, 110, 79, 113, 224, 232, 178, 185, 112, 104,
        218, 246, 97, 228, 251, 34, 242, 193, 238, 210, 144, 12, 191, 179, 162, 241,
        81, 51, 145, 235, 249, 14, 239, 107, 49, 192, 214, 31, 181, 199, 106, 157,
        184, 84, 204, 176, 115, 121, 50, 45, 127, 4, 150, 254, 138, 236, 205, 93,
        222, 114, 67, 29, 24, 72, 243, 141, 128, 195, 78, 66, 215, 61, 156, 180,
    };

    private final Random random = new Random();
    private final DriftNoise yawDamping = new DriftNoise(random);
    private final DriftNoise pitchJitter = new DriftNoise(random);
    private final DriftNoise horizontalRate = new DriftNoise(random);
    private final DriftNoise verticalRate = new DriftNoise(random);
    private final DriftNoise globalRate = new DriftNoise(random);

    Rotation step(
            Mode mode,
            Rotation current,
            Rotation desired,
            double horizontalSpeed,
            double verticalSpeed,
            double minFovHalfAngle,
            double randomizationFraction,
            double dtSeconds,
            double nowSeconds,
            double mouseYawBudget,
            double mousePitchBudget,
            boolean requireMouseMoved) {
        Delta delta =
                stepDelta(
                        mode,
                        current,
                        desired,
                        horizontalSpeed,
                        verticalSpeed,
                        minFovHalfAngle,
                        randomizationFraction,
                        dtSeconds,
                        nowSeconds,
                        mouseYawBudget,
                        mousePitchBudget,
                        requireMouseMoved);
        if (delta.yaw() == 0.0D && delta.pitch() == 0.0D) {
            return current;
        }
        return new Rotation(
                (float) (current.yaw() + delta.yaw()),
                (float) (current.pitch() + delta.pitch()));
    }

    /** Preserves small deltas until the caller accumulates and quantizes them. */
    Delta stepDelta(
            Mode mode,
            Rotation current,
            Rotation desired,
            double horizontalSpeed,
            double verticalSpeed,
            double minFovHalfAngle,
            double randomizationFraction,
            double dtSeconds,
            double nowSeconds,
            double mouseYawBudget,
            double mousePitchBudget,
            boolean requireMouseMoved) {
        if (mode == null
                || !finite(current)
                || !finite(desired)
                || !Double.isFinite(horizontalSpeed)
                || !Double.isFinite(verticalSpeed)
                || !Double.isFinite(minFovHalfAngle)
                || !Double.isFinite(randomizationFraction)
                || !Double.isFinite(dtSeconds)
                || dtSeconds <= 0.0D
                || !Double.isFinite(nowSeconds)) {
            return NO_MOVEMENT;
        }

        boolean limitToMouse = mode != Mode.SILENT && requireMouseMoved;
        if (limitToMouse
                && (!Double.isFinite(mouseYawBudget) || !Double.isFinite(mousePitchBudget))) {
            return NO_MOVEMENT;
        }

        double horizontal = clamp(horizontalSpeed, 0.0D, 30.0D);
        double vertical = clamp(verticalSpeed, 0.0D, 30.0D);
        if (mode == Mode.SILENT) {
            horizontal = Math.max(5.0D, horizontal);
            vertical = Math.max(5.0D, vertical);
        }
        if (horizontal == 0.0D && vertical == 0.0D) {
            return NO_MOVEMENT;
        }

        double dt = Math.min(dtSeconds, MAX_FRAME_SECONDS);
        double randomization = clamp(randomizationFraction, 0.0D, 1.0D);
        double deadZone = clamp(minFovHalfAngle, 0.0D, 180.0D);
        double yawError =
                removeDeadZone(wrapDegrees(desired.yaw() - (double) current.yaw()), deadZone);
        double pitchError = removeDeadZone(desired.pitch() - (double) current.pitch(), deadZone);

        double yawNormalized =
                Math.min(
                        Math.abs(yawError) / yawDamping.sample(40.0D, 120.0D, 5.0D, nowSeconds),
                        1.0D);
        pitchError *= 1.0D - yawNormalized * randomization;

        double global = globalRate.sample(.95D, 1.05D, 60.0D, nowSeconds);
        double yawStep =
                horizontal > 0.0D
                        ? axisStep(
                                mode,
                                yawError,
                                rate(horizontal, horizontalRate, nowSeconds),
                                global,
                                dt)
                        : 0.0D;
        double pitchStep =
                vertical > 0.0D
                        ? axisStep(
                                mode,
                                pitchError,
                                rate(vertical, verticalRate, nowSeconds),
                                global,
                                dt)
                        : 0.0D;

        // The source adds horizontal-turn jitter even when vertical tracking speed is zero.
        double amplitude = randomization * Math.abs(yawStep) * .1D;
        pitchStep += pitchJitter.sample(-amplitude, amplitude, 1.0D, nowSeconds);

        if (limitToMouse) {
            double yawBudget = Math.max(0.0D, mouseYawBudget);
            double pitchBudget = Math.max(0.0D, mousePitchBudget);
            yawStep = clamp(yawStep, -yawBudget, yawBudget);
            pitchStep = clamp(pitchStep, -pitchBudget, pitchBudget);
        }

        if (yawStep == 0.0D && pitchStep == 0.0D) {
            return NO_MOVEMENT;
        }
        return new Delta(
                yawStep, clamp(pitchStep, -90.0D - current.pitch(), 90.0D - current.pitch()));
    }

    static Vec3 multipointNoise(
            Vec3 eye, Vec3 point, double distance, double randomizationFraction) {
        if (!finite(eye)
                || !finite(point)
                || !Double.isFinite(distance)
                || distance < 0.0D
                || !Double.isFinite(randomizationFraction)) {
            return point;
        }
        double strength = clamp(randomizationFraction, 0.0D, 1.0D);
        if (strength == 0.0D) {
            return point;
        }
        if (distance < 3.5D) {
            strength *= distance / 3.5D * .9D + .1D;
        }

        double base = (eye.x + eye.y + eye.z + point.x + point.y + point.z) * .1D;
        if (!Double.isFinite(base)) {
            return point;
        }
        double scale = strength * .5D;
        return point.add(
                perlin(base) * scale,
                perlin(base + 10000.0D) * scale,
                perlin(base + 20000.0D) * scale);
    }

    void reset() {
        yawDamping.reset();
        pitchJitter.reset();
        horizontalRate.reset();
        verticalRate.reset();
        globalRate.reset();
    }

    private static double rate(double speed, DriftNoise drift, double nowSeconds) {
        if (speed > 29.99D) {
            return Double.POSITIVE_INFINITY;
        }
        double half = speed * .5D;
        return drift.sample(.9D, 1.1D, 1.0D, nowSeconds) * half * half;
    }

    private static double axisStep(
            Mode mode, double error, double rate, double global, double dt) {
        if (error == 0.0D) {
            return 0.0D;
        }
        double magnitude =
                mode == Mode.LINEAR
                        ? rate * 5.0D * global * dt
                        : rate * Math.abs(error) * global * dt;
        return Math.copySign(Math.min(Math.abs(error), magnitude), error);
    }

    private static double removeDeadZone(double error, double deadZone) {
        return Math.copySign(Math.max(0.0D, Math.abs(error) - deadZone), error);
    }

    private static double wrapDegrees(double angle) {
        double wrapped = angle % 360.0D;
        if (wrapped >= 180.0D) {
            return wrapped - 360.0D;
        }
        return wrapped < -180.0D ? wrapped + 360.0D : wrapped;
    }

    private static double perlin(double position) {
        double lattice = Math.floor(position);
        double fraction = position - lattice;
        int index = ((int) (lattice % 256.0D)) & 255;
        int first = PERLIN_PERMUTATION[index];
        int second = PERLIN_PERMUTATION[(index + 1) & 255];

        double firstGradient = (first & 7) + 1;
        double secondGradient = (second & 7) + 1;
        if ((first & 8) != 0) {
            firstGradient = -firstGradient;
        }
        if ((second & 8) != 0) {
            secondGradient = -secondGradient;
        }
        double fade =
                ((6.0D * fraction - 15.0D) * fraction + 10.0D)
                        * fraction
                        * fraction
                        * fraction;
        double left = fraction * firstGradient;
        double right = (fraction - 1.0D) * secondGradient;
        return (left + (right - left) * fade) * .18799999356269836D;
    }

    private static boolean finite(Rotation rotation) {
        return rotation != null
                && Float.isFinite(rotation.yaw())
                && Float.isFinite(rotation.pitch());
    }

    private static boolean finite(Vec3 vector) {
        return vector != null
                && Double.isFinite(vector.x)
                && Double.isFinite(vector.y)
                && Double.isFinite(vector.z);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static final class DriftNoise {
        private final Random random;
        private boolean initialized;
        private double periodStart;
        private double previous;
        private double next;

        private DriftNoise(Random random) {
            this.random = random;
        }

        private double sample(double min, double max, double periodSeconds, double nowSeconds) {
            if (!initialized || nowSeconds < periodStart) {
                previous = random.nextDouble();
                chooseNext();
                periodStart = nowSeconds;
                initialized = true;
            } else if (nowSeconds - periodStart > periodSeconds) {
                previous = next;
                chooseNext();
                periodStart = nowSeconds;
            }
            double alpha = clamp((nowSeconds - periodStart) / periodSeconds, 0.0D, 1.0D);
            double unit = previous + (next - previous) * alpha;
            return min + (max - min) * unit;
        }

        private void chooseNext() {
            do {
                next = random.nextDouble();
            } while (Math.abs(previous - next) < .2D);
        }

        private void reset() {
            initialized = false;
            periodStart = 0.0D;
            previous = 0.0D;
            next = 0.0D;
        }
    }
}
