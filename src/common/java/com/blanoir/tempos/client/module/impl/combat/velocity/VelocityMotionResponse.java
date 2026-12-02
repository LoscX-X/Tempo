package com.blanoir.tempos.client.module.impl.combat.velocity;

import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.event.movement.MovementInputUpdatedEvent;
import com.blanoir.tempos.client.manager.rotation.MoveFix;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.Conditions;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.Response;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.ResponseMode;
import com.blanoir.tempos.client.module.impl.misc.Freecam;
import com.blanoir.tempos.client.module.impl.movement.Fly;
import com.blanoir.tempos.client.utils.math.PercentAccumulator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Client-thread-only, damage-paired horizontal response; never an incoming packet queue. */
public final class VelocityMotionResponse {
    private static final int PAIR_WINDOW_TICKS = 2;
    private static final int ACTIVE_TICKS = 12;

    private ClientLevel level;
    private LocalPlayer player;
    private int entityId = Integer.MIN_VALUE;
    private int observedTick = Integer.MIN_VALUE;
    private long damageSequence;
    private long consumedSequence;
    private int damageTick = Integer.MIN_VALUE;
    private int armedTick = Integer.MIN_VALUE;
    private int appliedTick = Integer.MIN_VALUE;
    private boolean active;
    private PercentAccumulator chance = new PercentAccumulator();

    public void damage(Minecraft client, int entityId, int sourceCauseId,
            boolean otherAttacks, Response policy) {
        if (!context(client) || entityId != player.getId() || policy.mode() == ResponseMode.NONE) return;
        damageSequence++;
        clearWindow();
        if (otherAttacks || level.getEntity(sourceCauseId) instanceof Player) {
            damageTick = player.tickCount;
        }
    }

    /** APPLY is a handoff boundary. Only arm here; vanilla has not yet applied the packet. */
    public void motion(Minecraft client, int entityId, Response policy) {
        if (!context(client) || entityId != player.getId() || policy.mode() == ResponseMode.NONE) return;
        long age = (long) player.tickCount - damageTick;
        if (damageTick == Integer.MIN_VALUE || age < 0 || age > PAIR_WINDOW_TICKS
                || consumedSequence == damageSequence) return;
        consumedSequence = damageSequence;
        damageTick = Integer.MIN_VALUE;
        active = chance.test(policy.chance());
        armedTick = active ? player.tickCount : Integer.MIN_VALUE;
    }

    public void tick(Minecraft client, Response policy, Conditions conditions) {
        if (!context(client)) return;
        if (policy.mode() == ResponseMode.NONE || !eligible(client, conditions)) {
            clearWindow();
            return;
        }
        if (damageTick != Integer.MIN_VALUE && (long) player.tickCount - damageTick > PAIR_WINDOW_TICKS) {
            damageTick = Integer.MIN_VALUE;
        }
        if (active && (long) player.tickCount - armedTick >= ACTIVE_TICKS) clearWindow();
    }

    /** Runs after MoveFix and ordinary input consumers, at most once per logical player tick. */
    public void input(Minecraft client, MovementInputUpdatedEvent event,
            Response policy, Conditions conditions) {
        tick(client, policy, conditions);
        if (!active || player == null || appliedTick == player.tickCount) return;
        int hurt = player.hurtTime;
        if (hurt < policy.hurtMin() || hurt > policy.hurtMax()) return;
        Input input = event.input().keyPresses;
        if (!conditions.allows(player.onGround(), input.backward() && !input.forward(),
                player.isOnFire(), player.isUsingItem())) {
            clearWindow();
            return;
        }
        Vec3 current = player.getDeltaMovement();
        Vec3 horizontal;
        if (policy.mode() == ResponseMode.REVERSE) {
            horizontal = new Vec3(-current.x * policy.reverseStrength() / 100.0D,
                    0, -current.z * policy.reverseStrength() / 100.0D);
        } else {
            Vec3 direction = direction(client, input,
                    policy.mode() == ResponseMode.REDIRECT && !policy.redirectRequireInput());
            if (direction == null) return;
            if (policy.mode() == ResponseMode.REDIRECT) {
                horizontal = direction.scale(player.onGround()
                        ? policy.redirectGroundSpeed() : policy.redirectAirSpeed());
            } else {
                horizontal = new Vec3(current.x, 0, current.z).add(direction.scale(policy.pushAt(hurt)));
            }
        }
        player.setDeltaMovement(horizontal.x, current.y, horizontal.z);
        appliedTick = player.tickCount;
        if (policy.mode() != ResponseMode.PUSH) active = false;
    }

    public void clearWindow() {
        damageTick = Integer.MIN_VALUE;
        armedTick = Integer.MIN_VALUE;
        active = false;
    }

    public void reset() {
        clearWindow();
        level = null;
        player = null;
        entityId = Integer.MIN_VALUE;
        observedTick = Integer.MIN_VALUE;
        appliedTick = Integer.MIN_VALUE;
        damageSequence = consumedSequence = 0;
        chance = new PercentAccumulator();
    }

    private boolean context(Minecraft client) {
        LocalPlayer currentPlayer = client == null ? null : client.player;
        ClientLevel currentLevel = client == null ? null : client.level;
        if (currentPlayer == null || currentLevel == null) {
            reset();
            return false;
        }
        if (player != currentPlayer || level != currentLevel || entityId != currentPlayer.getId()
                || currentPlayer.tickCount < observedTick) {
            reset();
            player = currentPlayer;
            level = currentLevel;
            entityId = currentPlayer.getId();
        }
        observedTick = currentPlayer.tickCount;
        if (Freecam.INSTANCE.isActive() || Fly.INSTANCE.controlsMovement(client)) {
            clearWindow();
            return false;
        }
        return true;
    }

    private boolean eligible(Minecraft client, Conditions conditions) {
        Input input = player.input.keyPresses;
        return MinecraftClientAccess.screen(client) == null && player.isAlive()
                && !player.isSpectator() && !player.isPassenger() && !player.isFallFlying()
                && !player.isInWater() && !player.isInLava() && !player.isUsingItem()
                && conditions.allows(player.onGround(), input.backward() && !input.forward(),
                        player.isOnFire(), player.isUsingItem());
    }

    private Vec3 direction(Minecraft client, Input input, boolean allowForwardFallback) {
        int forward = input.forward() == input.backward() ? 0 : input.forward() ? 1 : -1;
        int sideways = input.left() == input.right() ? 0 : input.left() ? 1 : -1;
        if (forward == 0 && sideways == 0) {
            if (!allowForwardFallback) return null;
            double yaw = Math.toRadians(player.getYRot());
            return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        // These keys already inhabit the captured MoveFix yaw, not necessarily camera space.
        MoveFix.State movement = MoveFix.current(client);
        double yaw = Math.toRadians(movement.active() ? movement.yaw() : player.getYRot());
        double length = Math.hypot(forward, sideways);
        return new Vec3((sideways * Math.cos(yaw) - forward * Math.sin(yaw)) / length,
                0, (forward * Math.cos(yaw) + sideways * Math.sin(yaw)) / length);
    }
}
