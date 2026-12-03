package com.blanoir.tempos.client.module.impl.combat.silentaura.legacy;

import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.manager.combat.BlockingUse;
import com.blanoir.tempos.client.manager.combat.MeleeHitConfirmation;
import com.blanoir.tempos.client.manager.lease.RotationLease;
import com.blanoir.tempos.client.manager.placement.PlacementCoordinator;
import com.blanoir.tempos.client.manager.rotation.RotationManager;
import com.blanoir.tempos.client.manager.rotation.SilentPacketRotation;
import com.blanoir.tempos.client.module.impl.combat.Displace;
import com.blanoir.tempos.client.module.impl.combat.silentaura.*;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.render.animation.Animations;
import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.render.AnimationPulse;
import com.blanoir.tempos.client.utils.rotation.Rotation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;

/** Legacy use/release/attack/reblock lifecycle with independently triggered visual swings. */
public final class LegacyBlock {
    private static final BlockingUse USE = new BlockingUse();
    private static final AnimationPulse BLOCK_HIT =
            new AnimationPulse(120, System::nanoTime, Animations::combatSwingSpeed);
    private static final MeleeHitConfirmation HITS = new MeleeHitConfirmation();
    private static LivingEntity pendingAnimationTarget;
    private static LocalPlayer visualPlayer;
    private static ClientLevel visualLevel;
    private static Object visualConnection;
    private static int visualSlot = -1;
    private static Item visualItem;
    private static boolean visualConfirmedOnly;
    private static int releasedTick = Integer.MIN_VALUE;
    private static int blockedTick = Integer.MIN_VALUE;
    private static int attackReadyTick = Integer.MIN_VALUE;
    private static int reblockTick = Integer.MIN_VALUE;
    private static boolean lastLegacy;

    private LegacyBlock() {}

    public static void init() {
        EventBus.CLIENT_CONTEXT_CHANGED.register("LegacyBlock.context", event -> discard());
        EventBus.TICK.register(
                "LegacyBlock.tick",
                event -> {
                    pendingAnimationTarget = null;
                    refresh(event.client());
                });
        EventBus.PLAYER_UPDATE.register(
                "LegacyBlock.block",
                EventPriority.HIGHEST,
                event -> {
                    if (!event.isCancelled()) block(event.client());
                });
        EventBus.ATTACK_INPUT_PRE.register(
                "LegacyBlock.beforeAttack",
                EventPriority.HIGHEST,
                event -> {
                    if (!event.isCancelled()
                            && isEnabled()
                            && (USE.owned() || target(event.client()) != null)
                            && !beforeAttack(event.client())) event.cancel();
                });
        EventBus.ATTACK_ENTITY_PRE.register(
                "LegacyBlock.captureAttack",
                event -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client == null || !client.isSameThread() || event.attacker() != client.player)
                        return;
                    pendingAnimationTarget = null;
                    if (refreshVisuals(client) && !SilentAuraConfig.blockConfirmedOnly()
                            && target(client) != null
                            && event.target() instanceof LivingEntity attacked
                            && attacked.isAlive() && !attacked.isRemoved()
                            && client.level.getEntity(attacked.getId()) == attacked
                            && CombatReach.within(client, attacked, SilentAuraConfig.blockRange()))
                        pendingAnimationTarget = attacked;
                });
        EventBus.ATTACK_ENTITY_POST.register(
                "LegacyBlock.afterAttackVisual",
                event -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client == null || !client.isSameThread() || event.attacker() != client.player)
                        return;
                    boolean completed = refreshVisuals(client)
                            && !SilentAuraConfig.blockConfirmedOnly()
                            && pendingAnimationTarget != null
                            && event.target() == pendingAnimationTarget;
                    pendingAnimationTarget = null;
                    // Eligibility was captured before damage; killing attacks may finish too.
                    if (completed) BLOCK_HIT.enqueue();
                });
        EventBus.PACKET_SEND_POST.register(
                "LegacyBlock.attackSent",
                event -> {
                    if (!(event.packet() instanceof ServerboundAttackPacket attack)) return;
                    Minecraft client = Minecraft.getInstance();
                    if (client == null || !client.isSameThread() || client.getConnection() == null
                            || event.connection() != client.getConnection().getConnection()
                            || !refreshVisuals(client) || !SilentAuraConfig.blockConfirmedOnly()
                            || target(client) == null)
                        return;
                    var attacked = client.level.getEntity(attack.entityId());
                    if (attacked instanceof LivingEntity
                            && CombatReach.within(
                                    client, attacked, SilentAuraConfig.blockRange())) {
                        HITS.sent(attack.entityId(), System.nanoTime());
                    }
                });
        EventBus.PACKET_RECEIVE_APPLY.register(
                "LegacyBlock.damage",
                event -> {
                    if (!(event.packet() instanceof ClientboundDamageEventPacket damage)) return;
                    Minecraft client = Minecraft.getInstance();
                    if (client != null && client.isSameThread()
                            && event.listener() == client.getConnection()
                            && refreshVisuals(client)
                            && SilentAuraConfig.blockConfirmedOnly()
                            && HITS.confirm(
                                    damage.entityId(),
                                    damage.sourceCauseId(),
                                    damage.sourceDirectId(),
                                    client.player.getId(),
                                    System.nanoTime())) {
                        BLOCK_HIT.enqueue();
                    }
                });
        EventBus.USE_INPUT_PRE.register(
                "LegacyBlock.use",
                EventPriority.HIGHEST,
                event -> {
                    if (SilentPacketRotation.isInvokingSimulatedUse()
                            || USE.owned() && !USE.matches(event.client())) {
                        reset(event.client());
                    } else if (USE.owned()
                            || attackPending()
                            || canRun(event.client()) && reblockTick != Integer.MIN_VALUE
                            || ClientReady.world(event.client())
                                    && releasedTick == SilentAuraCombat.tickId()) {
                        // The owned use request already holds the sword block.
                        event.cancel();
                    }
                });
    }

    private static boolean legacy() {
        return SilentAuraConfig.legacyCombat();
    }

    private static boolean canRun(Minecraft client) {
        return isEnabled()
                && ClientReady.aliveGameplay(client)
                && client.player.getMainHandItem().is(ItemTags.SWORDS)
                && controls(client);
    }

    private static LivingEntity target(Minecraft client) {
        if (!canRun(client)) return null;
        LivingEntity target = SilentAuraRuntime.currentTarget(client);
        return target != null
                        && target.isAlive()
                        && client.level.getEntity(target.getId()) == target
                        && CombatReach.within(client, target, SilentAuraConfig.blockRange())
                ? target
                : null;
    }

    /** Chooses Aura's combat behavior even when its own blocking toggle is off. */
    public static boolean controls(Minecraft client) {
        return SilentAuraRuntime.activationHeld(client);
    }

    private static boolean refresh(Minecraft client) {
        refreshVisuals(client);
        boolean legacy = legacy();
        if (lastLegacy != legacy) reset(client);
        lastLegacy = legacy;
        if (!legacy) return false;
        if (USE.refresh(client)) {
            releasedTick = SilentAuraCombat.tickId();
            blockedTick = attackReadyTick = reblockTick = Integer.MIN_VALUE;
        }
        if (!canRun(client)
                || client.player.isUsingItem() && !USE.ownsNativeUse(client)
                || SilentPacketRotation.isBusy()
                || PlacementCoordinator.busy()) {
            reset(client);
            return false;
        }
        if (target(client) == null) {
            resetBlocking(client);
            return false;
        }
        return true;
    }

    private static void block(Minecraft client) {
        if (!refresh(client)) return;
        if (Displace.INSTANCE.holdsAuraAttack()) return;
        int tick = SilentAuraCombat.tickId();
        if (tick == releasedTick) return;
        if (attackPending() && tick <= attackReadyTick + 2) return;
        if (tick < reblockTick) return;
        attackReadyTick = Integer.MIN_VALUE;
        if (USE.owned()) return;
        if (!USE.canStart(client)) return;
        // Resolve the current action/movement window, never the preceding sent rotation.
        RotationManager.Decision decision = RotationManager.resolve();
        if (decision == null) return;
        Rotation rotation = decision.rotation();
        if (!RotationLease.holdManual(rotation)) return;
        if (USE.start(client, rotation)) blockedTick = tick;
    }

    public static boolean ownsNativeUse(Minecraft client) {
        return USE.ownsNativeUse(client);
    }

    public static boolean attackPending() {
        return attackReadyTick != Integer.MIN_VALUE;
    }

    /** A successful release opens a later attack window, never an attack in the same tick. */
    public static boolean beforeAttack(Minecraft client) {
        if (!isEnabled()) return true;
        int tick = SilentAuraCombat.tickId();
        if (tick == blockedTick || tick == releasedTick || tick < reblockTick) return false;
        if (USE.owned() && USE.stop(client)) {
            releasedTick = tick;
            attackReadyTick = tick + 1;
            return false;
        }
        return !attackPending() || tick >= attackReadyTick;
    }

    public static void afterAttack(Minecraft client) {
        attackReadyTick = Integer.MIN_VALUE;
        reblockTick = SilentAuraCombat.tickId() + 1;
    }

    public static boolean shouldRenderBlock(Minecraft client) {
        refreshVisuals(client);
        // Let killing blows finish even after the selector loses the dead target.
        return SilentAuraConfig.blockVisual()
                && (target(client) != null || legacy() && canRun(client) && BLOCK_HIT.active());
    }

    public static boolean attackAnimationOnly() {
        return isEnabled();
    }

    public static double animationProgress() {
        if (!refreshVisuals(Minecraft.getInstance())) return 0.0;
        return BLOCK_HIT.active() ? BLOCK_HIT.progress() : 0.0;
    }

    public static void reset(Minecraft client) {
        resetVisuals();
        resetBlocking(client);
    }

    private static boolean refreshVisuals(Minecraft client) {
        if (client == null || !client.isSameThread()) return false;
        if (!canRun(client) || !SilentAuraConfig.blockVisual()) {
            resetVisuals();
            return false;
        }
        int selected = client.player.getInventory().getSelectedSlot();
        Item current = client.player.getMainHandItem().getItem();
        boolean confirmedOnly = SilentAuraConfig.blockConfirmedOnly();
        if (visualPlayer != client.player || visualLevel != client.level
                || visualConnection != client.getConnection() || visualSlot != selected
                || visualItem != current || visualConfirmedOnly != confirmedOnly) {
            resetVisuals();
            visualPlayer = client.player;
            visualLevel = client.level;
            visualConnection = client.getConnection();
            visualSlot = selected;
            visualItem = current;
            visualConfirmedOnly = confirmedOnly;
        }
        return true;
    }

    /** Clears feedback state without changing native sword use/release timing. */
    public static void resetVisuals() {
        BLOCK_HIT.reset();
        HITS.reset();
        pendingAnimationTarget = null;
        visualPlayer = null;
        visualLevel = null;
        visualConnection = null;
        visualSlot = -1;
        visualItem = null;
    }

    public static void suspend() {
        discard();
    }

    private static void resetBlocking(Minecraft client) {
        if (USE.stop(client)) releasedTick = SilentAuraCombat.tickId();
        blockedTick = attackReadyTick = reblockTick = Integer.MIN_VALUE;
    }

    private static void discard() {
        USE.discard();
        resetVisuals();
        releasedTick = Integer.MIN_VALUE;
        blockedTick = attackReadyTick = reblockTick = Integer.MIN_VALUE;
    }

    public static boolean isEnabled() {
        return legacy() && SilentAuraRuntime.enabled() && SilentAuraConfig.block();
    }
}
