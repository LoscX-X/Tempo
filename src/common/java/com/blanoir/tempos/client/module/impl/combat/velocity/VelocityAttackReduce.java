package com.blanoir.tempos.client.module.impl.combat.velocity;

import com.blanoir.tempos.client.input.PhysicalInput;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.manager.combat.CombatGeometry;
import com.blanoir.tempos.client.manager.combat.CombatModuleCoordinator;
import com.blanoir.tempos.client.manager.input.CombatInputController;
import com.blanoir.tempos.client.manager.lease.RotationLease;
import com.blanoir.tempos.client.manager.targeting.Targeting;
import com.blanoir.tempos.client.module.impl.combat.AutoClicker;
import com.blanoir.tempos.client.module.impl.combat.TriggerBot;
import com.blanoir.tempos.client.module.impl.combat.critical.Critical;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.ReducePolicy;
import com.blanoir.tempos.client.module.impl.misc.Freecam;
import com.blanoir.tempos.client.module.impl.movement.Fly;
import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.raytrace.EntityRaycast;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Finite damage-paired attack opportunity; vanilla alone changes horizontal motion. */
public final class VelocityAttackReduce {
    private static final int PAIR_WINDOW_TICKS = 2;

    private LocalPlayer player;
    private ClientLevel level;
    private Object connection;
    private int entityId = Integer.MIN_VALUE;
    private int observedTick = Integer.MIN_VALUE;
    private long damageSequence;
    private long consumedSequence;
    private int damageTick = Integer.MIN_VALUE;
    private int armedTick = Integer.MIN_VALUE;
    private int attemptedTick = Integer.MIN_VALUE;
    private int attackTick = Integer.MIN_VALUE;
    private int effectiveAttacks;
    private AttackCall attackCall;

    public void damage(Minecraft client, int entityId, int sourceCauseId, boolean otherAttacks) {
        if (!context(client) || entityId != player.getId()) return;
        damageSequence++;
        clearWindow();
        if (otherAttacks || level.getEntity(sourceCauseId) instanceof Player) damageTick = player.tickCount;
    }

    /** Arms at the main-thread handoff; the input stage observes vanilla's later motion. */
    public void motion(Minecraft client, int entityId) {
        if (!context(client) || entityId != player.getId()) return;
        long age = (long) player.tickCount - damageTick;
        if (damageTick == Integer.MIN_VALUE || age < 0 || age > PAIR_WINDOW_TICKS
                || consumedSequence == damageSequence) return;
        consumedSequence = damageSequence;
        damageTick = Integer.MIN_VALUE;
        armedTick = player.tickCount;
        effectiveAttacks = 0;
    }

    public void tick(Minecraft client, ReducePolicy policy) {
        if (!context(client)) return;
        if (!eligible(client)) {
            clearWindow();
            return;
        }
        if (damageTick != Integer.MIN_VALUE && (long) player.tickCount - damageTick > PAIR_WINDOW_TICKS) {
            damageTick = Integer.MIN_VALUE;
        }
        if (armedTick != Integer.MIN_VALUE && ((long) player.tickCount - armedTick >= policy.windowTicks()
                || effectiveAttacks >= policy.maxAttacks())) clearWindow();
    }

    /** One optional input-stage submission per player tick; dispatch return is not a reduction. */
    public void input(Minecraft client, ReducePolicy policy) {
        tick(client, policy);
        if (!policy.automaticAttack() || !canReduce(client) || attemptedTick == player.tickCount) return;
        attemptedTick = player.tickCount;
        if (attackTick == player.tickCount || CombatModuleCoordinator.isAuraActive()
                || TriggerBot.INSTANCE.isEnabled() || AutoClicker.INSTANCE.isEnabled()
                || PhysicalInput.isGameplayKeyDown(client, client.options.keyAttack)
                || CombatInputController.isDown(client, client.options.keyAttack)
                || CombatInputController.isInvokingTargetAttack()
                || Critical.INSTANCE.isAimingWindowActive()
                || RotationLease.submission() != null || RotationLease.manualRotation() != null
                || player.getAttackStrengthScale(0) < 1) return;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1);
        double range = CombatReach.vanillaEntityInteractionRange(player);
        Entity target = CombatGeometry.findTargetOnRay(client, eye, look, range,
                entity -> entity.isPickable() && !entity.isSpectator(), false);
        if (!Targeting.isEnemyPlayer(client, target)
                || CombatGeometry.traceEntity(client, eye, look, range, target, false)
                        != EntityRaycast.EntityRayState.HIT) return;
        EntityHitResult hit = CombatGeometry.attackHit(client, target, eye, look, range);
        if (hit != null) CombatInputController.attackTargetNow(client, hit, true);
    }

    /** Capture ownership now; vanilla will clear sprint before the RETURN hook. */
    public void beginAttack(Minecraft client, Object owner, boolean enabled, ReducePolicy policy) {
        if (client == null || !client.isSameThread() || client.player == null || owner != client.player) return;
        attackCall = null;
        if (!context(client) || owner != player) return;
        attackTick = player.tickCount;
        if (!enabled) return;
        tick(client, policy);
        if (canReduce(client)) {
            attackCall = new AttackCall(player, damageSequence, player.getDeltaMovement(), policy.maxAttacks());
        }
    }

    /** Confirm the native nonzero X/Z ×.6 and sprint-stop branch before KeepSprint can restore it. */
    public boolean finishAttack(Minecraft client, Object owner) {
        if (client == null || !client.isSameThread() || client.player == null || owner != client.player) return false;
        AttackCall call = attackCall;
        attackCall = null;
        if (call == null || !context(client) || owner != call.player() || player != call.player()
                || damageSequence != call.damageSequence()) return false;
        Vec3 before = call.velocity();
        Vec3 after = player.getDeltaMovement();
        double originalSpeed = Math.hypot(before.x, before.z);
        double reducedSpeed = Math.hypot(after.x, after.z);
        if (!Double.isFinite(originalSpeed) || originalSpeed <= 0 || !(reducedSpeed < originalSpeed)
                || player.isSprinting() || !same(after.x, before.x * .6)
                || !same(after.z, before.z * .6) || !same(after.y, before.y)) return false;
        effectiveAttacks++;
        if (effectiveAttacks >= call.maxAttacks()) clearWindow();
        return true;
    }

    public void clearWindow() {
        damageTick = Integer.MIN_VALUE;
        armedTick = Integer.MIN_VALUE;
        effectiveAttacks = 0;
        attackCall = null;
    }

    public void reset() {
        clearWindow();
        player = null;
        level = null;
        connection = null;
        entityId = Integer.MIN_VALUE;
        observedTick = attemptedTick = attackTick = Integer.MIN_VALUE;
        damageSequence = consumedSequence = 0;
    }

    private boolean context(Minecraft client) {
        LocalPlayer currentPlayer = client == null ? null : client.player;
        ClientLevel currentLevel = client == null ? null : client.level;
        Object currentConnection = client == null ? null : client.getConnection();
        if (currentPlayer == null || currentLevel == null || currentConnection == null) {
            reset();
            return false;
        }
        if (player != currentPlayer || level != currentLevel || connection != currentConnection
                || entityId != currentPlayer.getId() || currentPlayer.tickCount < observedTick) {
            reset();
            player = currentPlayer;
            level = currentLevel;
            connection = currentConnection;
            entityId = currentPlayer.getId();
        }
        observedTick = currentPlayer.tickCount;
        if (Freecam.INSTANCE.isActive() || Fly.INSTANCE.controlsMovement(client)) {
            clearWindow();
            return false;
        }
        return true;
    }

    private boolean canReduce(Minecraft client) {
        return armedTick != Integer.MIN_VALUE && player != null && player.hurtTime > 0
                && player.isSprinting() && eligible(client);
    }

    private boolean eligible(Minecraft client) {
        return ClientReady.aliveGameplay(client, player) && player.isAlive() && client.isWindowActive()
                && !client.isPaused() && !CombatModuleCoordinator.automationSuspended()
                && !player.isSpectator() && !player.isPassenger() && !player.getAbilities().flying
                && !player.isFallFlying() && !player.isUsingItem() && !player.isInWater()
                && !player.isInLava() && !player.onClimbable()
                && !Freecam.INSTANCE.isActive() && !Fly.INSTANCE.controlsMovement(client);
    }

    private static boolean same(double actual, double expected) {
        double scale = Math.max(1, Math.max(Math.abs(actual), Math.abs(expected)));
        return Math.abs(actual - expected) <= 1.0E-9 * scale;
    }

    private record AttackCall(LocalPlayer player, long damageSequence, Vec3 velocity, int maxAttacks) {}
}
