package com.blanoir.tempos.client.module.impl.combat.aim;

import com.blanoir.tempos.client.utils.rotation.Rotation;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pure tick-domain geometry and sensitivity math adapted from RavenXD dda29028. */
final class PrecisionMath {
    private PrecisionMath() {}

    static Vec3 aimPoint(Vec3 eye, AABB expandedBox, double closestPercent) {
        Vec3 center = new Vec3(
                (expandedBox.minX + expandedBox.maxX) * .5D,
                expandedBox.minY + (expandedBox.maxY - expandedBox.minY) * .825D,
                (expandedBox.minZ + expandedBox.maxZ) * .5D);
        double blend = Math.clamp(closestPercent, 0D, 100D) / 100D;
        if (blend == 0D) return center;
        Vec3 closest = new Vec3(
                Math.clamp(eye.x, expandedBox.minX + .03D, expandedBox.maxX - .03D),
                Math.clamp(eye.y, expandedBox.minY + .03D, expandedBox.maxY - .03D),
                Math.clamp(eye.z, expandedBox.minZ + .03D, expandedBox.maxZ - .03D));
        return center.lerp(closest, blend);
    }

    static Rotation step(
            Rotation current,
            Rotation desired,
            Rotation lastSent,
            double speed,
            double fullFov,
            double sensitivity,
            int randomSpeedBucket,
            int randomYawJitter,
            boolean rotateYaw,
            boolean rotatePitch) {
        float dyaw = Mth.wrapDegrees(desired.yaw() - current.yaw());
        float dpitch = desired.pitch() - current.pitch();
        float yaw;
        float pitch;
        if (speed >= 100D) {
            yaw = current.yaw() + dyaw;
            pitch = Math.clamp(current.pitch() + dpitch, -90F, 90F);
        } else {
            double fraction = speed / 100D;
            double rate = .3D + 14.7D * fraction * fraction;
            double yawMagnitude = Math.abs(dyaw);
            double pitchMagnitude = Math.abs(dpitch);
            double near = Math.min(1D, yawMagnitude / Math.max(10D, fullFov));
            double step = rate * (.3D + (5 + Math.clamp(randomSpeedBucket, 0, 2)) * near);
            double divisor = Math.max(1D,
                    Math.max(yawMagnitude / Math.max(1.0E-6D, step),
                            pitchMagnitude / Math.max(1.0E-6D, step)));
            float yawStep = (float) Math.copySign(Math.min(yawMagnitude, yawMagnitude / divisor), dyaw);
            float pitchStep = (float) Math.copySign(Math.min(pitchMagnitude, pitchMagnitude / divisor), dpitch);
            yaw = current.yaw() + yawStep;
            pitch = Math.clamp(current.pitch() + pitchStep, -90F, 90F);
        }
        Rotation fixed = fixSensitivity(yaw, pitch, lastSent, sensitivity, randomYawJitter);
        // Preserve the incoming axis: Hooks supplies lastSent for Silent and camera for ordinary aim.
        return new Rotation(
                rotateYaw ? fixed.yaw() : current.yaw(),
                rotatePitch ? fixed.pitch() : current.pitch());
    }

    static Rotation fixSensitivity(
            float yaw, float pitch, Rotation lastSent, double sensitivity, int randomYawJitter) {
        float yawDifference = yaw - lastSent.yaw();
        float pitchDifference = pitch - lastSent.pitch();
        double gcd = sensitivityStep(sensitivity);
        float yawStep = (float) (Math.round(yawDifference / gcd) * gcd);
        float pitchStep = (float) (Math.round(pitchDifference / gcd) * gcd);
        float fixedYaw = lastSent.yaw() + yawStep;
        if (Math.abs(yawDifference) >= gcd) fixedYaw += (float) (randomYawJitter * gcd);
        return new Rotation(fixedYaw, Math.clamp(lastSent.pitch() + pitchStep, -90F, 90F));
    }

    static double sensitivityStep(double sensitivity) {
        float factor = (float) Math.clamp(sensitivity, 0D, 1D) * .6F + .2F;
        return (double) (factor * factor * factor) * 1.2D;
    }
}
