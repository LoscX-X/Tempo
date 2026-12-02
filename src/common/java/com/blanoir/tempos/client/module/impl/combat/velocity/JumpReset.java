package com.blanoir.tempos.client.module.impl.combat.velocity;

import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.movement.MovementInputUpdatedEvent;
import com.blanoir.tempos.client.event.tick.TickEvent;
import com.blanoir.tempos.client.manager.input.CombatInputController;
import com.blanoir.tempos.client.module.framework.SubFeature;
import com.blanoir.tempos.client.module.impl.combat.SprintReset;
import com.blanoir.tempos.client.module.impl.combat.Velocity;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.JumpPolicy;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.JumpSchedule;
import com.blanoir.tempos.client.module.impl.misc.Freecam;
import com.blanoir.tempos.client.module.impl.movement.Fly;
import com.blanoir.tempos.client.utils.math.RandomChance;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BooleanSupplier;

public final class JumpReset extends SubFeature.Switchable<Velocity> {
    private static final JumpPolicy ASSIST_POLICY = new JumpPolicy(
            JumpSchedule.CHANCE, 1, 2, 8, 2, true, false, false, false, 3, 2);

    private boolean fallDamageVelocity = false;
    private int fallDamageVelocityTicks = 0;
    private int resetCooldownTicks = 0;
    private int pendingDamageTick = Integer.MIN_VALUE;
    private long damageSequence;
    private long pendingDamageSequence;
    private long consumedDamageSequence;
    private int intervalOpportunities;
    private long configurationGeneration = Long.MIN_VALUE;
    private LocalPlayer contextPlayer;
    private ClientLevel contextLevel;
    private int contextEntityId = Integer.MIN_VALUE;
    private int observedTick = Integer.MIN_VALUE;
    private int processedTick = Integer.MIN_VALUE;
    private final Deque<FallSample> fallHistory = new ArrayDeque<>();
    private BooleanSupplier modeCheck = () -> false;
    private BooleanSupplier assist = () -> false;

    private final BooleanSetting enabled =
            new BooleanSetting.Builder().name("jumpreset.enabled").defaultValue(false).build();

    private final DoubleSetting chance =
            new DoubleSetting.Builder()
                    .name("jumpreset.chance")
                    .defaultValue(0.5D)
                    .min(0.0D)
                    .max(1.0D)
                    .build();

    public JumpReset(Velocity parent) {
        super(parent);
    }

    public void initPacketListeners() {
        VelocityPacketListener.initJumpReset(this);
    }

    @Override
    public void registerEvents() {
        EventBus.TICK.register("JumpReset.tick", this::tick);
        EventBus.MOVEMENT_INPUT_UPDATED.register("JumpReset.input", this::input);
        EventBus.PACKET_RECEIVE_APPLY.register("JumpReset.damage", event -> {
            Minecraft client = Minecraft.getInstance();
            if (synchronizeState(client)
                    && event.packet() instanceof ClientboundDamageEventPacket damage
                    && damage.entityId() == client.player.getId()) {
                pendingDamageSequence = ++damageSequence;
                pendingDamageTick = client.level.getEntity(damage.sourceCauseId()) instanceof Player
                        ? client.player.tickCount : Integer.MIN_VALUE;
            }
        });
        EventBus.CLIENT_CONTEXT_CHANGED.register("JumpReset.context", event -> invalidate(Minecraft.getInstance()));
    }

    public void bindModeCheck(BooleanSupplier check) {
        modeCheck = check;
    }

    public void bindAssist(BooleanSupplier check) {
        assist = check;
    }

    @Override
    public boolean isActive() {
        return enabled.get();
    }

    @Override
    public int setActive(Minecraft client, boolean value) {
        enabled.set(value);
        invalidate(client);
        return 1;
    }

    public String statusText() {
        return enabled.get() ? "enabled" : "disabled";
    }

    public int setChance(Minecraft ignoredClient, double newChance) {
        chance.set(newChance);
        parent().configurationChanged(ignoredClient);
        return 1;
    }

    public double chanceValue() {
        return chance.get();
    }

    public void handleEntityVelocity(int entityId, Vec3 velocity) {
        Minecraft client = Minecraft.getInstance();
        var currentPlayer = client == null ? null : client.player;

        if (!synchronizeState(client) || currentPlayer == null || entityId != currentPlayer.getId()) {
            return;
        }

        fallDamageVelocity = velocity.x == 0.0D && velocity.z == 0.0D && velocity.y < 0.0D;
        fallDamageVelocityTicks = fallDamageVelocity ? 3 : 0;
    }

    private void tick(TickEvent event) {
        Minecraft client = event.client();
        var currentPlayer = client == null ? null : client.player;
        if (!synchronizeState(client)) return;

        if (processedTick == currentPlayer.tickCount) return;
        processedTick = currentPlayer.tickCount;
        releaseForcedJumpKey(client);
        JumpPolicy policy = policy(configured());
        if (policy.fallCheck()) rememberFall(currentPlayer);

        if (resetCooldownTicks > 0) {
            resetCooldownTicks--;
        }

        if (fallDamageVelocityTicks > 0) {
            fallDamageVelocityTicks--;
        } else {
            fallDamageVelocity = false;
        }

        if ((long) currentPlayer.tickCount - pendingDamageTick > policy.damageWindowTicks()) {
            pendingDamageTick = Integer.MIN_VALUE;
        }
    }

    private void input(MovementInputUpdatedEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (!synchronizeState(client)) return;
        var player = client.player;
        boolean configured = configured();
        boolean assisted = assist.getAsBoolean() && (!parent().isEnabled() || modeCheck.getAsBoolean());
        if (player == null || pendingDamageTick == Integer.MIN_VALUE) return;
        if ((!configured && !assisted) || MinecraftClientAccess.screen(client) != null) {
            pendingDamageTick = Integer.MIN_VALUE;
            return;
        }
        JumpPolicy policy = policy(configured);
        long age = (long) player.tickCount - pendingDamageTick;
        if (age < 0 || age > policy.damageWindowTicks()
                || consumedDamageSequence == pendingDamageSequence) {
            pendingDamageTick = Integer.MIN_VALUE;
            return;
        }
        if (policy.fallCheck()) rememberFall(player);
        // This remains an input-stage opportunity, not a claim that damage has been confirmed.
        if (!canStartJumpReset(client, assisted, policy) || player.hurtTime < policy.hurtThreshold()) return;
        Input input = event.input().keyPresses;
        boolean interval = configured && policy.schedule() != JumpSchedule.CHANCE;
        if (interval && (input.jump() || input.shift())) return;
        pendingDamageTick = Integer.MIN_VALUE;
        consumedDamageSequence = pendingDamageSequence;
        if (interval) {
            intervalOpportunities = (intervalOpportunities + 1) % policy.hitInterval();
            if (intervalOpportunities != 0) return;
        }
        // The default chance path deliberately retains its old consume/sample-before-keys order.
        if (configured && policy.schedule() != JumpSchedule.INTERVAL && !chancePassed()) return;
        if (input.jump() || input.shift()) return;
        if (assisted) SprintReset.INSTANCE.deferAssistForJump(client);
        forceJumpKey(client);
        event.input().keyPresses = new Input(input.forward(), input.backward(), input.left(), input.right(),
                true, input.shift(), input.sprint());
        resetCooldownTicks = policy.cooldownTicks();
    }

    private void clear(Minecraft client) {
        resetCooldownTicks = 0;
        fallDamageVelocity = false;
        fallDamageVelocityTicks = 0;
        pendingDamageTick = Integer.MIN_VALUE;
        damageSequence = pendingDamageSequence = consumedDamageSequence = 0;
        intervalOpportunities = 0;
        processedTick = Integer.MIN_VALUE;
        fallHistory.clear();
        releaseForcedJumpKey(client);
    }

    public void invalidate(Minecraft client) {
        clear(client);
        contextPlayer = null;
        contextLevel = null;
        contextEntityId = Integer.MIN_VALUE;
        observedTick = Integer.MIN_VALUE;
        configurationGeneration = Long.MIN_VALUE;
    }

    private boolean synchronizeState(Minecraft client) {
        LocalPlayer player = client == null ? null : client.player;
        ClientLevel level = client == null ? null : client.level;
        long generation = parent().configurationGeneration();
        if (player == null || level == null) {
            invalidate(client);
            return false;
        }
        if (Freecam.INSTANCE.isActive() || Fly.INSTANCE.controlsMovement(client)) {
            clear(client);
            return false;
        }
        if (contextPlayer != player || contextLevel != level || contextEntityId != player.getId()
                || player.tickCount < observedTick
                || configurationGeneration != generation) {
            clear(client);
            contextPlayer = player;
            contextLevel = level;
            contextEntityId = player.getId();
            configurationGeneration = generation;
        }
        observedTick = player.tickCount;
        return true;
    }

    private boolean configured() {
        return enabled.get() && modeCheck.getAsBoolean();
    }

    private JumpPolicy policy(boolean configured) {
        return configured ? parent().jumpPolicy() : ASSIST_POLICY;
    }

    private void rememberFall(LocalPlayer player) {
        double distance = player.fallDistance;
        if (!fallHistory.isEmpty() && fallHistory.getLast().tick() == player.tickCount) {
            distance = Math.max(distance, fallHistory.removeLast().distance());
        }
        fallHistory.addLast(new FallSample(player.tickCount, distance));
        while (!fallHistory.isEmpty() && (long) player.tickCount - fallHistory.getFirst().tick() >= 5) {
            fallHistory.removeFirst();
        }
    }

    private boolean fallAllowed(LocalPlayer player, JumpPolicy policy) {
        if (!policy.fallCheck()) return true;
        if (player.fallDistance >= policy.fallLimit()) return false;
        for (FallSample sample : fallHistory) {
            if ((long) player.tickCount - sample.tick() < policy.fallHistory()
                    && sample.distance() >= policy.fallLimit()) return false;
        }
        return true;
    }

    private record FallSample(int tick, double distance) {}

    private boolean canStartJumpReset(Minecraft client, boolean assisted, JumpPolicy policy) {
        var currentPlayer = client == null ? null : client.player;
        if (currentPlayer != null) {
            return currentPlayer.onGround()
                    && (assisted || !policy.requireSprint() || currentPlayer.isSprinting())
                    && !currentPlayer.isPassenger() && !currentPlayer.isUsingItem()
                    && !currentPlayer.isInWater() && !currentPlayer.isInLava()
                    && resetCooldownTicks <= 0
                    && !fallDamageVelocity && fallAllowed(currentPlayer, policy)
                    && !(policy.ignoreJumpBoost() && currentPlayer.hasEffect(MobEffects.JUMP_BOOST))
                    && !(policy.ignoreSpeed() && hasSpeed(currentPlayer));
        }
        return false;
    }

    private boolean chancePassed() {
        return RandomChance.chance(chance.get());
    }

    private static boolean hasSpeed(LocalPlayer player) {
        // All four existing YSM bridges already use this registry-to-holder lookup.
        return BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace("speed"))
                .map(player::hasEffect).orElse(false);
    }

    private static void forceJumpKey(Minecraft client) {
        // Use the shared input owner so another combat module cannot release this press.
        CombatInputController.pressJumpPhysical(client, CombatInputController.Owner.JUMP_RESET);
    }

    private static void releaseForcedJumpKey(Minecraft client) {
        CombatInputController.releaseJumpPhysical(client, CombatInputController.Owner.JUMP_RESET);
    }
}
