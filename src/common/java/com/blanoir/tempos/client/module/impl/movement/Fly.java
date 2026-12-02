package com.blanoir.tempos.client.module.impl.movement;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.manager.rotation.MoveFix;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.misc.Freecam;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/** Controls the velocity consumed by the next native collision move. */
@ModuleInfo(
        category = ModuleCategory.MOVEMENT,
        description = "Controls flight motion or caps descent before native collision movement.")
public final class Fly extends ClientFeature {
    public static final Fly INSTANCE = new Fly();

    private enum Mode { MOTION, GLIDE }

    private final BooleanSetting enabled = new BooleanSetting.Builder()
            .name("fly.enabled").defaultValue(false).build();
    private final ModeSetting<Mode> mode = new ModeSetting.Builder<Mode>()
            .name("fly.mode").defaultValue(Mode.MOTION)
            .option(Mode.MOTION, "motion").option(Mode.GLIDE, "glide").build();
    private final DoubleSetting horizontalSpeed = number("fly.horizontalSpeed", .6, 0, 3);
    private final DoubleSetting verticalSpeed = number("fly.verticalSpeed", .35, .01, 3);
    private final DoubleSetting maxDescent = number("fly.maxDescent", .08, .01, 1.5);
    private boolean registered;
    private LocalPlayer player;
    private ClientLevel level;
    private Object connection;
    private int appliedTick = Integer.MIN_VALUE;

    private Fly() {
        super("fly", "Fly");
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

    /** Pure eligibility for Speed, Step, NoFall and other movement consumers. */
    public boolean controlsMovement(Minecraft client) {
        return enabled.get() && movementReady(client);
    }

    @Override
    public void registerEvents() {
        if (registered) return;
        registered = true;
        EventBus.PLAYER_MOVE_END.register("Fly.move", EventPriority.LOWEST, event -> {
            Minecraft client = Minecraft.getInstance();
            if (event.player() != client.player || !controlsMovement(client)) return;
            if (player != client.player || level != client.level || connection != client.getConnection()
                    || client.player.tickCount < appliedTick) {
                reset(client);
                player = client.player;
                level = client.level;
                connection = client.getConnection();
            }
            if (appliedTick == player.tickCount) return;
            Input input = player.input.keyPresses;
            Vec3 current = player.getDeltaMovement();
            Vec3 direction = direction(client, input);
            boolean motion = mode.get() == Mode.MOTION;
            double x = direction == null ? (motion ? 0 : current.x) : direction.x * horizontalSpeed.get();
            double z = direction == null ? (motion ? 0 : current.z) : direction.z * horizontalSpeed.get();
            double y = motion ? ((input.jump() ? 1 : 0) - (input.shift() ? 1 : 0)) * verticalSpeed.get()
                    : Math.max(current.y, -maxDescent.get());
            player.setDeltaMovement(x, y, z);
            appliedTick = player.tickCount;
        });
        EventBus.CLIENT_CONTEXT_CHANGED.register("Fly.context", event -> reset(event.client()));
    }

    /** Shared ordinary-motion qualification; no keys, abilities or attributes are written. */
    static boolean movementReady(Minecraft client) {
        if (!ClientReady.aliveGameplay(client) || !client.isWindowActive() || client.isPaused()
                || client.getConnection() == null || Freecam.INSTANCE.isActive()) return false;
        LocalPlayer player = client.player;
        return client.getCameraEntity() == player && !player.isSpectator() && !player.isPassenger()
                && !player.getAbilities().flying && !player.isFallFlying()
                && !player.isInWater() && !player.isInLava() && !player.onClimbable();
    }

    /** The corrected input already belongs to the captured movement yaw. */
    static Vec3 direction(Minecraft client, Input input) {
        int forward = (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0);
        int side = (input.left() ? 1 : 0) - (input.right() ? 1 : 0);
        double length = Math.hypot(forward, side);
        if (length == 0) return null;
        MoveFix.State movement = MoveFix.current(client);
        double yaw = Math.toRadians(movement.active() ? movement.yaw() : client.player.getYRot());
        return new Vec3((side * Math.cos(yaw) - forward * Math.sin(yaw)) / length, 0,
                (forward * Math.cos(yaw) + side * Math.sin(yaw)) / length);
    }

    public void reset(Minecraft client) {
        player = null;
        level = null;
        connection = null;
        appliedTick = Integer.MIN_VALUE;
    }

    @Override
    protected String statusTag() {
        return mode.serialized();
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            mode.describeStored("mode", "Mode", (client, value) -> {
                mode.deserialize(value); reset(client); return 1;
            }),
            horizontalSpeed.describeStored("horizontal_speed", "Horizontal control (blocks/tick)", .05,
                    (client, value) -> { horizontalSpeed.set(value); return 1; }),
            verticalSpeed.describeStored("vertical_speed", "Vertical control (blocks/tick)", .05,
                    (client, value) -> { verticalSpeed.set(value); return 1; })
                    .visibleWhen(() -> mode.get() == Mode.MOTION),
            maxDescent.describeStored("max_descent", "Maximum descent (blocks/tick)", .01,
                    (client, value) -> { maxDescent.set(value); return 1; })
                    .visibleWhen(() -> mode.get() == Mode.GLIDE)
        };
    }

    private static DoubleSetting number(String key, double value, double min, double max) {
        return new DoubleSetting.Builder().name(key).defaultValue(value).range(min, max).build();
    }
}
