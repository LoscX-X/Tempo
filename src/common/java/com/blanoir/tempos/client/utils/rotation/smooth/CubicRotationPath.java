package com.blanoir.tempos.client.utils.rotation.smooth;

import com.blanoir.tempos.client.utils.rotation.Rotation;

/** Cubic Hermite rotation values. Callers own time, continuous yaw and curve history. */
public final class CubicRotationPath {
    private CubicRotationPath() {}

    /**
     * Tangents are degrees per whole normalized curve, not degrees/second. The
     * supplied end yaw must already be the desired continuous equivalent of the
     * start yaw. Bend is a relative end-tangent deflection in [-1, 1]; braking
     * reduces the forward end tangent to zero. No clocks or random state live here.
     */
    public static Rotation sample(
            Rotation start,
            Rotation end,
            double yawTangent,
            double pitchTangent,
            double progress,
            double bend,
            double braking) {
        double startYaw = finite(start.yaw(), 0.0D);
        double startPitch = Math.clamp(finite(start.pitch(), 0.0D), -90.0D, 90.0D);
        double endYaw = finite(end.yaw(), startYaw);
        double endPitch = Math.clamp(finite(end.pitch(), startPitch), -90.0D, 90.0D);
        double t = Math.clamp(finite(progress, 0.0D), 0.0D, 1.0D);
        if (t == 0.0D) return new Rotation((float) startYaw, (float) startPitch);
        if (t == 1.0D) return new Rotation((float) endYaw, (float) endPitch);

        double yawDelta = endYaw - startYaw;
        double pitchDelta = endPitch - startPitch;
        double curvature = Math.clamp(finite(bend, 0.0D), -1.0D, 1.0D);
        double forward = 1.0D - Math.clamp(finite(braking, 0.0D), 0.0D, 1.0D);
        double endYawTangent = yawDelta * forward - pitchDelta * curvature;
        double endPitchTangent = pitchDelta * forward + yawDelta * curvature;
        double squared = t * t;
        double cubed = squared * t;
        double h00 = 2.0D * cubed - 3.0D * squared + 1.0D;
        double h10 = cubed - 2.0D * squared + t;
        double h01 = -2.0D * cubed + 3.0D * squared;
        double h11 = cubed - squared;
        double yaw =
                h00 * startYaw
                        + h10 * finite(yawTangent, 0.0D)
                        + h01 * endYaw
                        + h11 * endYawTangent;
        double pitch =
                h00 * startPitch
                        + h10 * finite(pitchTangent, 0.0D)
                        + h01 * endPitch
                        + h11 * endPitchTangent;
        return new Rotation((float) yaw, (float) Math.clamp(pitch, -90.0D, 90.0D));
    }

    private static double finite(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }
}
