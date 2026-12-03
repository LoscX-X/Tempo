package com.blanoir.tempos.client.module.impl.combat.displace;

import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.combat.CombatShape;
import com.blanoir.tempos.client.utils.raytrace.EntityRaycast;
import com.blanoir.tempos.client.utils.rotation.Rotation;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Original-ray validation and the local ledge heuristic adapted from RavenXD dda29028. */
public final class DisplaceGeometry {
    private static final int[] DISTANCES = {1, 2, 3, 4, 6, 8};

    private DisplaceGeometry() {}

    /** Validate the intended hit separately from the deliberate knockback yaw offset. */
    public static EntityHitResult intentHit(Minecraft client, LivingEntity target, Rotation original) {
        return intentHit(client, target, original, CombatReach.vanillaEntityInteractionRange(client.player));
    }

    public static EntityHitResult intentHit(
            Minecraft client, LivingEntity target, Rotation original, double requestedRange) {
        double reach = CombatReach.entityInteractionRange(client, requestedRange);
        if (!Double.isFinite(reach) || reach <= 0) return null;
        Vec3 eye = client.player.getEyePosition();
        Vec3 end = eye.add(Vec3.directionFromRotation(original.pitch(), original.yaw()).scale(reach));
        EntityHitResult first = EntityRaycast.findEntity(
                client, eye, end, reach, false, EntitySelector.CAN_BE_PICKED);
        if (first == null || first.getEntity() != target) return null;
        Vec3 point = CombatShape.contact(target.getBoundingBox(), eye, end);
        return point == null ? null : new EntityHitResult(target, point);
    }

    /** 0 = negative/left yaw, 1 = positive/right yaw, -1 = keep the ordinary direction. */
    public static int dropSide(Minecraft client, LivingEntity target, int previous) {
        Vec3 delta = target.position().subtract(client.player.position()).multiply(1, 0, 1);
        if (delta.lengthSqr() < 1.0E-6) return -1;
        Vec3 forward = delta.normalize();
        Vec3 side = new Vec3(-forward.z, 0, forward.x);
        int behind = 0, minus = 0, plus = 0;
        for (int distance : DISTANCES) {
            int weight = distance < 6 ? 2 : 1;
            for (int across = -1; across <= 1; across++) {
                if (unsupported(client, target.position().add(forward.scale(distance)).add(side.scale(across))))
                    behind += weight;
                if (unsupported(client, target.position().add(side.scale(-distance)).add(forward.scale(across))))
                    minus += weight;
                if (unsupported(client, target.position().add(side.scale(distance)).add(forward.scale(across))))
                    plus += weight;
            }
        }
        if (minus == 0 && plus == 0 || behind >= minus && behind >= plus) return -1;
        if (minus == plus && previous >= 0) return previous;
        return minus > plus ? 0 : 1;
    }

    private static boolean unsupported(Minecraft client, Vec3 point) {
        // An unloaded client column is not evidence of a drop.
        if (!client.level.hasChunkAt(BlockPos.containing(point))) return false;
        return client.level.clip(new ClipContext(
                point, point.add(0, -6, 0), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.SOURCE_ONLY, client.player)).getType() == HitResult.Type.MISS;
    }
}
