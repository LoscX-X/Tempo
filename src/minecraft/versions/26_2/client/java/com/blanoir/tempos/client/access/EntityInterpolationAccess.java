package com.blanoir.tempos.client.access;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The remote entity's pending server interpolation destination, never velocity extrapolation. */
public final class EntityInterpolationAccess {
    private EntityInterpolationAccess() {}

    public static Vec3 targetPosition(Entity entity) {
        var interpolation = entity.getInterpolation();
        return interpolation == null || !interpolation.hasActiveInterpolation()
                ? entity.position() : interpolation.position();
    }
}
