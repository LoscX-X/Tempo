package com.blanoir.tempos.client.module.impl.movement;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.world.scaffold.Scaffold;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

@ModuleInfo(
        category = ModuleCategory.MOVEMENT,
        description = "Controls horizontal motion, with optional native ground hopping.")
public final class Speed extends ClientFeature {
    public static final Speed INSTANCE = new Speed();

    private enum Mode { MOTION, HOP }

    private final BooleanSetting enabled = new BooleanSetting.Builder()
            .name("speed.enabled").defaultValue(false).build();
    private final ModeSetting<Mode> mode = new ModeSetting.Builder<Mode>()
            .name("speed.mode").defaultValue(Mode.MOTION)
            .option(Mode.MOTION, "motion").option(Mode.HOP, "hop").build();
    private final DoubleSetting groundSpeed = number("speed.groundSpeed", .28);
    private final DoubleSetting airSpeed = number("speed.airSpeed", .28);
    private boolean registered;
    private LocalPlayer player;
    private ClientLevel level;
    private Object connection;
    private int appliedTick = Integer.MIN_VALUE;
    private int hopTick = Integer.MIN_VALUE;

    private Speed() {
        super("speed", "Speed");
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

    private boolean eligible(Minecraft client) {
        return enabled.get() && Fly.movementReady(client) && !Fly.INSTANCE.controlsMovement(client)
                && !Strafe.INSTANCE.isEnabled() && !Scaffold.INSTANCE.isEnabled()
                && client.player.hurtTime == 0 && !client.player.isUsingItem()
                && !client.player.isShiftKeyDown()
                && !client.player.input.keyPresses.shift();
    }

    private void observe(Minecraft client) {
        if (player != client.player || level != client.level || connection != client.getConnection()
                || client.player.tickCount < Math.max(appliedTick, hopTick)) {
            reset(client);
            player = client.player;
            level = client.level;
            connection = client.getConnection();
        }
    }

    @Override
    public void registerEvents() {
        if (registered) return;
        registered = true;
        EventBus.MOVEMENT_INPUT_UPDATED.register("Speed.hop", event -> {
            Minecraft client = Minecraft.getInstance();
            if (!eligible(client) || mode.get() != Mode.HOP || client.player.input != event.input()) return;
            observe(client);
            Input input = event.input().keyPresses;
            if (hopTick == player.tickCount || !player.onGround() || input.jump()
                    || Fly.direction(client, input) == null) return;
            event.input().keyPresses = new Input(input.forward(), input.backward(), input.left(),
                    input.right(), true, input.shift(), input.sprint());
            hopTick = player.tickCount;
        });
        EventBus.PLAYER_MOVE_END.register("Speed.move", EventPriority.LOWEST, event -> {
            Minecraft client = Minecraft.getInstance();
            if (event.player() != client.player || !eligible(client)) return;
            observe(client);
            if (appliedTick == player.tickCount) return;
            Vec3 direction = Fly.direction(client, player.input.keyPresses);
            if (direction == null) return;
            double speed = player.onGround() ? groundSpeed.get() : airSpeed.get();
            player.setDeltaMovement(direction.x * speed, player.getDeltaMovement().y, direction.z * speed);
            appliedTick = player.tickCount;
        });
        EventBus.CLIENT_CONTEXT_CHANGED.register("Speed.context", event -> reset(event.client()));
    }

    public void reset(Minecraft client) {
        player = null;
        level = null;
        connection = null;
        appliedTick = hopTick = Integer.MIN_VALUE;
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
            groundSpeed.describeStored("ground_speed", "Ground control (blocks/tick)", .01,
                    (client, value) -> { groundSpeed.set(value); return 1; }),
            airSpeed.describeStored("air_speed", "Air control (blocks/tick)", .01,
                    (client, value) -> { airSpeed.set(value); return 1; })
        };
    }

    private static DoubleSetting number(String key, double value) {
        return new DoubleSetting.Builder().name(key).defaultValue(value).range(.05, 2).build();
    }
}
