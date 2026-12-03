package com.blanoir.tempos.client.module.impl.combat.aim;

import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.access.PrecisionEntityAccess;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.combat.PickResultEvent;
import com.blanoir.tempos.client.event.input.MouseButtonEvent;
import com.blanoir.tempos.client.event.network.PacketSendEvent;
import com.blanoir.tempos.client.input.PhysicalInput;
import com.blanoir.tempos.client.manager.lease.RotationLease;
import com.blanoir.tempos.client.manager.rotation.RotationManager;
import com.blanoir.tempos.client.manager.rotation.RotationRequest;
import com.blanoir.tempos.client.manager.targeting.Targeting;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.combat.AutoClicker;
import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.combat.CombatShape;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.AimAngles;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Random;
import java.util.function.BooleanSupplier;

/** Tick-based aim behavior adapted from RavenXD dda29028a430e18e7fe1e713aa450b993da24945. */
final class PrecisionAssist {
    private static final long CLICK_WINDOW_NANOS = 220_000_000L;
    private static final double SOURCE_SELECTION_BORDER = .10000000149011612D;
    private static final EquipmentSlot[] EXPOSED_ARMOR = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private final BooleanSupplier enabled;
    private final PrecisionSettings settings = new PrecisionSettings();
    private final Random random = new Random();
    private final RotationLease rotation;
    private LocalPlayer player;
    private ClientLevel level;
    private Object connection;
    private boolean activeSilent;
    private boolean snap;
    private LivingEntity target;
    private Rotation output;
    private RotationManager.Sent sent;
    private LivingEntity sentTarget;
    private long lastLeftClickNanos;

    PrecisionAssist(BooleanSupplier enabled) {
        this.enabled = enabled;
        rotation = new RotationLease(
                "AimAssistPrecision", RotationLease.PRIORITY_CONTINUOUS_COMBAT - 1,
                this::canPublish, settings.keepMoveDirection::get, this::publish);
    }

    Setting[] settings(BooleanSupplier visible) {
        return settings.settings(visible, this::reset);
    }

    void registerEvents() {
        EventBus.PLAYER_UPDATE.register("AimAssist.precision.silent", event -> {
            Minecraft client = event.client();
            if (!prepare(client)) return;
            if (settings.silent.get()) update(client, true);
        });
        EventBus.TICK_END.register("AimAssist.precision.camera", event -> {
            Minecraft client = event.client();
            if (!prepare(client)) return;
            if (!settings.silent.get()) update(client, false);
        });
        EventBus.PICK_RESULT.register("AimAssist.precision.pick", this::pick);
        EventBus.PACKET_SEND_POST.register("AimAssist.precision.sent", this::recordSent);
        EventBus.MOUSE_BUTTON.register("AimAssist.precision.click", this::mouseButton);
        EventBus.CLIENT_CONTEXT_CHANGED.register("AimAssist.precision.context", event -> {
            reset();
            lastLeftClickNanos = 0L;
        });
    }

    private boolean prepare(Minecraft client) {
        if (!enabled.getAsBoolean() || !ready(client)) {
            reset();
            return false;
        }
        boolean silent = settings.silent.get();
        if (!sameContext(client) || silent != activeSilent) {
            reset();
            player = client.player;
            level = client.level;
            connection = client.getConnection();
            activeSilent = silent;
        }
        return true;
    }

    private void update(Minecraft client, boolean silent) {
        if (!conditions(client)) {
            target = null;
            clearOutput();
            return;
        }
        if (!silent && RotationLease.hasSilentRotation()) {
            target = null;
            clearOutput();
            return;
        }
        LivingEntity selected = findTarget(client);
        if (selected != target) {
            sent = null;
            sentTarget = null;
        }
        target = selected;
        if (target == null
                || settings.stopOnTarget.get()
                        && client.hitResult instanceof EntityHitResult hit && hit.getEntity() == target
                || !settings.rotateYaw.get() && !settings.rotatePitch.get()) {
            clearOutput();
            return;
        }

        Rotation camera = new Rotation(player.getYRot(), player.getXRot());
        Rotation lastSent = RotationManager.start(client);
        Rotation current = silent ? lastSent : camera;
        AABB box = target.getBoundingBox().inflate(SOURCE_SELECTION_BORDER);
        Vec3 eye = player.getEyePosition();
        Rotation desired = box.contains(eye)
                ? camera : AimAngles.rotationTo(eye, PrecisionMath.aimPoint(eye, box, settings.closestPoint.get()));
        if (silent) {
            RotationLease.Submission committed = RotationLease.submission();
            if (committed != null) {
                if (committed.lease() == rotation && rotation.active()) output = committed.rotation();
                else clearOutput();
                return;
            }
            if (!rotation.active()) {
                sent = null;
                sentTarget = null;
                if (!rotation.acquire(new RotationRequest(
                        desired.yaw(), desired.pitch(), 1, .35F, null), camera, ignored -> {})) {
                    output = null;
                    return;
                }
            }
        }
        int jitter = settings.yawJitter.get();
        Rotation next = PrecisionMath.step(
                current, desired, lastSent, snap ? 100 : settings.speed.get(), settings.fov.get(),
                client.options.sensitivity().get(), random.nextInt(3),
                jitter == 0 ? 0 : random.nextInt(jitter * 2 + 1) - jitter,
                settings.rotateYaw.get(), settings.rotatePitch.get());
        snap = false;
        if (silent) {
            output = next;
        } else {
            player.setYRot(next.yaw());
            player.setXRot(next.pitch());
        }
    }

    private LivingEntity findTarget(Minecraft client) {
        LivingEntity selected = null;
        double bestAngle = Double.POSITIVE_INFINITY;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !validTarget(client, living)) continue;
            double angle = yawError(living);
            if (angle < bestAngle) {
                bestAngle = angle;
                selected = living;
            }
        }
        return selected;
    }

    private boolean validTarget(Minecraft client, LivingEntity living) {
        if (living == null || living == player || living.isRemoved() || !living.isAlive()
                || !living.isAttackable() || living.isSpectator()
                || level.getEntity(living.getId()) != living
                || player.position().distanceToSqr(living.position()) > settings.range.get() * settings.range.get()
                || yawError(living) > settings.fov.get() * .5D) return false;
        if (living instanceof Player other) {
            if (!Targeting.isValidTargetPlayer(
                    client, other, settings.aimInvisibles.get(), settings.ignoreTeammates.get())) return false;
        } else {
            if (!settings.aimMobs.get() || !PrecisionEntityAccess.isMob(living)
                    || player.isAlliedTo(living) || living.isAlliedTo(player)
                    || !settings.aimInvisibles.get() && invisibleUnarmoured(living)) return false;
        }
        return settings.throughBlocks.get() || canSee(client, living);
    }

    private double yawError(LivingEntity living) {
        float yaw = (float) -Math.toDegrees(Math.atan2(living.getX() - player.getX(), living.getZ() - player.getZ()));
        return Math.abs(Mth.wrapDegrees(yaw - player.getYRot()));
    }

    private boolean conditions(Minecraft client) {
        if (settings.weaponOnly.get() && !holdingWeapon(player.getMainHandItem())) return false;
        if (settings.clickAim.get() && !clicking(client)) return false;
        if (settings.stopWhenBreaking.get() && player.getAbilities().mayBuild
                && PhysicalInput.isGameplayKeyDown(client, client.options.keyAttack)) {
            HitResult hit = client.hitResult;
            if (settings.silent.get()) {
                Vec3 eye = player.getEyePosition();
                hit = client.level.clip(new ClipContext(
                        eye, eye.add(player.getViewVector(1F).scale(player.isCreative() ? 6D : 3D)),
                        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            }
            if (hit != null && hit.getType() == HitResult.Type.BLOCK) return false;
        }
        return true;
    }

    private boolean clicking(Minecraft client) {
        if (AutoClicker.INSTANCE.isEnabled())
            return PhysicalInput.isGameplayKeyDown(client, client.options.keyAttack);
        long elapsed = System.nanoTime() - lastLeftClickNanos;
        return lastLeftClickNanos != 0L && elapsed >= 0L && elapsed < CLICK_WINDOW_NANOS;
    }

    private void mouseButton(MouseButtonEvent event) {
        Minecraft client = Minecraft.getInstance();
        // The source ClickUtils history is shared even before Precision is enabled.
        if (ready(client) && event.button().button() == 0 && event.action() == InputConstants.PRESS)
            lastLeftClickNanos = System.nanoTime();
    }

    private boolean holdingWeapon(ItemStack stack) {
        if (stack.isEmpty()) return settings.weaponFist.get();
        if (stack.is(ItemTags.SWORDS)) return true;
        if (settings.weaponAxe.get() && stack.is(ItemTags.AXES)
                || settings.weaponHoe.get() && stack.is(ItemTags.HOES)
                || settings.weaponShovel.get() && stack.is(ItemTags.SHOVELS)
                || settings.weaponRod.get() && stack.is(Items.FISHING_ROD)
                || settings.weaponStick.get() && stack.is(Items.STICK)) return true;
        if (settings.weaponEnchanted.get()) {
            for (var entry : stack.getEnchantments().entrySet()) {
                var enchantment = entry.getKey();
                if (enchantment.is(Enchantments.SHARPNESS) || enchantment.is(Enchantments.KNOCKBACK)
                        || enchantment.is(Enchantments.FIRE_ASPECT)) return true;
            }
        }
        return false;
    }

    private static boolean invisibleUnarmoured(LivingEntity living) {
        if (!living.isInvisible()) return false;
        for (EquipmentSlot slot : EXPOSED_ARMOR)
            if (!living.getItemBySlot(slot).isEmpty()) return false;
        return living.getMainHandItem().isEmpty();
    }

    private boolean canSee(Minecraft client, LivingEntity living) {
        Vec3 eye = player.getEyePosition();
        Vec3 position = living.position();
        double height = living.getEyeHeight() - .2D;
        if (clearLine(client, eye, position.add(.3D, height, 0D))
                || clearLine(client, eye, position.add(-.3D, height, 0D))
                || clearLine(client, eye, position.add(0D, height, .3D))
                || clearLine(client, eye, position.add(0D, height, -.3D))) return true;
        for (double y = living.getEyeHeight() + .2D; y > 0D; y -= .2D)
            if (clearLine(client, eye, position.add(0D, y, 0D))) return true;
        return false;
    }

    private static boolean clearLine(Minecraft client, Vec3 from, Vec3 to) {
        return client.level.clip(new ClipContext(
                from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player))
                .getType() == HitResult.Type.MISS;
    }

    private boolean canPublish() {
        Minecraft client = Minecraft.getInstance();
        return enabled.getAsBoolean() && settings.silent.get() && ready(client) && sameContext(client)
                && rotation.active() && !RotationLease.busyFor(rotation) && output != null
                && conditions(client) && validTarget(client, target);
    }

    private void publish() {
        // PrecisionMath already applied the source's float sensitivity lattice and yaw jitter.
        rotation.commit(output, true, settings.keepMoveDirection.get());
    }

    private void recordSent(PacketSendEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (!enabled.getAsBoolean() || !settings.silent.get() || !ready(client) || !sameContext(client)
                || !client.isSameThread() || event.connection() != player.connection.getConnection()
                || !(event.packet() instanceof ServerboundMovePlayerPacket)
                || !RotationManager.sentFor(rotation, event.packet())) return;
        sent = RotationManager.latest();
        sentTarget = target;
    }

    /** The source intentionally tests only its target, without a block clip or intervening entities. */
    EntityHitResult silentAttackHit(Minecraft client) {
        if (!canPublish() || sent == null || sentTarget != target) return null;
        RotationManager.Sent latest = RotationManager.latest();
        if (!sent.valid() || !latest.valid() || latest.sequence() != sent.sequence()
                || !EntitySelector.CAN_BE_PICKED.test(target)) return null;
        double reach = CombatReach.vanillaEntityInteractionRange(player);
        if (!Double.isFinite(reach) || reach <= 0D) return null;
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(Vec3.directionFromRotation(sent.pitch(), sent.yaw()).scale(reach));
        // Keep the source's target-only semantics, but never enlarge native attack reach or hitbox.
        Vec3 contact = CombatShape.contact(target.getBoundingBox(), eye, end);
        return contact == null ? null : new EntityHitResult(target, contact);
    }

    private void pick(PickResultEvent event) {
        if (!canPublish()) return;
        EntityHitResult hit = silentAttackHit(event.client());
        if (hit != null) {
            event.result(hit);
        } else {
            Vec3 end = player.getEyePosition().add(player.getViewVector(1F)
                    .scale(CombatReach.vanillaEntityInteractionRange(player)));
            event.result(BlockHitResult.miss(end, Direction.UP, BlockPos.containing(end)));
        }
    }

    private void clearOutput() {
        output = null;
        sent = null;
        sentTarget = null;
        rotation.cancelPending();
        rotation.release();
    }

    void requestSnap() {
        if (settings.silent.get()) snap = true;
    }

    void reset() {
        target = null;
        clearOutput();
        player = null;
        level = null;
        connection = null;
        activeSilent = false;
        snap = false;
    }

    String status() {
        return settings.silent.get() ? "precision silent" : "precision";
    }

    private boolean sameContext(Minecraft client) {
        return client != null && client.player == player && client.level == level
                && client.getConnection() == connection;
    }

    private static boolean ready(Minecraft client) {
        return client != null && client.player != null && client.level != null
                && client.gameMode != null && client.getConnection() != null
                && MinecraftClientAccess.screen(client) == null && client.isWindowActive()
                && !client.isPaused() && !client.player.isDeadOrDying() && !client.player.isSpectator();
    }
}
