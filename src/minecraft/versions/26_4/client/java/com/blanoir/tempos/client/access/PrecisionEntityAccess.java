package com.blanoir.tempos.client.access;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.cubemob.Slime;

/** The monster/golem/slime family selected by Precision's Aim mobs option. */
public final class PrecisionEntityAccess {
    private PrecisionEntityAccess() {}

    public static boolean isMob(Entity entity) {
        return entity instanceof Monster || entity instanceof AbstractGolem || entity instanceof Slime;
    }
}
