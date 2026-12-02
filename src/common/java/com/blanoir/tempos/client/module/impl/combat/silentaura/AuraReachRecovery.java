package com.blanoir.tempos.client.module.impl.combat.silentaura;

import com.blanoir.tempos.client.manager.combat.CombatGeometry;
import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.raytrace.EntityRaycast;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.AimAngles;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Restores a reachable selector ray when later aim shaping loses finite attack contact. */
final class AuraReachRecovery {
    private AuraReachRecovery() {}

    static Rotation recover(
            Minecraft client,
            LivingEntity target,
            Vec3 eye,
            Vec3 surfacePoint,
            Rotation desired,
            boolean throughBlocks) {
        double range = CombatReach.entityInteractionRange(client, SilentAuraConfig.aimRange());
        var state =
                CombatGeometry.traceEntity(
                        client,
                        eye,
                        Vec3.directionFromRotation(desired.pitch(), desired.yaw()),
                        range,
                        target,
                        throughBlocks);
        // A box outside attack reach still belongs to scan/pre-aim tracking.
        if (state == EntityRaycast.EntityRayState.HIT || state == EntityRaycast.EntityRayState.RANGE)
            return desired;
        Rotation surface = AimAngles.rotationTo(eye, surfacePoint);
        return CombatGeometry.traceEntity(
                                client,
                                eye,
                                Vec3.directionFromRotation(surface.pitch(), surface.yaw()),
                                range,
                                target,
                                throughBlocks)
                        == EntityRaycast.EntityRayState.HIT
                ? surface
                : desired;
    }
}
