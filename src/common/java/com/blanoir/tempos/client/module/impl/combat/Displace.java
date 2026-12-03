package com.blanoir.tempos.client.module.impl.combat;

import com.blanoir.tempos.client.access.GameAccess;
import com.blanoir.tempos.client.chat.ClientChat;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.event.input.MouseButtonEvent;
import com.blanoir.tempos.client.event.network.PacketSendEvent;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.manager.combat.CombatModuleCoordinator;
import com.blanoir.tempos.client.manager.input.CombatInputController;
import com.blanoir.tempos.client.manager.lease.RotationLease;
import com.blanoir.tempos.client.manager.placement.PlacementCoordinator;
import com.blanoir.tempos.client.manager.rotation.RotationManager;
import com.blanoir.tempos.client.manager.rotation.RotationRequest;
import com.blanoir.tempos.client.manager.targeting.Targeting;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.combat.aim.AimAssist;
import com.blanoir.tempos.client.module.impl.combat.critical.Critical;
import com.blanoir.tempos.client.module.impl.combat.displace.DisplaceArrow;
import com.blanoir.tempos.client.module.impl.combat.displace.DisplaceGeometry;
import com.blanoir.tempos.client.module.impl.combat.silentaura.SilentAuraConfig;
import com.blanoir.tempos.client.module.impl.combat.silentaura.SilentAuraRuntime;
import com.blanoir.tempos.client.module.impl.misc.Freecam;
import com.blanoir.tempos.client.module.impl.world.scaffold.ScaffoldManager;
import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.AimAngles;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** Knockback-direction assistance adapted from RavenXD dda29028; uses native attack dispatch. */
@ModuleInfo(category = ModuleCategory.COMBAT,
        description = "Offsets attack yaw to redirect knockback, with optional ledge-side selection.")
public final class Displace extends ClientFeature {
    public static final Displace INSTANCE = new Displace();
    private static final long WAIT_NANOS = 750_000_000L;
    private static final long RETURN_NANOS = 500_000_000L;

    private enum Mode { LEFT, RIGHT, RANDOM, VOID }
    private enum Source { MANUAL, AUTO_CLICKER, SILENT_AURA }
    private enum Phase { IDLE, QUEUED, AIMING, RETURNING }

    private final BooleanSetting enabled = bool("enabled", false);
    private final ModeSetting<Mode> mode = new ModeSetting.Builder<Mode>()
            .name("displace.mode").defaultValue(Mode.LEFT)
            .option(Mode.LEFT, "left").option(Mode.RIGHT, "right")
            .option(Mode.RANDOM, "random").option(Mode.VOID, "void").build();
    private final DoubleSetting angle = number("angle", 100, 10, 180);
    private final DoubleSetting cooldown = number("cooldown", .5, .2, 8);
    private final BooleanSetting advanced = bool("advanced", false);
    private final BooleanSetting onlyKnockbackItems = bool("onlyKnockbackItems", true);
    private final BooleanSetting overrideAttacks = bool("overrideAttacks", true);
    private final BooleanSetting playersOnly = bool("playersOnly", false);
    private final BooleanSetting renderArrow = bool("renderArrow", true);
    private final BooleanSetting manual = bool("manual", true);
    private final BooleanSetting autoClicker = bool("autoClicker", true);
    private final BooleanSetting silentAura = bool("silentAura", true);
    private final BooleanSetting keepMoveDirection = bool("keepMoveDirection", true);
    private final DoubleSetting jitter = number("jitter", 5, 0, 20);
    private final DoubleSetting minCharge = number("minCharge", 90, 0, 100);
    private final IntSetting maxHurtTime = new IntSetting.Builder()
            .name("displace.maxHurtTime").defaultValue(3).range(0, 10).build();
    private final RotationLease rotation = new RotationLease(
            "Displace", RotationLease.PRIORITY_CONTINUOUS_COMBAT + 1,
            this::canPublish, keepMoveDirection::get, this::publish);
    private final DisplaceArrow arrow = new DisplaceArrow();

    private record Request(LivingEntity target, Rotation original, Vec3 pointOffset, float offset, Source source, Mode mode,
            int slot, Item item, boolean legacy, boolean critical, boolean fromAimAssist,
            Predicate<EntityHitResult> attack, long expires) {}

    private LocalPlayer player;
    private ClientLevel level;
    private Object connection;
    private Request request;
    private Rotation output;
    private RotationManager.Sent sent;
    private Phase phase = Phase.IDLE;
    private long returnExpires;
    private long lastAttackAt;
    private int lastSide = -1;
    private boolean dispatching;
    private boolean attackEmitted;
    private boolean criticalWaiting;
    private ServerboundAttackPacket attackPacket;

    private Displace() { super("displace", "Displace"); }

    @Override
    public void registerEvents() {
        EventBus.MOUSE_BUTTON.register("Displace.input", EventPriority.LOWEST, this::mouse);
        EventBus.PLAYER_UPDATE.register("Displace.update", EventPriority.HIGH,
                event -> { if (!event.isCancelled()) tick(event.client()); });
        EventBus.TICK.register("Displace.cleanup", event -> {
            if (player != null && (!enabled.get() || !ready(event.client()) || !sameContext(event.client()))) {
                reset(event.client());
            } else if (phase == Phase.RETURNING && System.nanoTime() - returnExpires >= 0) {
                clearRotation();
            } else if (request != null && System.nanoTime() - request.expires() >= 0) {
                beginReturn();
            }
        });
        EventBus.CLIENT_CONTEXT_CHANGED.register("Displace.context", event -> reset(event.client()));
        EventBus.PACKET_SEND_POST.register("Displace.sent", EventPriority.LOW, this::recordSent);
        EventBus.PACKET_SEND_PRE.register("Displace.attackGuard", EventPriority.LOWEST, event -> {
            if (!dispatching || !(event.packet() instanceof ServerboundAttackPacket packet)) return;
            Minecraft client = Minecraft.getInstance();
            if (!validRequest(client, false) || !proofValid() || packet.entityId() != request.target().getId()
                    || event.connection() != player.connection.getConnection()
                    || intentHit(client, request) == null) {
                event.cancel();
                return;
            }
            attackPacket = packet;
        });
        EventBus.ATTACK_INPUT_PRE.register("Displace.nativeGate", EventPriority.LOWEST, event -> {
            if (phase == Phase.IDLE) return;
            if (!dispatching || !validRequest(event.client()) || !proofValid()) event.cancel();
        });
        EventBus.WORLD_RENDER.register("Displace.arrow", event -> {
            Minecraft client = Minecraft.getInstance();
            if (enabled.get() && renderArrow.get() && sameContext(client)) arrow.render(client, event);
        });
    }

    private void mouse(MouseButtonEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (dispatching || !enabled.get()
                || event.action() != InputConstants.PRESS || !ready(client)) return;
        InputConstants.Key key = GameAccess.boundKey(client.options.keyAttack);
        if (key == null || key.getType() != InputConstants.Type.MOUSE
                || key.getValue() != event.button().button()) return;
        if (AutoClicker.INSTANCE.isSubmittingClick()) return;
        if (interceptClick(client, Source.MANUAL)) event.cancel();
    }

    /** AutoClicker's callback is also used when the attack binding is a keyboard key. */
    public boolean interceptAutoClick(Minecraft client) {
        return enabled.get() && !dispatching && ready(client) && interceptClick(client, Source.AUTO_CLICKER);
    }

    private boolean interceptClick(Minecraft client, Source source) {
        if (!sourceEnabled(source)) return false;
        if (phase != Phase.IDLE) return true;
        boolean assisted = RotationLease.hasSilentRotation();
        EntityHitResult hit = assisted ? AimAssist.INSTANCE.silentAttackHit(client)
                : client.hitResult instanceof EntityHitResult entityHit ? entityHit : null;
        if (hit == null || !(hit.getEntity() instanceof LivingEntity target) || !eligible(client, target)) return false;
        Rotation original = assisted ? RotationManager.latest().rotation()
                : new Rotation(client.player.getYRot(), client.player.getXRot());
        EntityHitResult intent = DisplaceGeometry.intentHit(client, target, original);
        if (intent == null) return false;
        int side = selectSide(client, target);
        if (side < 0) return false;
        if (!cooldownReady() || target.hurtTime > maxHurtTime.get()) {
            return overrideAttacks.get();
        }
        queue(client, intent, original, source, assisted, side,
                fresh -> CombatInputController.attackTargetNow(client, fresh, true));
        return true;
    }

    /** The caller supplies its native dispatch and success bookkeeping, retained across the wait. */
    public boolean attackAura(Minecraft client, EntityHitResult hit, Predicate<EntityHitResult> attack) {
        if (!enabled.get() || !silentAura.get() || dispatching) return attack.test(hit);
        if (phase != Phase.IDLE) return false;
        if (!ready(client) || !(hit.getEntity() instanceof LivingEntity target) || !eligible(client, target))
            return attack.test(hit);
        var aim = SilentAuraRuntime.attackRotation(client);
        if (!aim.valid() || SilentAuraRuntime.currentTarget(client) != target) return attack.test(hit);
        Rotation original = new Rotation(aim.yaw(), aim.pitch());
        EntityHitResult intent = DisplaceGeometry.intentHit(client, target, original, SilentAuraConfig.aimRange());
        if (intent == null) return attack.test(hit);
        int side = selectSide(client, target);
        if (side < 0) return attack.test(hit);
        if (!cooldownReady() || target.hurtTime > maxHurtTime.get())
            return !overrideAttacks.get() && attack.test(hit);
        queue(client, intent, original, Source.SILENT_AURA, false, side, attack);
        return false;
    }

    private void queue(Minecraft client, EntityHitResult hit, Rotation original, Source source,
            boolean assisted, int side, Predicate<EntityHitResult> attack) {
        LivingEntity target = (LivingEntity) hit.getEntity();
        player = client.player;
        level = client.level;
        connection = client.getConnection();
        double noise = jitter.get() == 0 ? 0 : ThreadLocalRandom.current().nextDouble(-jitter.get(), jitter.get());
        float offset = (float) (angle.get() * (side == 0 ? -1 : 1) + noise);
        request = new Request(target, original, hit.getLocation().subtract(target.position()), offset,
                source, mode.get(), player.getInventory().getSelectedSlot(),
                player.getMainHandItem().getItem(), SilentAuraConfig.legacyCombat(),
                SilentAuraConfig.criticalIntegration(), assisted,
                attack, System.nanoTime() + WAIT_NANOS);
        output = new Rotation(original.yaw() + offset, original.pitch());
        sent = null;
        phase = Phase.QUEUED;
    }

    private void tick(Minecraft client) {
        if (phase == Phase.IDLE) return;
        if (!ready(client) || !sameContext(client)) { reset(client); return; }
        if (phase == Phase.RETURNING) {
            if (!rotation.active() || System.nanoTime() - returnExpires >= 0) clearRotation();
            else output = new Rotation(player.getYRot(), player.getXRot());
            return;
        }
        if (!validRequest(client) || System.nanoTime() - request.expires() >= 0) {
            beginReturn();
            return;
        }
        EntityHitResult hit = intentHit(client, request);
        if (hit == null) { beginReturn(); return; }
        if (request.target().hurtTime > maxHurtTime.get()
                || player.getAttackStrengthScale(0) + 1.0E-4 < minCharge.get() / 100D) return;
        if (request.source() != Source.SILENT_AURA) {
            if (!criticalWaiting && Critical.INSTANCE.isAimingWindowActive()) { beginReturn(); return; }
            var gate = Critical.INSTANCE.gateAutomaticAttack(client, request.target(), 0);
            criticalWaiting = gate == Critical.AutomaticAttackGate.WAIT;
            if (criticalWaiting) return;
            if (gate == Critical.AutomaticAttackGate.BLOCK) { beginReturn(); return; }
        }
        if (phase == Phase.QUEUED) {
            Rotation original = intentRotation(client, request);
            output = new Rotation(original.yaw() + request.offset(), original.pitch());
            if (!rotation.acquire(new RotationRequest(output.yaw(), output.pitch(), 1, .35F, null))) return;
            phase = Phase.AIMING;
            return;
        }
        if (!rotation.active()) { clearRotation(); return; }
        if (!proofValid()) return;
        Request current = request;
        if (!rotation.pin()) { clearRotation(); return; }
        dispatching = true;
        attackEmitted = false;
        attackPacket = null;
        try {
            // Keep the emitted yaw through the native action and its closing movement window.
            rotation.commit(output, true, keepMoveDirection.get());
            current.attack().test(hit);
        } finally {
            dispatching = false;
            attackPacket = null;
            rotation.unpin();
            if (request == current) beginReturn();
        }
    }

    private boolean validRequest(Minecraft client) {
        return validRequest(client, true);
    }

    private boolean validRequest(Minecraft client, boolean checkKnockback) {
        return request != null && enabled.get() && ready(client) && sameContext(client)
                && request.mode() == mode.get() && sourceEnabled(request.source())
                && validTarget(client, request.target())
                && (!checkKnockback || hasKnockback(client))
                && player.getInventory().getSelectedSlot() == request.slot()
                && player.getMainHandItem().getItem() == request.item()
                && (request.source() != Source.SILENT_AURA
                        || SilentAuraRuntime.activationHeld(client)
                                && SilentAuraRuntime.currentTarget(client) == request.target()
                                && request.legacy() == SilentAuraConfig.legacyCombat()
                                && request.critical() == SilentAuraConfig.criticalIntegration()
                                && Targeting.isConfiguredTarget(client, request.target(),
                                        SilentAuraConfig.targetPlayers(), false, SilentAuraConfig.targetEntityTypes())
                                && CombatReach.within(client, request.target(),
                                        CombatReach.entityInteractionRange(client, SilentAuraConfig.aimRange())));
    }

    private boolean eligible(Minecraft client, LivingEntity target) {
        return validTarget(client, target) && hasKnockback(client);
    }

    private boolean validTarget(Minecraft client, LivingEntity target) {
        if (target == client.player || target.isRemoved() || !target.isAlive() || !target.isAttackable()
                || target.isSpectator() || client.level.getEntity(target.getId()) != target
                || playersOnly.get() && !(target instanceof Player)) return false;
        if (target instanceof Player other && !Targeting.isValidTargetPlayer(client, other)) return false;
        if (client.player.isAlliedTo(target) || target.isAlliedTo(client.player)) return false;
        return true;
    }

    private boolean hasKnockback(Minecraft client) {
        boolean knockback = client.player.getMainHandItem().getEnchantments().entrySet().stream()
                .anyMatch(entry -> entry.getKey().is(Enchantments.KNOCKBACK) && entry.getIntValue() > 0);
        return (client.player.isSprinting() || knockback) && (!onlyKnockbackItems.get() || knockback);
    }

    private int selectSide(Minecraft client, LivingEntity target) {
        return switch (mode.get()) {
            case LEFT -> 0;
            case RIGHT -> 1;
            case RANDOM -> ThreadLocalRandom.current().nextBoolean() ? 0 : 1;
            case VOID -> lastSide = DisplaceGeometry.dropSide(client, target, lastSide);
        };
    }

    private boolean sourceEnabled(Source source) {
        return switch (source) {
            case MANUAL -> manual.get();
            case AUTO_CLICKER -> autoClicker.get() && AutoClicker.INSTANCE.isEnabled();
            case SILENT_AURA -> silentAura.get() && SilentAura.INSTANCE.isEnabled();
        };
    }

    private boolean cooldownReady() {
        return lastAttackAt == 0 || System.nanoTime() - lastAttackAt >= cooldown.get() * 1_000_000_000D - 20_000_000D;
    }

    private EntityHitResult intentHit(Minecraft client, Request current) {
        double range = current.source() == Source.SILENT_AURA ? SilentAuraConfig.aimRange()
                : CombatReach.vanillaEntityInteractionRange(client.player);
        return DisplaceGeometry.intentHit(client, current.target(), intentRotation(client, current), range);
    }

    private Rotation intentRotation(Minecraft client, Request current) {
        if (current.source() != Source.SILENT_AURA && !current.fromAimAssist())
            return new Rotation(player.getYRot(), player.getXRot());
        // Follow the already-selected target's contact sample, never the displaced server ray.
        AABB box = current.target().getBoundingBox();
        Vec3 point = current.target().position().add(current.pointOffset());
        point = new Vec3(Math.clamp(point.x, box.minX, box.maxX),
                Math.clamp(point.y, box.minY, box.maxY), Math.clamp(point.z, box.minZ, box.maxZ));
        point = point.lerp(box.getCenter(), .05D);
        Vec3 eye = player.getEyePosition();
        return box.contains(eye) ? current.original() : AimAngles.rotationTo(eye, point);
    }

    private boolean proofValid() {
        RotationManager.Sent latest = RotationManager.latest();
        return sent != null && sent.valid() && rotation.active() && !RotationLease.busyFor(rotation)
                && latest.valid() && sent.sequence() == latest.sequence()
                && RotationManager.same(sent.rotation(), output);
    }

    private boolean canPublish() {
        Minecraft client = Minecraft.getInstance();
        return output != null && rotation.active() && !RotationLease.busyFor(rotation)
                && ready(client) && sameContext(client)
                && (phase == Phase.RETURNING || validRequest(client));
    }

    private void publish() { rotation.commit(output, true, keepMoveDirection.get()); }

    private void recordSent(PacketSendEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (!sameContext(client) || !client.isSameThread()
                || event.connection() != player.connection.getConnection()) return;
        if (dispatching && event.packet() == attackPacket && request != null) {
            attackEmitted = true;
            lastAttackAt = System.nanoTime();
            if (renderArrow.get()) arrow.show(request.target().position(), output.yaw());
        }
        if (!(event.packet() instanceof ServerboundMovePlayerPacket)
                || !RotationManager.sentFor(rotation, event.packet())) return;
        sent = RotationManager.latest();
        if (phase == Phase.RETURNING && RotationManager.same(sent.rotation(), output)) {
            clearRotation();
        }
    }

    private void beginReturn() {
        cancelCriticalWait();
        if (request != null && request.fromAimAssist()) AimAssist.INSTANCE.resumeAfterDisplace();
        request = null;
        sent = null;
        if (!rotation.active()) { clearRotation(); return; }
        output = new Rotation(player.getYRot(), player.getXRot());
        phase = Phase.RETURNING;
        returnExpires = System.nanoTime() + RETURN_NANOS;
    }

    private void clearRotation() {
        cancelCriticalWait();
        request = null;
        output = null;
        sent = null;
        phase = Phase.IDLE;
        rotation.cancelPending();
        rotation.release();
    }

    private void cancelCriticalWait() {
        if (criticalWaiting) {
            criticalWaiting = false;
            Critical.INSTANCE.cancelAutomaticPrediction(Minecraft.getInstance());
        }
    }

    private boolean sameContext(Minecraft client) {
        return player != null && client != null && client.player == player && client.level == level
                && client.getConnection() == connection;
    }

    private static boolean ready(Minecraft client) {
        return ClientReady.aliveGameplay(client) && client.isSameThread() && client.isWindowActive()
                && client.getConnection() != null
                && !client.isPaused() && !client.player.isSpectator() && !client.player.isUsingItem()
                && !Freecam.INSTANCE.isEnabled() && !CombatModuleCoordinator.automationSuspended()
                && !ScaffoldManager.enabled() && !PlacementCoordinator.busy();
    }

    public void reset(Minecraft client) {
        clearRotation();
        arrow.clear();
        player = null;
        level = null;
        connection = null;
        lastAttackAt = 0;
        lastSide = -1;
    }

    public boolean isDispatching() { return dispatching; }

    public boolean holdsAuraAttack() {
        return request != null && request.source() == Source.SILENT_AURA
                && (phase == Phase.QUEUED || phase == Phase.AIMING);
    }

    /** A native return alone cannot confirm a packet that a send listener cancelled. */
    public boolean completedAttack(boolean completed) {
        return completed && (!dispatching || attackEmitted);
    }

    @Override public boolean isEnabled() { return enabled.get(); }
    @Override protected String statusTag() { return mode.serialized(); }
    @Override public int setEnabled(Minecraft client, boolean value) {
        enabled.set(value);
        reset(client);
        ClientChat.send(client, "Displace " + (value ? "enabled" : "disabled") + ".");
        return 1;
    }

    @Override protected Setting[] defineSettings() {
        return new Setting[] {
            mode.describe("mode", "Mode", (client, value) -> {
                if (!mode.tryDeserialize(value)) return 0;
                reset(client);
                return 1;
            }),
            angle.describe("angle", "Angle", 5, (client, value) -> { angle.set(value); return 1; }),
            cooldown.describe("cooldown", "Cooldown (s)", .1, (client, value) -> { cooldown.set(value); return 1; }),
            toggle(advanced, "advanced", "Advanced"),
            toggle(onlyKnockbackItems, "only_knockback_items", "Only knockback items").visibleWhen(advanced::get),
            toggle(overrideAttacks, "override_attacks", "Override attacks").visibleWhen(advanced::get),
            toggle(playersOnly, "players_only", "Players only").visibleWhen(advanced::get),
            toggle(renderArrow, "render_arrow", "Render arrow").visibleWhen(advanced::get),
            toggle(manual, "manual", "Manual").visibleWhen(advanced::get),
            toggle(autoClicker, "auto_clicker", "AutoClicker").visibleWhen(advanced::get),
            toggle(silentAura, "silent_aura", "SilentAura").visibleWhen(advanced::get),
            toggle(keepMoveDirection, "keep_move_direction", "Keep move direction").visibleWhen(advanced::get),
            jitter.describe("jitter", "Angle jitter", 1, (client, value) -> { jitter.set(value); return 1; })
                    .visibleWhen(advanced::get),
            minCharge.describe("min_charge", "Minimum charge (%)", 1, (client, value) -> { minCharge.set(value); return 1; })
                    .visibleWhen(advanced::get),
            maxHurtTime.describe("max_hurt_time", "Maximum hurt time", 1,
                    (client, value) -> { maxHurtTime.set((int) Math.round(value)); return 1; }).visibleWhen(advanced::get)
        };
    }

    private static Setting toggle(BooleanSetting setting, String id, String name) {
        return setting.describe(id, name, (client, value) -> { setting.set(value); return 1; });
    }
    private static BooleanSetting bool(String id, boolean value) {
        return new BooleanSetting.Builder().name("displace." + id).defaultValue(value).build();
    }
    private static DoubleSetting number(String id, double value, double min, double max) {
        return new DoubleSetting.Builder().name("displace." + id).defaultValue(value).range(min, max).build();
    }
}
