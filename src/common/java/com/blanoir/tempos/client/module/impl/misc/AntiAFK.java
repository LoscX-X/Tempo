package com.blanoir.tempos.client.module.impl.misc;

import com.blanoir.tempos.client.access.GameAccess;
import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.chat.ClientChat;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.event.movement.MovementInputUpdatedEvent;
import com.blanoir.tempos.client.input.InputKeys;
import com.blanoir.tempos.client.input.PhysicalInput;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.manager.combat.CombatModuleCoordinator;
import com.blanoir.tempos.client.manager.lease.RotationLease;
import com.blanoir.tempos.client.manager.placement.PlacementCoordinator;
import com.blanoir.tempos.client.manager.rotation.SilentPacketRotation;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.combat.silentaura.SilentAuraRuntime;
import com.blanoir.tempos.client.module.impl.world.scaffold.Scaffold;
import com.blanoir.tempos.client.utils.math.RandomRange;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/** Occasional tick-local input, with physical activity taking priority. */
@ModuleInfo(
        category = ModuleCategory.MISC,
        description = "Performs occasional movement and jumps while no manual input is active.")
public final class AntiAFK extends ClientFeature {
    public static final AntiAFK INSTANCE = new AntiAFK();

    private static final long NANOS_PER_MS = 1_000_000L;

    private final BooleanSetting enabled = bool("enabled", false);
    private final BooleanSetting jump = bool("jump", true);
    private final IntSetting jumpMin = number("jump.interval.min", 10_000, 20_000);
    private final IntSetting jumpMax = number("jump.interval.max", 15_000, 20_000);
    private final BooleanSetting move = bool("move", true);
    private final IntSetting moveMin = number("move.interval.min", 4_000, 20_000);
    private final IntSetting moveMax = number("move.interval.max", 6_000, 20_000);
    private final IntSetting durationMin = number("move.duration.min", 200, 1_000);
    private final IntSetting durationMax = number("move.duration.max", 400, 1_000);
    private final BooleanSetting inInventory = bool("in_inventory", false);
    private final BooleanSetting onlyWhenIdle = bool("only_when_idle", true);
    private final IntSetting idleDelay = number("idle_delay", 10_000, 20_000);

    private final Set<InputConstants.Key> heldPhysical = new HashSet<>();
    private LocalPlayer player;
    private ClientLevel level;
    private ClientPacketListener connection;
    private int observedTick;
    private boolean registered;
    private boolean mouseObserved;
    private double mouseX;
    private double mouseY;
    private boolean activityPending;
    private long lastActivity;
    private boolean armed;
    private long nextJump;
    private long nextMove;
    private boolean moving;
    private long moveUntil;
    private int direction;

    private AntiAFK() {
        super("antiafk", "AntiAFK");
    }

    @Override
    public boolean isEnabled() {
        return enabled.get();
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        enabled.set(value);
        reset(client);
        ClientChat.send(client, "AntiAFK " + (value ? "enabled" : "disabled") + ".");
        return 1;
    }

    @Override
    public void registerEvents() {
        if (registered) return;
        registered = true;
        EventBus.KEY_INPUT.register("AntiAFK.key", EventPriority.HIGHEST, event ->
                physicalEvent(InputKeys.fromEvent(event.key()), event.action()));
        EventBus.MOUSE_BUTTON.register("AntiAFK.button", EventPriority.HIGHEST, event ->
                physicalEvent(InputKeys.fromMouseButton(event.button().button()), event.action()));
        EventBus.MOUSE_SCROLL.register("AntiAFK.scroll", EventPriority.HIGHEST, event -> {
            if (enabled.get() && (event.horizontal() != 0 || event.vertical() != 0))
                activity(System.nanoTime());
        });
        EventBus.FRAME.register("AntiAFK.observe", event -> observe(event.client()));
        EventBus.TICK.register("AntiAFK.tick", event -> observe(event.client()));
        EventBus.CLIENT_CONTEXT_CHANGED.register("AntiAFK.context", event -> reset(event.client()));
        EventBus.MOVEMENT_INPUT_UPDATED.register("AntiAFK.input", EventPriority.LOWEST, this::input);
    }

    private void physicalEvent(InputConstants.Key key, int action) {
        if (!enabled.get() || !InputKeys.isValid(key)) return;
        Minecraft client = Minecraft.getInstance();
        // Synthetic native callbacks alone are not physical activity.
        if (PhysicalInput.isDown(client, key)) {
            heldPhysical.add(key);
            activity(System.nanoTime());
        } else if (action == InputConstants.RELEASE && heldPhysical.remove(key)) {
            activity(System.nanoTime());
        }
    }

    private boolean observe(Minecraft client) {
        if (!enabled.get()) return false;
        if (!ready(client)) {
            reset(client);
            return false;
        }
        long now = System.nanoTime();
        if (player != client.player || level != client.level || connection != client.getConnection()
                || client.player.tickCount < observedTick) {
            reset(client);
            player = client.player;
            level = client.level;
            connection = client.getConnection();
            lastActivity = now;
        }
        observedTick = player.tickCount;
        observeMouse(client, now);
        if (physicalHeld(client)) activity(now);
        return true;
    }

    private void observeMouse(Minecraft client, long now) {
        double x = client.mouseHandler.getScaledXPos(client.getWindow());
        double y = client.mouseHandler.getScaledYPos(client.getWindow());
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            mouseObserved = false;
            return;
        }
        if (mouseObserved && (x != mouseX || y != mouseY)) activity(now);
        mouseX = x;
        mouseY = y;
        mouseObserved = true;
    }

    private boolean physicalHeld(Minecraft client) {
        boolean held = false;
        for (Iterator<InputConstants.Key> keys = heldPhysical.iterator(); keys.hasNext(); ) {
            if (PhysicalInput.isDown(client, keys.next())) held = true;
            else keys.remove();
        }
        return held
                || down(client, client.options.keyUp)
                || down(client, client.options.keyDown)
                || down(client, client.options.keyLeft)
                || down(client, client.options.keyRight)
                || down(client, client.options.keyJump)
                || down(client, client.options.keyShift)
                || down(client, client.options.keySprint)
                || down(client, client.options.keyAttack)
                || down(client, client.options.keyUse);
    }

    private static boolean down(Minecraft client, KeyMapping key) {
        return key != null && PhysicalInput.isDown(client, GameAccess.boundKey(key));
    }

    private void activity(long now) {
        lastActivity = now;
        activityPending = true;
        clearCycle();
    }

    private void input(MovementInputUpdatedEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (!observe(client) || player.input != event.input()) return;
        long now = System.nanoTime();
        Input original = event.input().keyPresses;
        Vec2 vector = event.input().getMoveVector();
        if (activityPending || occupied(original) || vector.x != 0 || vector.y != 0
                || controlled(client)) {
            activityPending = false;
            clearCycle();
            return;
        }
        if (!armed) {
            armed = true;
            nextJump = after(now, sample(jumpMin, jumpMax));
            nextMove = after(now, sample(moveMin, moveMax));
        }
        if (onlyWhenIdle.get() && now - lastActivity < idleDelay.get() * NANOS_PER_MS) return;

        boolean jumping = jump.get() && player.onGround() && reached(now, nextJump);
        if (jumping) nextJump = after(now, sample(jumpMin, jumpMax));

        if (moving && reached(now, moveUntil)) {
            moving = false;
            direction = (direction + 1) % 4;
            nextMove = after(now, sample(moveMin, moveMax));
        }
        if (move.get() && !moving && reached(now, nextMove)) {
            int duration = sample(durationMin, durationMax);
            moving = duration > 0;
            moveUntil = after(now, duration);
            if (!moving) {
                direction = (direction + 1) % 4;
                nextMove = after(now, sample(moveMin, moveMax));
            }
        }
        boolean walking = move.get() && moving;
        if (!walking && !jumping) return;
        boolean forward = walking && direction == 0;
        boolean backward = walking && direction == 1;
        boolean left = walking && direction == 2;
        boolean right = walking && direction == 3;
        event.input().keyPresses =
                new Input(forward, backward, left, right, jumping, false, original.sprint());
        GameAccess.moveVector(event.input(),
                new Vec2(left ? 1 : right ? -1 : 0, forward ? 1 : backward ? -1 : 0));
    }

    private boolean ready(Minecraft client) {
        return ClientReady.interaction(client)
                && client.options != null
                && client.getConnection() != null
                && client.getConnection().getConnection().isConnected()
                && !client.isPaused()
                && !client.player.isDeadOrDying()
                && !client.player.isSpectator()
                && !client.player.isPassenger()
                && !client.player.isFallFlying()
                && !client.player.getAbilities().flying
                && allows(MinecraftClientAccess.screen(client));
    }

    private static boolean controlled(Minecraft client) {
        return CombatModuleCoordinator.automationSuspended()
                || Freecam.INSTANCE.isActive()
                || Scaffold.INSTANCE.isEnabled()
                || PlacementCoordinator.busy()
                || RotationLease.hasSilentRotation()
                || RotationLease.manualRotation() != null
                || SilentPacketRotation.isBusy()
                || SilentAuraRuntime.currentTarget(client) != null
                || client.player.isUsingItem()
                || client.player.hurtTime > 0
                || client.gameMode.isDestroying()
                || GameAccess.isSwinging(client.player);
    }

    private static boolean occupied(Input input) {
        // ToggleSprint can remain true while stationary; its physical key is checked separately.
        return input.forward() || input.backward() || input.left() || input.right()
                || input.jump() || input.shift();
    }

    private boolean allows(Screen screen) {
        if (screen == null) return true;
        if (!inInventory.get()) return false;
        if (screen.getClass() == ContainerScreen.class || screen.getClass() == ShulkerBoxScreen.class)
            return !hasTextInput(screen);
        if (screen.getClass() != InventoryScreen.class) return false;
        // Match InvWalk: older recipe searches are hidden from the public focus tree.
        boolean foundRecipeBook = false;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof RecipeBookComponent<?> book) {
                foundRecipeBook = true;
                if (book.isVisible()) return false;
            }
        }
        return foundRecipeBook && !hasTextInput(screen);
    }

    private static boolean hasTextInput(GuiEventListener listener) {
        if (listener instanceof RecipeBookComponent<?> book && !book.isVisible()) return false;
        if (listener instanceof EditBox edit && edit.isVisible() && edit.canConsumeInput()) return true;
        if (listener instanceof ContainerEventHandler container) {
            for (GuiEventListener child : container.children()) {
                if (hasTextInput(child)) return true;
            }
        }
        return false;
    }

    /** No native key is owned; vanilla's next KeyboardInput refresh supplies the next input. */
    public void reset(Minecraft ignoredClient) {
        player = null;
        level = null;
        connection = null;
        observedTick = 0;
        heldPhysical.clear();
        mouseObserved = false;
        activityPending = false;
        lastActivity = System.nanoTime();
        direction = 0;
        clearCycle();
    }

    private void clearCycle() {
        armed = false;
        moving = false;
        nextJump = 0;
        nextMove = 0;
        moveUntil = 0;
    }

    private static int sample(IntSetting lower, IntSetting upper) {
        return RandomRange.betweenInclusive(lower.get(), upper.get());
    }

    private static long after(long now, int milliseconds) {
        return now + milliseconds * NANOS_PER_MS;
    }

    private static boolean reached(long now, long deadline) {
        return now - deadline >= 0;
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            toggle(jump, "jump", "Jump"),
            jumpMin.describeStoredRange("jump_interval", "Jump interval (ms)", jumpMax, 100,
                    (client, min, max) -> range(jumpMin, jumpMax, min, max)).visibleWhen(jump::get),
            toggle(move, "move", "Move"),
            moveMin.describeStoredRange("move_interval", "Move interval (ms)", moveMax, 100,
                    (client, min, max) -> range(moveMin, moveMax, min, max)).visibleWhen(move::get),
            durationMin.describeStoredRange("move_duration", "Move duration (ms)", durationMax, 10,
                    (client, min, max) -> range(durationMin, durationMax, min, max)).visibleWhen(move::get),
            toggle(inInventory, "in_inventory", "In inventory (recipe book closed)"),
            toggle(onlyWhenIdle, "only_when_idle", "Only when idle"),
            idleDelay.describeStored("idle_delay", "Idle delay (ms)", 100, (client, value) -> {
                idleDelay.set(value);
                clearCycle();
                return 1;
            }).visibleWhen(onlyWhenIdle::get)
        };
    }

    private Setting toggle(BooleanSetting setting, String id, String label) {
        return setting.describeStored(id, label, (client, value) -> {
            setting.set(value);
            clearCycle();
            return 1;
        });
    }

    private int range(IntSetting lower, IntSetting upper, int min, int max) {
        lower.set(Math.min(min, max));
        upper.set(Math.max(min, max));
        clearCycle();
        return 1;
    }

    private static BooleanSetting bool(String name, boolean fallback) {
        return new BooleanSetting.Builder().name("antiafk." + name).defaultValue(fallback).build();
    }

    private static IntSetting number(String name, int fallback, int max) {
        return new IntSetting.Builder().name("antiafk." + name).defaultValue(fallback).range(0, max).build();
    }
}
