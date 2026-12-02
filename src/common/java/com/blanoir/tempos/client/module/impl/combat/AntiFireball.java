package com.blanoir.tempos.client.module.impl.combat;

import com.blanoir.tempos.client.chat.ClientChat;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.event.network.PacketSendEvent;
import com.blanoir.tempos.client.input.PhysicalInput;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.manager.combat.CombatModuleCoordinator;
import com.blanoir.tempos.client.manager.input.CombatInputController;
import com.blanoir.tempos.client.manager.lease.RotationLease;
import com.blanoir.tempos.client.manager.network.DelayedValueQueue;
import com.blanoir.tempos.client.manager.placement.PlacementCoordinator;
import com.blanoir.tempos.client.manager.rotation.RotationManager;
import com.blanoir.tempos.client.manager.rotation.RotationRequest;
import com.blanoir.tempos.client.manager.targeting.Targeting;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.misc.Freecam;
import com.blanoir.tempos.client.module.impl.world.scaffold.ScaffoldManager;
import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.combat.CombatShape;
import com.blanoir.tempos.client.utils.math.RandomRange;
import com.blanoir.tempos.client.utils.raytrace.EntityRaycast;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.AimAngles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Reflects approaching large fireballs through the native attack action. */
@ModuleInfo(
        category = ModuleCategory.COMBAT,
        description = "Attacks approaching fireballs, optionally aiming with a silent rotation.")
public final class AntiFireball extends ClientFeature {
    public static final AntiFireball INSTANCE = new AntiFireball();

    private final BooleanSetting enabled = bool("enabled", false);
    private final BooleanSetting noRotate = bool("noRotate", true);
    private final DoubleSetting range = number("range", 4, 0, 6);
    private final IntSetting delay = integer("delay", 60, 0, 400);
    private final BooleanSetting advanced = bool("advanced", false);
    private final IntSetting extraDelay = integer("extraDelay", 60, 0, 400);
    private final IntSetting minimumAge = integer("minimumAge", 10, 0, 20);
    private final BooleanSetting pauseWhileMining = bool("pauseWhileMining", false);
    private final DoubleSetting preAimRange = number("preAimRange", 4, 0, 15);
    private final DoubleSetting turnSpeed = number("turnSpeed", 90, 1, 180);
    private final RotationLease rotation =
            new RotationLease(
                    "AntiFireball",
                    RotationLease.PRIORITY_SCRIPT_PLACEMENT - 1,
                    this::canPublishRotation,
                    this::publishRotation);

    private LocalPlayer player;
    private ClientLevel level;
    private Object connection;
    private LargeFireball target;
    private Rotation aim;
    private RotationManager.Sent sent;
    private boolean previousNoRotate = true;
    private long generation;
    private long nextAttackAt;
    private LocalPlayer lastAttemptPlayer;
    private int lastAttemptTick = Integer.MIN_VALUE;
    private Attempt attempt;
    private ServerboundAttackPacket attackPacket;

    private record Attempt(LargeFireball target, long generation, RotationManager.Sent sent) {}

    private AntiFireball() {
        super("antifireball", "AntiFireball");
    }

    @Override
    public void registerEvents() {
        EventBus.PLAYER_UPDATE.register(
                "AntiFireball.update",
                EventPriority.LOWEST,
                event -> {
                    if (!event.isCancelled()) tick(event.client());
                });
        EventBus.TICK.register(
                "AntiFireball.cleanup",
                event -> {
                    if (player != null && (!enabled.get() || !ready(event.client())))
                        reset(event.client());
                });
        EventBus.CLIENT_CONTEXT_CHANGED.register("AntiFireball.context", event -> reset(event.client()));
        EventBus.PACKET_SEND_POST.register(
                "AntiFireball.rotationSent", EventPriority.LOW, this::recordSent);
        EventBus.PACKET_SEND_PRE.register(
                "AntiFireball.captureAttack",
                EventPriority.HIGHEST,
                event -> {
                    Attempt current = attempt;
                    if (current != null && attackPacket == null && !event.isCancelled()
                            && !DelayedValueQueue.isReplaying() && currentSendContext(event)
                            && event.packet() instanceof ServerboundAttackPacket packet
                            && packet.entityId() == current.target().getId())
                        attackPacket = packet;
                });
        EventBus.PACKET_SEND_PRE.register(
                "AntiFireball.revalidateSend",
                EventPriority.LOWEST,
                event -> {
                    Attempt current = attempt;
                    if (current == null || event.packet() != attackPacket || event.isCancelled()
                            || DelayedValueQueue.isReplaying()) return;
                    Minecraft client = Minecraft.getInstance();
                    if (!currentSendContext(event) || !validAttempt(client, current)
                            || attackHit(client, current.target(), current.sent()) == null)
                        event.cancel();
                });
        EventBus.ATTACK_INPUT_PRE.register(
                "AntiFireball.revalidate",
                EventPriority.LOWEST,
                event -> {
                    Attempt current = attempt;
                    if (current != null
                            && CombatInputController.isInvokingTargetAttack()
                            && (!validAttempt(event.client(), current)
                                    || attackHit(event.client(), current.target(), current.sent()) == null))
                        event.cancel();
                });
    }

    private boolean ready(Minecraft client) {
        return ClientReady.aliveGameplay(client)
                && client.isSameThread()
                && client.isWindowActive()
                && !client.isPaused()
                && !client.player.isSpectator()
                && !client.player.isUsingItem()
                && !Freecam.INSTANCE.isEnabled()
                && !CombatModuleCoordinator.automationSuspended()
                && Targeting.currentTarget(client) == null
                && !ScaffoldManager.enabled()
                && !PlacementCoordinator.busy()
                && !PhysicalInput.isGameplayKeyDown(client, client.options.keyAttack)
                && !PhysicalInput.isGameplayKeyDown(client, client.options.keyUse)
                && (!pauseWhileMining.get() || !client.gameMode.isDestroying());
    }

    private void tick(Minecraft client) {
        if (!enabled.get() || !ready(client)) {
            if (player != null) reset(client);
            return;
        }
        if (player != client.player || level != client.level || connection != client.getConnection()) {
            reset(client);
            player = client.player;
            level = client.level;
            connection = client.getConnection();
            nextAttackAt = nextDeadline(System.nanoTime());
        }
        boolean withoutRotation = noRotate.get();
        if (withoutRotation != previousNoRotate) {
            clearTarget();
            previousNoRotate = withoutRotation;
        }
        if (RotationLease.manualRotation() != null
                || (withoutRotation ? RotationLease.hasSilentRotation() : RotationLease.busyFor(rotation))) {
            clearTarget();
            return;
        }
        double scanRange = withoutRotation ? range.get() : Math.max(range.get(), preAimRange.get());
        LargeFireball selected = selectTarget(client, scanRange);
        if (selected != target) {
            clearTarget();
            target = selected;
        }
        if (target == null) return;
        RotationManager.Sent proof = withoutRotation ? null : sent;
        if ((withoutRotation || rotation.active() && proof != null)
                && (lastAttemptPlayer != player || lastAttemptTick != player.tickCount)
                && System.nanoTime() - nextAttackAt >= 0) {
            EntityHitResult hit = attackHit(client, target, proof);
            if (hit != null) attack(client, hit, proof);
        }
        if (!withoutRotation && target != null && enabled.get() && ready(client)) prepareRotation(client);
    }

    private LargeFireball selectTarget(Minecraft client, double scanRange) {
        if (scanRange <= 0) return null;
        Vec3 eye = player.getEyePosition();
        LargeFireball nearest = null;
        double distance = scanRange * scanRange;
        for (Entity entity : level.getEntities(player, new AABB(eye, eye).inflate(scanRange),
                candidate -> candidate instanceof LargeFireball)) {
            LargeFireball candidate = (LargeFireball) entity;
            if (!validTarget(client, candidate)) continue;
            double current = candidate.getBoundingBox().distanceToSqr(eye);
            if (current <= distance) {
                nearest = candidate;
                distance = current;
            }
        }
        return nearest;
    }

    private boolean validTarget(Minecraft client, LargeFireball candidate) {
        if (candidate == null || player == null || level == null
                || client.player != player || client.level != level
                || client.getConnection() != connection || candidate.isRemoved() || !candidate.isAlive()
                || candidate.tickCount < minimumAge.get() || !candidate.isAttackable()
                || !candidate.isPickable() || level.getEntity(candidate.getId()) != candidate) return false;
        Vec3 center = candidate.getBoundingBox().getCenter();
        Vec3 eye = player.getEyePosition();
        // Compare the current center with its previous position at the current velocity.
        return center.distanceToSqr(eye)
                <= center.subtract(candidate.getDeltaMovement()).distanceToSqr(eye) + 1.0E-9D;
    }

    private EntityHitResult attackHit(
            Minecraft client, LargeFireball candidate, RotationManager.Sent proof) {
        if (!validTarget(client, candidate)) return null;
        if (!noRotate.get()) {
            RotationManager.Sent latest = RotationManager.latest();
            if (proof == null || !proof.valid() || !rotation.active()
                    || RotationLease.busyFor(rotation) || !latest.valid()
                    || latest.sequence() != proof.sequence()) return null;
        } else if (proof != null || RotationLease.hasSilentRotation()
                || RotationLease.manualRotation() != null) return null;
        double reach = CombatReach.entityInteractionRange(client, range.get());
        if (!CombatReach.within(client, candidate, reach)) return null;
        Vec3 eye = player.getEyePosition();
        Vec3 look = proof == null
                ? candidate.getBoundingBox().getCenter().subtract(eye)
                : Vec3.directionFromRotation(proof.pitch(), proof.yaw());
        if (look.lengthSqr() < 1.0E-9D || reach <= 0) return null;
        Vec3 end = eye.add(look.normalize().scale(reach));
        EntityHitResult first = EntityRaycast.findEntity(
                client, eye, end, reach, false, EntitySelector.CAN_BE_PICKED);
        if (first == null || first.getEntity() != candidate) return null;
        Vec3 contact = CombatShape.contact(candidate.getBoundingBox(), eye, end);
        return contact == null ? null : new EntityHitResult(candidate, contact);
    }

    private void attack(Minecraft client, EntityHitResult hit, RotationManager.Sent proof) {
        Attempt current = new Attempt(target, generation, proof);
        lastAttemptPlayer = player;
        lastAttemptTick = player.tickCount;
        attempt = current;
        attackPacket = null;
        try {
            // The native action keeps its cancellation, weapon range and attack/swing order.
            boolean completed = CombatInputController.attackTargetNow(client, hit, true);
            if (completed && current.generation() == generation)
                nextAttackAt = nextDeadline(System.nanoTime());
        } finally {
            attempt = null;
            attackPacket = null;
        }
    }

    private static boolean currentSendContext(PacketSendEvent.Pre event) {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.isSameThread() && client.getConnection() != null
                && event.connection() == client.getConnection().getConnection();
    }

    private boolean validAttempt(Minecraft client, Attempt current) {
        return enabled.get() && ready(client) && current.generation() == generation
                && current.target() == target && noRotate.get() == (current.sent() == null)
                && CombatInputController.attackInputTarget(client) == current.target();
    }

    private void prepareRotation(Minecraft client) {
        // A committed window is immutable, including a release deferred after target loss.
        if (RotationLease.submission() != null) return;
        Rotation desired = AimAngles.rotationTo(player.getEyePosition(), target.getBoundingBox().getCenter());
        if (!rotation.acquire(new RotationRequest(desired.yaw(), desired.pitch(), 1, .1F, null),
                new Rotation(player.getYRot(), player.getXRot()), start -> aim = start)) {
            clearTarget();
            return;
        }
        Rotation base = RotationManager.start(aim);
        float speed = (float) turnSpeed.get();
        aim = new Rotation(
                base.yaw() + Math.clamp(Mth.wrapDegrees(desired.yaw() - base.yaw()), -speed, speed),
                Math.clamp(base.pitch() + Math.clamp(desired.pitch() - base.pitch(), -speed, speed), -90, 90));
    }

    private boolean canPublishRotation() {
        Minecraft client = Minecraft.getInstance();
        return enabled.get() && !noRotate.get() && aim != null && ready(client)
                && validTarget(client, target) && !RotationLease.busyFor(rotation);
    }

    private void publishRotation() {
        rotation.commit(aim, false, true);
    }

    private void recordSent(PacketSendEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || !client.isSameThread() || player == null || target == null
                || aim == null || noRotate.get()
                || client.player != player || client.level != level || client.getConnection() != connection
                || event.connection() != player.connection.getConnection()
                || !(event.packet() instanceof ServerboundMovePlayerPacket)
                || !RotationManager.sentFor(rotation, event.packet())) return;
        sent = RotationManager.latest();
    }

    private long nextDeadline(long now) {
        int base = delay.get();
        int extra = base == 0 ? 0 : RandomRange.betweenInclusive(0, extraDelay.get());
        return now + (base + extra) * 1_000_000L;
    }

    private void clearTarget() {
        generation++;
        target = null;
        aim = null;
        sent = null;
        rotation.cancelPending();
        rotation.release();
    }

    /** Clears only this feature's selection and lease; an in-progress native action revalidates. */
    public void reset(Minecraft client) {
        if (client == null || client.level == null || client.player != lastAttemptPlayer
                || lastAttemptPlayer != null && lastAttemptPlayer.level() != client.level) {
            lastAttemptPlayer = null;
            lastAttemptTick = Integer.MIN_VALUE;
        }
        clearTarget();
        player = null;
        level = null;
        connection = null;
        previousNoRotate = noRotate.get();
        nextAttackAt = 0;
    }

    @Override
    public boolean isEnabled() {
        return enabled.get();
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        enabled.set(value);
        reset(client);
        ClientChat.send(client, "AntiFireball " + (value ? "enabled" : "disabled") + ".");
        return 1;
    }

    private int setNoRotate(Minecraft client, boolean value) {
        noRotate.set(value);
        reset(client);
        return 1;
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            noRotate.describeStored("no_rotate", "No rotate", this::setNoRotate),
            range.describeStored("range", "Range", .1, (client, value) -> { range.set(value); return 1; }),
            delay.describeStored("delay", "Delay (ms)", 1, (client, value) -> { delay.set(value); return 1; }),
            advanced.describeStored("advanced", "Advanced", (client, value) -> { advanced.set(value); return 1; }),
            extraDelay.describeStored("extra_delay", "Extra random delay (ms)", 1,
                    (client, value) -> { extraDelay.set(value); return 1; }).visibleWhen(advanced::get),
            minimumAge.describeStored("minimum_age", "Minimum age (ticks)", 1,
                    (client, value) -> { minimumAge.set(value); return 1; }).visibleWhen(advanced::get),
            pauseWhileMining.describeStored("pause_while_mining", "Pause while mining",
                    (client, value) -> { pauseWhileMining.set(value); return 1; }).visibleWhen(advanced::get),
            preAimRange.describeStored("pre_aim_range", "Pre-aim range", .1,
                    (client, value) -> { preAimRange.set(value); return 1; })
                    .visibleWhen(() -> advanced.get() && !noRotate.get()),
            turnSpeed.describeStored("turn_speed", "Turn speed (degrees/tick)", 1,
                    (client, value) -> { turnSpeed.set(value); return 1; })
                    .visibleWhen(() -> advanced.get() && !noRotate.get())
        };
    }

    private static BooleanSetting bool(String key, boolean value) {
        return new BooleanSetting.Builder().name("antifireball." + key).defaultValue(value).build();
    }

    private static DoubleSetting number(String key, double value, double min, double max) {
        return new DoubleSetting.Builder().name("antifireball." + key).defaultValue(value).range(min, max).build();
    }

    private static IntSetting integer(String key, int value, int min, int max) {
        return new IntSetting.Builder().name("antifireball." + key).defaultValue(value).range(min, max).build();
    }
}
