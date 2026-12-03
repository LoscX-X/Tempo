package com.blanoir.tempos.client.module.impl.combat.aim;

import com.blanoir.tempos.client.access.EntityInterpolationAccess;
import com.blanoir.tempos.client.manager.targeting.Targeting;
import com.blanoir.tempos.client.utils.raytrace.LineOfSight;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.AimAngles;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Player evaluation adapted from OpenSlinky bc954c5; uses Tempos' shared target policy. */
final class AssistTargeting {
    record Candidate(Player entity, Vec3 aimPoint, double distance, double yawError, boolean shouldPull) {}

    private AssistTargeting() {}

    static Candidate evaluate(
            Minecraft client, Player entity, AssistSettings settings, Rotation reference, boolean locked) {
        if (!validEntity(client, entity, settings)) return null;
        Vec3 eye = client.player.getEyePosition();
        Vec3 entityPosition = entity.position().lerp(
                EntityInterpolationAccess.targetPosition(entity), settings.predict.get() / 100D);
        if (!finite(entityPosition)) return null;

        // The source's 0.1 expansion is selection geometry only; attacks use native range and box.
        AABB expanded = entity.getBoundingBox().inflate(.10000000149011612D);
        Vec3 closest = new Vec3(
                Math.clamp(eye.x, expanded.minX, expanded.maxX),
                Math.clamp(eye.y, expanded.minY, expanded.maxY),
                Math.clamp(eye.z, expanded.minZ, expanded.maxZ));
        double distance = eye.distanceTo(closest);
        if (!Double.isFinite(distance) || distance > settings.maximumRange()) return null;

        Vec3 entityEye = entityPosition.add(0, entity.getEyeHeight(), 0);
        double horizontal = settings.horizontalCorrection.get() / 100D;
        if (distance < 3.5D) horizontal *= distance / 3.5D;
        double vertical = settings.verticalCorrection.get() / 100D;
        Vec3 corrected = new Vec3(
                Mth.lerp(horizontal, entityEye.x, closest.x),
                Mth.lerp(vertical, entityEye.y, closest.y),
                Mth.lerp(horizontal, entityEye.z, closest.z));
        Vec3 aim = AssistDynamics.multipointNoise(eye, corrected, distance, settings.randomization.get() / 100D);
        if (!finite(aim)) return null;
        Rotation desired = AimAngles.rotationTo(eye, aim);
        double yawError = Math.abs(Mth.wrapDegrees(desired.yaw() - reference.yaw()));
        if (yawError > settings.maximumHalfFov() && !locked) return null;
        boolean shouldPull = distance >= settings.minimumRange()
                && (yawError <= settings.maximumHalfFov() || settings.increasedLockedFov.get());

        // A lock paused by minimum range or locked FOV does not perform source LOS checks.
        if (shouldPull && settings.notBehindBlocks.get() && !LineOfSight.canRayTraceTo(client, eye, aim)) {
            double probeDistance = eye.distanceTo(aim);
            aim = null;
            AABB predictedBox = entity.getBoundingBox().move(entityPosition.subtract(entity.position()));
            double insetX = Math.min(.2D, Math.max(0, (predictedBox.maxX - predictedBox.minX) * .5D - .01D));
            double insetZ = Math.min(.2D, Math.max(0, (predictedBox.maxZ - predictedBox.minZ) * .5D - .01D));
            for (int index = 0; index < 8; index++) {
                double x = (index & 1) == 0 ? insetX : -insetX;
                double z = (index & 2) == 0 ? insetZ : -insetZ;
                double y = index < 4
                        ? Math.clamp(entityEye.y, predictedBox.minY, predictedBox.maxY)
                        : predictedBox.minY;
                Vec3 probe = new Vec3(
                        (predictedBox.minX + predictedBox.maxX) * .5D + x, y,
                        (predictedBox.minZ + predictedBox.maxZ) * .5D + z);
                probe = AssistDynamics.multipointNoise(
                        eye, probe, probeDistance, settings.randomization.get() / 100D);
                probe = new Vec3(
                        Math.clamp(probe.x, predictedBox.minX, predictedBox.maxX),
                        Math.clamp(probe.y, predictedBox.minY, predictedBox.maxY),
                        Math.clamp(probe.z, predictedBox.minZ, predictedBox.maxZ));
                if (finite(probe) && LineOfSight.canRayTraceTo(client, eye, probe)) {
                    aim = probe;
                    break;
                }
            }
            if (aim == null) return null;
        }
        if (!finite(aim)) return null;
        // Recheck the actual visible fallback point, rather than sorting by an occluded point.
        desired = AimAngles.rotationTo(eye, aim);
        yawError = Math.abs(Mth.wrapDegrees(desired.yaw() - reference.yaw()));
        if (yawError > settings.maximumHalfFov() && !locked) return null;
        shouldPull = distance >= settings.minimumRange()
                && (yawError <= settings.maximumHalfFov() || settings.increasedLockedFov.get());
        return new Candidate(entity, aim, distance, yawError, shouldPull);
    }

    static boolean validEntity(Minecraft client, Player entity, AssistSettings settings) {
        return client != null && client.player != null && client.level != null && entity != null
                && client.level.getEntity(entity.getId()) == entity
                && Targeting.isValidTargetPlayer(client, entity, true, Targeting.isTeamCheckEnabled())
                && !entity.isSleeping()
                && (!settings.ignoreInvisibles.get() || !entity.isInvisibleTo(client.player));
    }

    static boolean better(Candidate candidate, Candidate best, AssistSettings settings) {
        if (best == null) return true;
        // Source scans accept equal keys, so the last matching candidate wins a tie.
        if (settings.targetMode.get() == AssistSettings.TargetMode.SINGLE)
            return candidate.yawError() <= best.yawError();
        return switch (settings.sort.get()) {
            case DISTANCE -> candidate.distance() <= best.distance();
            case HEALTH -> candidate.entity().getHealth() <= best.entity().getHealth();
            case HURT_TIME -> candidate.entity().hurtTime <= best.entity().hurtTime;
            case AIM_ANGLE -> candidate.yawError() <= best.yawError();
        };
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }
}
