package com.blanoir.tempos.client.module.impl.movement;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.misc.Freecam;
import com.blanoir.tempos.client.module.impl.world.scaffold.Scaffold;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

@ModuleInfo(
        category = ModuleCategory.MOVEMENT,
        description = "Raises local step height using native collision checks.")
public final class Step extends ClientFeature {
    public static final Step INSTANCE = new Step();

    private final BooleanSetting enabled = new BooleanSetting.Builder()
            .name("step.enabled").defaultValue(false).build();
    private final DoubleSetting height = new DoubleSetting.Builder()
            .name("step.height").defaultValue(1).range(.6, 2.5).build();
    private final BooleanSetting pauseSneaking = new BooleanSetting.Builder()
            .name("step.pauseSneaking").defaultValue(true).build();

    private Step() {
        super("step", "Step");
    }

    @Override
    public boolean isEnabled() {
        return enabled.get();
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        enabled.set(value);
        return 1;
    }

    /** Pure return override: no attribute, ground, velocity or timer state is retained. */
    public float maxUpStep(Minecraft client, Object owner, float original) {
        LocalPlayer player = client == null ? null : client.player;
        if (!enabled.get() || owner != player || !ClientReady.aliveGameplay(client, player)
                || !client.isWindowActive() || client.getCameraEntity() != player
                || player.isSpectator() || player.isPassenger() || player.getAbilities().flying
                || player.isFallFlying() || player.isInWater() || player.isInLava()
                || player.onClimbable() || Freecam.INSTANCE.isActive()
                || Fly.INSTANCE.controlsMovement(client) || Scaffold.INSTANCE.isEnabled()
                || pauseSneaking.get() && (player.isShiftKeyDown() || player.input.keyPresses.shift())) {
            return original;
        }
        return Math.max(original, (float) height.get());
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            height.describeStored("height", "Height (blocks)", .1, (client, value) -> {
                height.set(value);
                return 1;
            }),
            pauseSneaking.describeStored("pause_sneaking", "Pause while sneaking", (client, value) -> {
                pauseSneaking.set(value);
                return 1;
            })
        };
    }
}
