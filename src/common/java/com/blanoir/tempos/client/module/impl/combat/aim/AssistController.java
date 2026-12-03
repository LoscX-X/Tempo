package com.blanoir.tempos.client.module.impl.combat.aim;

import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.combat.PickResultEvent;
import com.blanoir.tempos.client.event.frame.FrameEvent;
import com.blanoir.tempos.client.event.network.PacketSendEvent;
import com.blanoir.tempos.client.manager.lease.RotationLease;
import com.blanoir.tempos.client.manager.rotation.RotationManager;
import com.blanoir.tempos.client.manager.rotation.RotationQuantizer;
import com.blanoir.tempos.client.manager.rotation.RotationRequest;
import com.blanoir.tempos.client.manager.targeting.Targeting;
import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.combat.CombatShape;
import com.blanoir.tempos.client.utils.raytrace.EntityRaycast;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.AimAngles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Tick-based selection and render-frame dynamics for the three additional assist modes. */
final class AssistController {
    private static final float RETURN_TOLERANCE = .35F;

    private final AssistSettings settings;
    private final BooleanSupplier enabled;
    private final Supplier<AssistDynamics.Mode> mode;
    private final AssistDynamics dynamics = new AssistDynamics();
    private final RotationLease rotation;
    private AssistDynamics.Mode previousMode;
    private LocalPlayer player;
    private Object level;
    private Object connection;
    private Player target;
    private Vec3 previousPoint;
    private Vec3 currentPoint;
    private int lockTicks;
    private int clickWarmupTicks;
    private boolean shouldPull;
    private Rotation silentAim;
    private boolean returning;
    private RotationManager.Sent sent;
    private LocalPlayer mousePlayer;
    private float mouseYaw;
    private float mousePitch;
    private double mouseYawBudget;
    private double mousePitchBudget;
    private double pendingYaw;
    private double pendingPitch;
    private int aimIdleTicks;

    AssistController(AssistSettings settings, BooleanSupplier enabled, Supplier<AssistDynamics.Mode> mode) {
        this.settings = settings;
        this.enabled = enabled;
        this.mode = mode;
        this.rotation = new RotationLease(
                "AimAssist", RotationLease.PRIORITY_CONTINUOUS_COMBAT - 1,
                this::canPublish, settings.keepMoveDirection::get, this::publish);
    }

    void registerEvents() {
        EventBus.TICK_END.register("AimAssist.target", event -> tick(event.client()));
        EventBus.MOUSE_MOTION_PRE.register("AimAssist.mouse.pre", event -> mousePre());
        EventBus.MOUSE_MOTION_POST.register("AimAssist.mouse.post", event -> mousePost());
        EventBus.PACKET_SEND_POST.register("AimAssist.sent", this::recordSent);
        EventBus.PICK_RESULT.register("AimAssist.pick", this::pick);
    }

    private void tick(Minecraft client) {
        AssistDynamics.Mode currentMode = mode.get();
        if (!enabled.getAsBoolean() || currentMode == null || !ready(client)) {
            reset();
            return;
        }
        synchronize(client, currentMode);
        if (aimIdleTicks > 0) pendingYaw = pendingPitch = 0;
        aimIdleTicks = Math.min(aimIdleTicks + 1, Integer.MAX_VALUE - 1);
        int age = lockTicks = Math.min(lockTicks + 1, Integer.MAX_VALUE - 1);
        if (currentMode != AssistDynamics.Mode.SILENT && settings.sprinting.get() && !player.isSprinting()) {
            pausePull();
            return;
        }
        boolean attackDown = client.options.keyAttack.isDown();
        if (settings.mousePressed.get()) {
            if (!attackDown) {
                clickWarmupTicks = ThreadLocalRandom.current().nextBoolean() ? 2 : 1;
                clearTarget();
                return;
            }
            if (currentMode != AssistDynamics.Mode.SILENT && clickWarmupTicks > 0) {
                clickWarmupTicks--;
                clearTarget();
                return;
            }
        }
        if (settings.disableWhileBreaking.get() && attackDown
                && client.hitResult != null && client.hitResult.getType() == HitResult.Type.BLOCK) {
            pausePull();
            return;
        }
        if (settings.holdingWeapon.get() && !Targeting.isHoldingTriggerWeapon(client)) {
            clearTarget();
            return;
        }

        // Selection uses the camera direction while silent output is active, as the source does.
        Rotation reference = new Rotation(player.getYRot(), player.getXRot());
        AssistTargeting.Candidate kept = target == null ? null
                : AssistTargeting.evaluate(client, target, settings, reference, true);
        if (target != null && kept == null) clearTarget();
        boolean rescan = age > settings.delayTicks()
                && (kept == null || settings.targetMode.get() == AssistSettings.TargetMode.SWITCH);
        if (rescan) {
            AssistTargeting.Candidate best = null;
            for (Player candidate : client.level.players()) {
                AssistTargeting.Candidate evaluated = AssistTargeting.evaluate(
                        client, candidate, settings, reference, false);
                if (evaluated != null && AssistTargeting.better(evaluated, best, settings)) best = evaluated;
            }
            if (best == null) clearTarget();
            else accept(best);
        } else if (kept != null) {
            accept(kept);
        } else {
            shouldPull = false;
        }
    }

    private void accept(AssistTargeting.Candidate candidate) {
        boolean changed = target != candidate.entity();
        if (changed) {
            target = candidate.entity();
            lockTicks = 0;
            previousPoint = currentPoint = candidate.aimPoint();
            sent = null;
        } else {
            previousPoint = currentPoint;
            currentPoint = candidate.aimPoint();
        }
        shouldPull = candidate.shouldPull();
        if (!shouldPull && silentAim != null && rotation.active()) returning = true;
    }

    private void pausePull() {
        shouldPull = false;
        if (silentAim != null && rotation.active()) returning = true;
    }

    void frame(FrameEvent event) {
        double yawBudget = mouseYawBudget;
        double pitchBudget = mousePitchBudget;
        mouseYawBudget = mousePitchBudget = 0;
        Minecraft client = event.client();
        AssistDynamics.Mode currentMode = mode.get();
        if (!enabled.getAsBoolean() || currentMode == null || !ready(client)) {
            reset();
            return;
        }
        synchronize(client, currentMode);
        if (silentAim != null && !rotation.active()) discardSilent();
        if (shouldPull && !AssistTargeting.validEntity(client, target, settings)) clearTarget();

        if (!shouldPull || currentPoint == null || previousPoint == null) {
            if (currentMode == AssistDynamics.Mode.SILENT) returnToCamera(client, event.deltaSeconds());
            else discardSilent();
            return;
        }

        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        partial = Float.isFinite(partial) ? Math.clamp(partial, 0F, 1F) : 1F;
        Rotation desired = AimAngles.rotationTo(
                player.getEyePosition(partial), previousPoint.lerp(currentPoint, partial));
        if (currentMode == AssistDynamics.Mode.SILENT) {
            if (!acquire(client, desired)) return;
            returning = false;
            silentAim = step(currentMode, silentAim, desired, event.deltaSeconds(), 0, 0,
                    settings.minimumHalfFov(), settings.randomization.get() / 100D, false);
        } else {
            discardSilent();
            if (RotationLease.hasSilentRotation()) return;
            Rotation pending = new Rotation((float) (player.getYRot() + pendingYaw),
                    (float) (player.getXRot() + pendingPitch));
            AssistDynamics.Delta delta = dynamics.stepDelta(currentMode, pending, desired,
                    settings.horizontalSpeed.get(), settings.verticalSpeed.get(), settings.minimumHalfFov(),
                    settings.randomization.get() / 100D, event.deltaSeconds(), System.nanoTime() * 1E-9D,
                    yawBudget, pitchBudget, settings.mouseMoved.get());
            applyCameraStep(delta.yaw(), delta.pitch());
        }
    }

    private void applyCameraStep(double yawDelta, double pitchDelta) {
        pendingYaw += yawDelta;
        pendingPitch += pitchDelta;
        aimIdleTicks = 0;
        double grid = RotationQuantizer.mouseStep();
        if (!Double.isFinite(grid) || grid <= 0) return;
        double yaw = truncateToGrid(pendingYaw, grid);
        double pitch = truncateToGrid(pendingPitch, grid);
        pendingYaw -= yaw;
        pendingPitch -= pitch;
        if (yaw == 0D && pitch == 0D) return;
        player.setYRot((float) (player.getYRot() + yaw));
        double unclampedPitch = player.getXRot() + pitch;
        player.setXRot((float) Math.clamp(unclampedPitch, -90D, 90D));
        // The source's frame application updates current and previous view angles together.
        player.yRotO = player.getYRot();
        player.xRotO = player.getXRot();
        if (unclampedPitch < -90D || unclampedPitch > 90D) pendingPitch = 0;
    }

    private static double truncateToGrid(double angle, double grid) {
        return (angle < 0 ? Math.ceil(angle / grid) : Math.floor(angle / grid)) * grid;
    }

    private Rotation step(AssistDynamics.Mode currentMode, Rotation current, Rotation desired,
            double seconds, double yawBudget, double pitchBudget, double deadZone,
            double randomization, boolean requireMouse) {
        return dynamics.step(currentMode, current, desired, settings.horizontalSpeed.get(),
                settings.verticalSpeed.get(), deadZone, randomization, seconds, System.nanoTime() * 1E-9D,
                yawBudget, pitchBudget, requireMouse);
    }

    private boolean acquire(Minecraft client, Rotation desired) {
        RotationLease.Submission committed = RotationLease.submission();
        if (committed != null) {
            if (committed.lease() == rotation && rotation.active()) return true;
            discardSilent();
            return false;
        }
        if (!rotation.acquire(new RotationRequest(desired.yaw(), desired.pitch(), 1, RETURN_TOLERANCE, null),
                new Rotation(player.getYRot(), player.getXRot()), start -> {
                    silentAim = start;
                    sent = null;
                })) {
            discardSilent();
            return false;
        }
        return true;
    }

    private void returnToCamera(Minecraft client, double seconds) {
        if (silentAim == null || !rotation.active()) {
            discardSilent();
            return;
        }
        Rotation camera = new Rotation(
                silentAim.yaw() + Mth.wrapDegrees(player.getYRot() - silentAim.yaw()), player.getXRot());
        if (!acquire(client, camera)) return;
        returning = true;
        silentAim = step(AssistDynamics.Mode.SILENT, silentAim, camera, seconds, 0, 0, 0, 0, false);
        if (near(silentAim, camera)) silentAim = camera;
    }

    private boolean canPublish() {
        Minecraft client = Minecraft.getInstance();
        return enabled.getAsBoolean() && mode.get() == AssistDynamics.Mode.SILENT
                && ready(client) && sameContext(client) && rotation.active() && silentAim != null
                && !RotationLease.busyFor(rotation)
                && (returning || shouldPull && AssistTargeting.validEntity(client, target, settings));
    }

    private void publish() {
        rotation.commit(silentAim, false, settings.keepMoveDirection.get());
    }

    private void recordSent(PacketSendEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (!ready(client) || !sameContext(client) || !client.isSameThread()
                || event.connection() != player.connection.getConnection()
                || !(event.packet() instanceof ServerboundMovePlayerPacket)
                || !RotationManager.sentFor(rotation, event.packet())) return;
        sent = RotationManager.latest();
        if (returning && near(sent.rotation(), new Rotation(player.getYRot(), player.getXRot()))) {
            // Preserve the equivalent continuous yaw when control returns to vanilla packets.
            player.setYRot(sent.yaw() + Mth.wrapDegrees(player.getYRot() - sent.yaw()));
            discardSilent();
        }
    }

    /** A native manual click may use only this owner's last actually emitted direction. */
    EntityHitResult silentAttackHit(Minecraft client) {
        if (!canPublish() || returning || !shouldPull || target == null || sent == null) return null;
        RotationManager.Sent latest = RotationManager.latest();
        if (!sent.valid() || !latest.valid() || latest.sequence() != sent.sequence()) return null;
        AssistTargeting.Candidate current = AssistTargeting.evaluate(client, target, settings,
                new Rotation(player.getYRot(), player.getXRot()), true);
        if (current == null || !current.shouldPull()) return null;
        double reach = CombatReach.vanillaEntityInteractionRange(player);
        if (!Double.isFinite(reach) || reach <= 0) return null;
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(Vec3.directionFromRotation(sent.pitch(), sent.yaw()).scale(reach));
        // Query all pickable entities first: friends, mobs and other bodies still obstruct the ray.
        EntityHitResult first = EntityRaycast.findEntity(
                client, eye, end, reach, false, EntitySelector.CAN_BE_PICKED);
        if (first == null || first.getEntity() != target) return null;
        Vec3 contact = CombatShape.contact(target.getBoundingBox(), eye, end);
        return contact == null ? null : new EntityHitResult(target, contact);
    }

    private void pick(PickResultEvent event) {
        EntityHitResult hit = silentAttackHit(event.client());
        if (hit != null) event.result(hit);
    }

    private void mousePre() {
        Minecraft client = Minecraft.getInstance();
        if (!enabled.getAsBoolean() || mode.get() == null || !ready(client)) {
            mousePlayer = null;
            return;
        }
        mousePlayer = client.player;
        mouseYaw = mousePlayer.getYRot();
        mousePitch = mousePlayer.getXRot();
    }

    private void mousePost() {
        Minecraft client = Minecraft.getInstance();
        if (mousePlayer != null && client.player == mousePlayer && ready(client)) {
            double yaw = Math.abs(Mth.wrapDegrees(mousePlayer.getYRot() - mouseYaw));
            double pitch = Math.abs(mousePlayer.getXRot() - mousePitch);
            if (Double.isFinite(yaw)) mouseYawBudget += yaw;
            if (Double.isFinite(pitch)) mousePitchBudget += pitch;
        }
        mousePlayer = null;
    }

    private void synchronize(Minecraft client, AssistDynamics.Mode currentMode) {
        if (previousMode != currentMode || !sameContext(client)) {
            reset();
            previousMode = currentMode;
            player = client.player;
            level = client.level;
            connection = client.getConnection();
        }
    }

    private boolean sameContext(Minecraft client) {
        return client != null && client.player == player && client.level == level
                && client.getConnection() == connection;
    }

    private static boolean ready(Minecraft client) {
        return client != null && client.player != null && client.level != null && client.getConnection() != null
                && client.player.isAlive() && !client.player.isSpectator() && client.isWindowActive()
                && MinecraftClientAccess.screen(client) == null;
    }

    private static boolean near(Rotation first, Rotation second) {
        return Math.abs(Mth.wrapDegrees(first.yaw() - second.yaw())) <= RETURN_TOLERANCE
                && Math.abs(first.pitch() - second.pitch()) <= RETURN_TOLERANCE;
    }

    private void clearTarget() {
        target = null;
        previousPoint = currentPoint = null;
        lockTicks = 0;
        shouldPull = false;
        sent = null;
        if (silentAim != null && rotation.active()) returning = true;
    }

    private void discardSilent() {
        silentAim = null;
        returning = false;
        sent = null;
        rotation.cancelPending();
        if (rotation.active()) rotation.release();
    }

    void reset() {
        clearTarget();
        discardSilent();
        dynamics.reset();
        previousMode = null;
        player = null;
        level = connection = null;
        clickWarmupTicks = 0;
        mousePlayer = null;
        mouseYawBudget = mousePitchBudget = 0;
        pendingYaw = pendingPitch = 0;
        aimIdleTicks = 0;
    }
}
