package com.blanoir.tempos.client.module.impl.misc;

import com.blanoir.tempos.client.access.GameAccess;
import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.input.PhysicalInput;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Independent view; the real player retains vanilla physics and packet production. */
@ModuleInfo(
        category = ModuleCategory.MISC,
        description = "Moves an independent camera while the body keeps normal physics.")
public final class Freecam extends ClientFeature {
    public static final Freecam INSTANCE = new Freecam();

    private final BooleanSetting enabled = new BooleanSetting.Builder()
            .name("freecam.enabled").defaultValue(false).build();
    private final DoubleSetting horizontalSpeed = number("freecam.horizontalSpeed", .5, .05, 4);
    private final DoubleSetting verticalSpeed = number("freecam.verticalSpeed", .4, .05, 4);
    private final DoubleSetting sprintMultiplier = number("freecam.sprintMultiplier", 2, 1, 5);
    private final DoubleSetting slowMultiplier = number("freecam.slowMultiplier", .3, .05, 1);
    private final FreeLookAngles angles = new FreeLookAngles();
    private boolean registered;
    private LocalPlayer player;
    private ClientLevel level;
    private Object connection;
    private CameraType previousPerspective;
    private Vec3 previous = Vec3.ZERO;
    private Vec3 position = Vec3.ZERO;
    private int movementTick = Integer.MIN_VALUE;

    private Freecam() {
        super("freecam", "Freecam");
    }

    @Override
    public boolean isEnabled() {
        return enabled.get();
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        enabled.set(value);
        synchronize(client);
        return 1;
    }

    /** A live camera lease, including paused frames that retain its position. */
    public boolean isActive() {
        return player != null;
    }

    @Override
    public void registerEvents() {
        if (registered) return;
        registered = true;
        EventBus.FRAME.register("Freecam.frame", EventPriority.HIGHEST, event -> synchronize(event.client()));
        EventBus.TICK.register("Freecam.tick", EventPriority.HIGHEST, event -> tick(event.client()));
        EventBus.CLIENT_CONTEXT_CHANGED.register("Freecam.context", event -> reset(event.client()));
        EventBus.ATTACK_INPUT_PRE.register("Freecam.attack", EventPriority.HIGHEST, event -> {
            if (synchronize(event.client())) event.cancel();
        });
        EventBus.USE_INPUT_PRE.register("Freecam.use", EventPriority.HIGHEST, event -> {
            if (synchronize(event.client())) event.cancel();
        });
        EventBus.BLOCK_BREAK_PRE.register("Freecam.break", EventPriority.HIGHEST, event -> {
            if (isActive() && event.gameMode() == Minecraft.getInstance().gameMode) event.cancel();
        });
    }

    private boolean synchronize(Minecraft client) {
        if (!enabled.get()) {
            reset(client);
            return false;
        }
        if (player != null) {
            if (!ClientReady.interaction(client) || client.player != player || client.level != level
                    || client.getConnection() != connection || !player.isAlive() || player.isSleeping()
                    || client.getCameraEntity() != player) {
                reset(client);
                return false;
            }
            if (client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
                // A user perspective change ends our lease without restoring over that choice.
                enabled.set(false);
                reset(client);
                return false;
            }
            return true;
        }
        if (!ClientReady.aliveGameplay(client) || !client.isWindowActive() || client.isPaused()
                || client.player.isSleeping() || client.getConnection() == null
                || client.getCameraEntity() != client.player || !GameAccess.freecamCameraAvailable()) {
            return false;
        }
        FreeLook.INSTANCE.suspendCamera(client);
        player = client.player;
        level = client.level;
        connection = client.getConnection();
        previousPerspective = client.options.getCameraType();
        position = previous = player.getEyePosition(1);
        angles.begin(player.getYRot(), player.getXRot());
        movementTick = Integer.MIN_VALUE;
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        return true;
    }

    private void tick(Minecraft client) {
        if (!synchronize(client) || movementTick == player.tickCount) return;
        movementTick = player.tickCount;
        previous = position;
        if (!canReadInput(client)) return;
        int forward = axis(client, client.options.keyUp, client.options.keyDown);
        int sideways = axis(client, client.options.keyLeft, client.options.keyRight);
        int vertical = axis(client, client.options.keyJump, client.options.keyShift);
        double multiplier = down(client, client.options.keyShift) ? slowMultiplier.get()
                : down(client, client.options.keySprint) ? sprintMultiplier.get() : 1;
        double yaw = Math.toRadians(angles.yaw());
        double length = Math.hypot(forward, sideways);
        double speed = horizontalSpeed.get() * multiplier;
        double x = length == 0 ? 0 : (sideways * Math.cos(yaw) - forward * Math.sin(yaw)) * speed / length;
        double z = length == 0 ? 0 : (forward * Math.cos(yaw) + sideways * Math.sin(yaw)) * speed / length;
        position = position.add(x, vertical * verticalSpeed.get() * multiplier, z);
    }

    private static boolean canReadInput(Minecraft client) {
        return client.isWindowActive() && !client.isPaused() && MinecraftClientAccess.screen(client) == null;
    }

    private static int axis(Minecraft client, KeyMapping positive, KeyMapping negative) {
        return (down(client, positive) ? 1 : 0) - (down(client, negative) ? 1 : 0);
    }

    private static boolean down(Minecraft client, KeyMapping mapping) {
        return PhysicalInput.isDown(client, GameAccess.boundKey(mapping));
    }

    /** Reuses the local Entity.turn gate; never changes body or outgoing rotation. */
    public boolean turn(Object owner, double horizontal, double vertical) {
        Minecraft client = Minecraft.getInstance();
        if (owner != client.player || !client.isSameThread() || !synchronize(client)) return false;
        if (canReadInput(client)) angles.turn(horizontal, vertical);
        return true;
    }

    /** Runs at Camera.alignWithEntity RETURN, before vanilla prepares frustum and fog. */
    public void alignCamera(Object owner) {
        Minecraft client = Minecraft.getInstance();
        if (!(owner instanceof Camera camera) || camera != MinecraftClientAccess.camera(client)
                || !synchronize(client)) return;
        float partial = Math.clamp(camera.getCameraEntityPartialTicks(client.getDeltaTracker()), 0, 1);
        Vec3 rendered = previous.lerp(position, partial);
        if (!GameAccess.freecamCameraPose(camera, rendered, angles.yaw(), angles.pitch())) {
            enabled.set(false);
            reset(client);
        }
    }

    /** Called before input correction and again after all final input observers. */
    public void filterInput(Minecraft client, KeyboardInput input) {
        if (!synchronize(client) || player.input != input) return;
        input.keyPresses = new Input(false, false, false, false, false, false, false);
        GameAccess.moveVector((ClientInput) input, new Vec2(0, 0));
    }

    public void reset(Minecraft client) {
        if (previousPerspective != null && client != null && client.options != null
                && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            client.options.setCameraType(previousPerspective);
        }
        player = null;
        level = null;
        connection = null;
        previousPerspective = null;
        previous = position = Vec3.ZERO;
        movementTick = Integer.MIN_VALUE;
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            horizontalSpeed.describeStored("horizontal_speed", "Horizontal speed (blocks/tick)", .05,
                    (client, value) -> { horizontalSpeed.set(value); return 1; }),
            verticalSpeed.describeStored("vertical_speed", "Vertical speed (blocks/tick)", .05,
                    (client, value) -> { verticalSpeed.set(value); return 1; }),
            sprintMultiplier.describeStored("sprint_multiplier", "Sprint multiplier", .1,
                    (client, value) -> { sprintMultiplier.set(value); return 1; }),
            slowMultiplier.describeStored("slow_multiplier", "Sneak slow multiplier", .05,
                    (client, value) -> { slowMultiplier.set(value); return 1; })
        };
    }

    private static DoubleSetting number(String key, double value, double min, double max) {
        return new DoubleSetting.Builder().name(key).defaultValue(value).range(min, max).build();
    }
}
