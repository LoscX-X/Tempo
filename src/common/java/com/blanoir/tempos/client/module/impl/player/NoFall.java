package com.blanoir.tempos.client.module.impl.player;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.misc.Freecam;
import com.blanoir.tempos.client.module.impl.movement.Fly;
import com.blanoir.tempos.client.utils.prediction.LandingPrediction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;

/** Changes only the ground observations used by natural sendPosition packets. */
@ModuleInfo(
        category = ModuleCategory.PLAYER,
        description = "Marks eligible natural movement packets as grounded while falling.")
public final class NoFall extends ClientFeature {
    public static final NoFall INSTANCE = new NoFall();

    private final BooleanSetting enabled = bool("nofall.enabled", false);
    private final DoubleSetting fallDistance = new DoubleSetting.Builder()
            .name("nofall.fallDistance").defaultValue(3).range(1, 24).build();
    private final BooleanSetting descendingOnly = bool("nofall.descendingOnly", true);
    private final BooleanSetting requireLanding = bool("nofall.requireLanding", true);
    private final IntSetting predictionTicks = new IntSetting.Builder()
            .name("nofall.predictionTicks").defaultValue(20).range(1, 20).build();

    private boolean registered;
    private LocalPlayer cachedPlayer;
    private ClientLevel cachedLevel;
    private Object cachedConnection;
    private int cachedTick = Integer.MIN_VALUE;
    private Policy cachedPolicy;
    private boolean cachedGround;

    private NoFall() {
        super("nofall", "NoFall");
    }

    @Override
    public boolean isEnabled() {
        return enabled.get();
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        enabled.set(value);
        reset(client);
        return 1;
    }

    @Override
    protected String statusTag() {
        return "Ground";
    }

    @Override
    public void registerEvents() {
        if (registered) return;
        registered = true;
        EventBus.CLIENT_CONTEXT_CHANGED.register("NoFall.context", event -> reset(Minecraft.getInstance()));
    }

    /** All six sendPosition observations share one decision for this player tick and policy. */
    public boolean onGround(Minecraft client, Object owner, boolean original) {
        LocalPlayer player = client == null ? null : client.player;
        if (!enabled.get() || player == null) {
            reset(client);
            return original;
        }
        if (owner != player) return original;
        if (!eligible(client, player)) {
            reset(client);
            return original;
        }
        Policy policy = new Policy(fallDistance.get(), descendingOnly.get(),
                requireLanding.get(), predictionTicks.get());
        Object connection = client.getConnection();
        if (cachedPlayer != player || cachedLevel != client.level || cachedConnection != connection
                || cachedTick != player.tickCount || !policy.equals(cachedPolicy)) {
            boolean ground = player.fallDistance >= policy.fallDistance()
                    && (!policy.descendingOnly() || player.getDeltaMovement().y < 0)
                    && (!policy.requireLanding()
                            || LandingPrediction.fallImpact(player, policy.predictionTicks()) != null);
            cachedPlayer = player;
            cachedLevel = client.level;
            cachedConnection = connection;
            cachedTick = player.tickCount;
            cachedPolicy = policy;
            cachedGround = ground;
        }
        return original || cachedGround;
    }

    public void reset(Minecraft client) {
        cachedPlayer = null;
        cachedLevel = null;
        cachedConnection = null;
        cachedTick = Integer.MIN_VALUE;
        cachedPolicy = null;
        cachedGround = false;
    }

    private static boolean eligible(Minecraft client, LocalPlayer player) {
        return client.level != null && client.getConnection() != null && player.isAlive()
                && !player.isSpectator() && !player.isPassenger() && !player.getAbilities().flying
                && !player.isFallFlying() && !player.isInWater() && !player.isInLava()
                && !player.onClimbable() && !player.isIgnoringFallDamageFromCurrentImpulse()
                && !Freecam.INSTANCE.isActive() && !Fly.INSTANCE.controlsMovement(client);
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            fallDistance.describeStored("fall_distance", "Fall distance (blocks)", .1, (client, value) -> {
                fallDistance.set(value);
                reset(client);
                return 1;
            }),
            descendingOnly.describeStored("descending_only", "Only while descending", (client, value) -> {
                descendingOnly.set(value);
                reset(client);
                return 1;
            }),
            requireLanding.describeStored("require_landing", "Require predicted landing", (client, value) -> {
                requireLanding.set(value);
                reset(client);
                return 1;
            }),
            predictionTicks.describeStored("prediction_ticks", "Landing prediction (ticks)", 1, (client, value) -> {
                predictionTicks.set(value);
                reset(client);
                return 1;
            }).visibleWhen(requireLanding::get)
        };
    }

    private record Policy(double fallDistance, boolean descendingOnly,
            boolean requireLanding, int predictionTicks) {}

    private static BooleanSetting bool(String key, boolean value) {
        return new BooleanSetting.Builder().name(key).defaultValue(value).build();
    }
}
