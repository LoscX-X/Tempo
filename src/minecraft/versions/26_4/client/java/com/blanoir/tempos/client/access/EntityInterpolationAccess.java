package com.blanoir.tempos.client.access;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The remote entity's pending server interpolation destination, never velocity extrapolation. */
public final class EntityInterpolationAccess {
    private EntityInterpolationAccess() {}

    public static Vec3 targetPosition(Entity entity) {
        var interpolation = entity.getInterpolation();
        var target = interpolation == null ? null : interpolation.target();
        return target == null ? entity.position() : target.position();
    }
}
