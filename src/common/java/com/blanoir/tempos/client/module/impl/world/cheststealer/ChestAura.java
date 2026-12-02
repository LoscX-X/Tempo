package com.blanoir.tempos.client.module.impl.world.cheststealer;

import com.blanoir.tempos.client.access.GameAccess;
import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.access.PacketAccess;
import com.blanoir.tempos.client.event.network.PacketReceiveEvent;
import com.blanoir.tempos.client.event.network.PacketSendEvent;
import com.blanoir.tempos.client.event.network.PacketThread;
import com.blanoir.tempos.client.input.PhysicalInput;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.blanoir.tempos.client.manager.combat.CombatModuleCoordinator;
import com.blanoir.tempos.client.manager.inventory.InventoryClicks;
import com.blanoir.tempos.client.manager.lease.HotbarLease;
import com.blanoir.tempos.client.manager.lease.RotationLease;
import com.blanoir.tempos.client.manager.placement.PlacementCoordinator;
import com.blanoir.tempos.client.manager.rotation.RotationManager;
import com.blanoir.tempos.client.manager.rotation.RotationQuantizer;
import com.blanoir.tempos.client.manager.rotation.RotationRequest;
import com.blanoir.tempos.client.module.impl.player.AutoTotem;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.AimAngles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** Owns one automatic open request and the evidence for its real storage screen. */
public final class ChestAura {
    private static final long REQUEST_TIMEOUT_NANOS = 2_000_000_000L;
    private static final long RETRY_NANOS = 2_000_000_000L;
    private static final long SCAN_INTERVAL_NANOS = 250_000_000L;

    private final Set<BlockPos> visited = new HashSet<>();
    private final Map<BlockPos, Long> retryAt = new HashMap<>();
    private final RotationLease rotation = new RotationLease(
            "ChestStealer", 10, this::rotationReady, this::publishRotation);

    private LocalPlayer player;
    private ClientLevel level;
    private Object connection;
    private ChestAuraTargets.Target target;
    private Rotation aim;
    private long aimExpiresAt;
    private long sentSequence;
    private long nextScanAt;
    private long nextOpenAt;
    private boolean openDelayScheduled;
    private boolean opening;
    private Pending pending;
    private AbstractContainerMenu ownedMenu;
    private AbstractContainerMenu contentMenu;
    private long frame;
    private long contentFrame;

    private static final class Pending {
        final ChestAuraTargets.Target target;
        final long requestedAt;
        boolean sent;
        int openedId = -1;

        Pending(ChestAuraTargets.Target target, long requestedAt) {
            this.target = target;
            this.requestedAt = requestedAt;
        }
    }

    /** Called only at PLAYER_UPDATE, after higher-priority combat/placement participants. */
    public void update(
            Minecraft client, double configuredRange, int turnSpeed,
            int delayMinMs, int delayMaxMs, boolean ghostHand) {
        if (!synchronizeContext(client)) return;
        long now = System.nanoTime();
        if (this.pending != null) {
            if (now - this.pending.requestedAt >= REQUEST_TIMEOUT_NANOS
                    || !client.isWindowActive() || client.isPaused()
                    || client.getCameraEntity() != this.player || this.player.isDeadOrDying()
                    || this.player.isSpectator() || client.options.keyUse.isDown()
                    || PhysicalInput.isGameplayKeyDown(client, client.options.keyUse)) cancelRequest();
            return;
        }
        if (!ready(client, now) || RotationLease.busyFor(this.rotation)) {
            clearAim();
            return;
        }
        double range = Math.min(configuredRange, this.player.blockInteractionRange());
        if (!(range > 0) || !Double.isFinite(range)) {
            clearAim();
            return;
        }
        if (this.target == null) {
            if (this.nextScanAt != 0L && now - this.nextScanAt < 0L) return;
            this.nextScanAt = now + SCAN_INTERVAL_NANOS;
            this.retryAt.entrySet().removeIf(entry -> now - entry.getValue() >= 0L);
            this.target = ChestAuraTargets.nearest(
                    client, range, ghostHand, this.visited, this.retryAt, now);
            if (this.target == null) return;
            if (!this.openDelayScheduled) {
                this.nextOpenAt = now + nextDelay(delayMinMs, delayMaxMs);
                this.openDelayScheduled = true;
            }
            long delayRemaining = Math.max(0L, this.nextOpenAt - now);
            this.aimExpiresAt = now + delayRemaining + 3_000_000_000L + 30_000_000_000L / turnSpeed;
        }
        ChestAuraTargets.Target visible =
                ChestAuraTargets.visible(client, this.target, range, ghostHand);
        if (visible == null || now - this.aimExpiresAt >= 0L) {
            backoff(this.target, now);
            clearAim();
            return;
        }
        this.target = visible;

        // Consume the previous request's actual send proof before acquire resets requestId/confirmed.
        var sent = RotationManager.latest();
        if (this.rotation.active() && this.sentSequence != 0L
                && sent.valid() && sent.sequence() == this.sentSequence
                && now - this.nextOpenAt >= 0L) {
            var hit = ChestAuraTargets.sentHit(
                    client, this.target, sent.yaw(), sent.pitch(), range, ghostHand);
            if (hit != null && ready(client, now) && !RotationLease.busyFor(this.rotation)
                    && this.rotation.pin()) {
                Pending request = new Pending(this.target, now);
                this.pending = request;
                this.opening = true;
                this.nextOpenAt = now + nextDelay(delayMinMs, delayMaxMs);
                try {
                    // Native prediction, interaction reach and the actual screen remain vanilla's.
                    client.gameMode.useItemOn(this.player, InteractionHand.MAIN_HAND, hit);
                } finally {
                    this.opening = false;
                    this.rotation.unpin();
                    clearAim();
                    if (!request.sent) cancelRequest();
                }
                return;
            }
        }
        prepareRotation(client, turnSpeed);
    }

    /** Only a later FRAME observes menu/slot mutations after the pre-handler APPLY boundary. */
    public void observeFrame(Minecraft client) {
        if (!synchronizeContext(client)) return;
        this.frame++;
        AbstractContainerMenu current = storageMenu(client);
        if (this.ownedMenu != null && current != this.ownedMenu) clearMenu();
        if (this.pending == null) return;
        long now = System.nanoTime();
        if (now - this.pending.requestedAt >= REQUEST_TIMEOUT_NANOS) {
            cancelRequest();
            return;
        }
        if (MinecraftClientAccess.screen(client) == null) {
            // A menu was opened and manually closed before the next frame.
            if (this.pending.openedId >= 0 || this.player.containerMenu != this.player.inventoryMenu)
                cancelRequest();
            return;
        }
        if (current == null || !this.pending.sent
                || current.containerId != this.pending.openedId
                || current.getType() != this.pending.target.menuType()) {
            cancelRequest();
            return;
        }
        this.ownedMenu = current;
        remember(this.pending.target);
        this.pending = null;
    }

    /** APPLY supplies identity/completeness evidence only; vanilla has not updated slots yet. */
    public void receive(PacketReceiveEvent.Apply event) {
        Minecraft client = Minecraft.getInstance();
        if (!sameContext(client) || event.listener() != client.getConnection()) return;
        if (event.packet() instanceof ClientboundOpenScreenPacket packet) {
            clearMenu();
            if (this.pending == null) return;
            if (!this.pending.sent || this.pending.openedId >= 0
                    || packet.getType() != this.pending.target.menuType()
                    || packet.getContainerId() == this.player.inventoryMenu.containerId) {
                cancelRequest();
                return;
            }
            this.pending.openedId = packet.getContainerId();
            return;
        }
        if (!(event.packet() instanceof ClientboundContainerSetContentPacket packet)) return;
        AbstractContainerMenu current = this.player.containerMenu;
        boolean expected = current == this.ownedMenu
                || this.pending != null && this.pending.sent
                        && this.pending.openedId == current.containerId
                        && current.getType() == this.pending.target.menuType();
        if (expected && current.containerId == packet.containerId()
                && packet.items().size() == current.slots.size()) {
            this.contentMenu = current;
            this.contentFrame = this.frame;
        }
    }

    public void sent(PacketSendEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (event.thread() != PacketThread.CLIENT || !sameContext(client)
                || event.connection() != client.getConnection().getConnection()) return;
        if (event.packet() instanceof ServerboundMovePlayerPacket
                && this.target != null && RotationManager.sentFor(this.rotation, event.packet())) {
            this.sentSequence = RotationManager.latest().sequence();
        }
        if (event.packet() instanceof ServerboundUseItemOnPacket
                || event.packet() instanceof ServerboundUseItemPacket) {
            if (this.opening && this.pending != null
                    && event.packet() instanceof ServerboundUseItemOnPacket packet
                    && PacketAccess.useOnHit(packet).getBlockPos().equals(this.pending.target.pos())) {
                this.pending.sent = true;
            } else {
                // An external use supersedes the only request whose reply we may attribute.
                cancelRequest();
            }
        }
    }

    public boolean initialContentsObserved(AbstractContainerMenu menu) {
        return this.ownedMenu == menu && this.contentMenu == menu && this.frame > this.contentFrame;
    }

    public void closed(AbstractContainerMenu menu) {
        if (this.ownedMenu == menu || this.contentMenu == menu) clearMenu();
    }

    /** Settings/manual use withdraw the request but retain visits from this world/session. */
    public void cancelRequest() {
        if (this.pending != null) backoff(this.pending.target, System.nanoTime());
        this.pending = null;
        this.opening = false;
        clearAim();
    }

    /** Disable, mode/profile changes and world/connection changes start a fresh visit session. */
    public void reset() {
        cancelRequest();
        clearMenu();
        this.visited.clear();
        this.retryAt.clear();
        this.player = null;
        this.level = null;
        this.connection = null;
        this.nextScanAt = this.nextOpenAt = 0L;
        this.openDelayScheduled = false;
        this.frame = 0L;
    }

    private boolean synchronizeContext(Minecraft client) {
        if (!ClientReady.interaction(client) || client.getConnection() == null) {
            reset();
            return false;
        }
        if (!sameContext(client)) {
            reset();
            this.player = client.player;
            this.level = client.level;
            this.connection = client.getConnection();
        }
        return true;
    }

    private boolean sameContext(Minecraft client) {
        return client != null && this.player != null && this.player == client.player
                && this.level == client.level && this.connection == client.getConnection();
    }

    private boolean ready(Minecraft client, long now) {
        return ClientReady.aliveGameplay(client) && !CombatModuleCoordinator.automationSuspended()
                && client.isWindowActive() && !client.isPaused()
                && client.getCameraEntity() == this.player && !this.player.isSpectator()
                && this.player.containerMenu == this.player.inventoryMenu
                && this.player.inventoryMenu.getCarried().isEmpty()
                && !this.player.isShiftKeyDown() && !this.player.isUsingItem()
                && !GameAccess.isSwinging(this.player) && !client.gameMode.isDestroying()
                && !client.options.keyUse.isDown() && !client.options.keyAttack.isDown()
                && !PhysicalInput.isGameplayKeyDown(client, client.options.keyUse)
                && !PhysicalInput.isGameplayKeyDown(client, client.options.keyAttack)
                && !InventoryClicks.busyExcept(null) && !InventoryClicks.recentlyBusy(now)
                && !AutoTotem.INSTANCE.inventoryBusy() && !HotbarLease.isHeld()
                && !PlacementCoordinator.busy();
    }

    private void prepareRotation(Minecraft client, int turnSpeed) {
        Rotation base = RotationManager.start(client);
        Rotation desired = AimAngles.rotationTo(this.player.getEyePosition(), this.target.point());
        float yaw = Mth.wrapDegrees(desired.yaw() - base.yaw());
        float pitch = desired.pitch() - base.pitch();
        double distance = Math.hypot(yaw, pitch);
        // Two rounded axes add at most step/sqrt(2) to the angular distance.
        double limit = Math.max(0, turnSpeed - RotationQuantizer.mouseStep() / Math.sqrt(2));
        double scale = distance > limit ? limit / distance : 1.0D;
        this.aim = new Rotation(
                RotationQuantizer.yaw(base.yaw(), base.yaw() + (float) (yaw * scale)),
                RotationQuantizer.pitch(base.pitch(), base.pitch() + (float) (pitch * scale)));
        this.sentSequence = 0L;
        if (!this.rotation.acquire(new RotationRequest(
                this.aim.yaw(), this.aim.pitch(), 1, .01F, null))) clearAim();
    }

    private boolean rotationReady() {
        Minecraft client = Minecraft.getInstance();
        return this.target != null && this.aim != null && sameContext(client)
                && ready(client, System.nanoTime());
    }

    private void publishRotation() {
        if (rotationReady()) this.rotation.commit(this.aim, true, true);
    }

    private void clearAim() {
        this.rotation.cancelPending();
        this.rotation.release();
        this.target = null;
        this.aim = null;
        this.aimExpiresAt = this.sentSequence = 0L;
    }

    private void remember(ChestAuraTargets.Target target) {
        this.visited.add(target.pos());
        if (target.partner() != null) this.visited.add(target.partner());
    }

    private void backoff(ChestAuraTargets.Target target, long now) {
        this.retryAt.put(target.pos(), now + RETRY_NANOS);
        if (target.partner() != null) this.retryAt.put(target.partner(), now + RETRY_NANOS);
    }

    private void clearMenu() {
        this.ownedMenu = this.contentMenu = null;
        this.contentFrame = 0L;
    }

    private static long nextDelay(int minMs, int maxMs) {
        return ThreadLocalRandom.current().nextInt(
                Math.min(minMs, maxMs), Math.max(minMs, maxMs) + 1) * 1_000_000L;
    }

    private static AbstractContainerMenu storageMenu(Minecraft client) {
        Object screen = MinecraftClientAccess.screen(client);
        if (!(screen instanceof ContainerScreen) && !(screen instanceof ShulkerBoxScreen)) return null;
        AbstractContainerMenu menu = ((AbstractContainerScreen<?>) screen).getMenu();
        return client.player.containerMenu == menu ? menu : null;
    }
}
