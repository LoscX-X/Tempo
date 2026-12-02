package com.blanoir.tempos.client.module.impl.player;

import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.config.Settings;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.manager.inventory.InventoryClickFailure;
import com.blanoir.tempos.client.manager.inventory.InventoryClicks;
import com.blanoir.tempos.client.manager.lease.HotbarLease;
import com.blanoir.tempos.client.manager.placement.PlacementCoordinator;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.ui.widget.LocalInventoryPreview;
import com.blanoir.tempos.client.ui.widget.ModulePreview;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.framework.SettingFactory;
import com.blanoir.tempos.client.module.impl.player.invmanager.*;
import com.blanoir.tempos.client.lifecycle.ClientReady;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Independent armor scheduling, sharing checked inventory transactions with other modules. */
@ModuleInfo(category = ModuleCategory.PLAYER, description = "Equips armor from your inventory.")
public final class AutoArmor extends ClientFeature {
    public static final AutoArmor INSTANCE = new AutoArmor();

    private final InventoryClickFailure failure = new InventoryClickFailure("autoarmor");

    public record ArmorView(
            int index, ItemStack item, ItemStack candidate, String status, boolean locked) {}

    private final BooleanSetting enabled =
            flag(
                    "enabled",
                    Settings.getBoolean("invmanager.enabled", false)
                            && Settings.getBoolean("invmanager.autoArmor", false));
    private final BooleanSetting keepElytra =
            flag("keepElytra", Settings.getBoolean("invmanager.keepElytra", true));
    private final BooleanSetting protectSpecial =
            flag("protectSpecial", Settings.getBoolean("invmanager.protectSpecial", true));
    private final List<BooleanSetting> locks =
            List.of(lock("feet"), lock("legs"), lock("chest"), lock("head"));
    private final IntSetting openDelay = delay("openDelayMs", 250);
    private final IntSetting manualDelay = delay("manualDelayMs", 500);
    private final IntSetting delayMin = delay("delayMinMs", 100);
    private final IntSetting delayMax = delay("delayMaxMs", 150);
    private enum Advanced { COLLAPSED, CLICKING }
    private enum Order { PRIORITY, NEAREST }
    private enum ClickTiming { TICK, FRAME }
    private final ModeSetting<Advanced> advanced = new ModeSetting.Builder<Advanced>()
            .name("autoarmor.advanced").defaultValue(Advanced.COLLAPSED)
            .option(Advanced.COLLAPSED, "collapsed").option(Advanced.CLICKING, "clicking").build();
    private final ModeSetting<Order> order = new ModeSetting.Builder<Order>()
            .name("autoarmor.order").defaultValue(Order.PRIORITY)
            .option(Order.PRIORITY, "priority").option(Order.NEAREST, "nearest").build();
    private final ModeSetting<ClickTiming> clickTiming = new ModeSetting.Builder<ClickTiming>()
            .name("autoarmor.clickTiming").defaultValue(ClickTiming.TICK)
            .option(ClickTiming.TICK, "tick").option(ClickTiming.FRAME, "frame").build();
    private final BooleanSetting distanceDelay = flag("distanceDelay", false);
    private final IntSetting delayPerSlot = new IntSetting.Builder()
            .name("autoarmor.delayPerSlotMs").defaultValue(20).range(0, 100).build();
    private InventorySession session = new InventorySession();
    private InventoryScreen screen;
    private AbstractContainerMenu screenMenu;
    private ClientLevel screenLevel;
    private final Set<Integer> mouseHeld = new HashSet<>();
    private int lastClickSlot = -1;
    // Fixed base deadline: sampled once after an attempt, never extended by observing a frame.
    private long nextActionAt, combatUntil;
    private String status = "Open inventory to equip armor";
    private String lastStatus = "";

    private AutoArmor() {
        super("autoarmor", "AutoArmor");
    }

    public boolean enabled() {
        return this.enabled.get();
    }

    public String statusText() {
        return this.screen == null && !this.lastStatus.isEmpty()
                ? "Last inventory: " + this.lastStatus
                : this.status;
    }

    public boolean locked(int index) {
        return this.locks.get(index - 36).get();
    }

    public void setLocked(int index, boolean value) {
        this.locks.get(index - 36).set(value);
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        this.enabled.set(value);
        reset();
        return 1;
    }

    @Override
    public void registerEvents() {
        InventoryClicks.init();
        EventBus.CLIENT_CONTEXT_CHANGED.register("AutoArmor.context", event -> reset());
        EventBus.TICK.register(
                "AutoArmor.tick", EventPriority.LOW,
                event -> update(event.client(), ClickTiming.TICK));
        EventBus.FRAME.register(
                "AutoArmor.frame", EventPriority.LOW,
                event -> update(event.client(), ClickTiming.FRAME));
        EventBus.ATTACK_ENTITY_POST.register(
                "AutoArmor.combat",
                event -> {
                    if (event.attacker() == Minecraft.getInstance().player)
                        this.combatUntil = System.nanoTime() + 500_000_000L;
                });
        EventBus.KEY_INPUT.register(
                "AutoArmor.key",
                event -> {
                    if (!event.isCancelled() && event.action() != InputConstants.RELEASE)
                        manualInput(Minecraft.getInstance());
                });
        EventBus.MOUSE_BUTTON.register(
                "AutoArmor.mouse",
                event -> {
                    Minecraft client = Minecraft.getInstance();
                    if (!(MinecraftClientAccess.screen(client) instanceof InventoryScreen)) return;
                    if (!event.isCancelled()) manualInput(client);
                    if (event.action() == InputConstants.RELEASE)
                        this.mouseHeld.remove(event.button().button());
                    else if (!event.isCancelled()) this.mouseHeld.add(event.button().button());
                });
    }

    public void reset() {
        this.failure.reset();
        this.session = new InventorySession();
        this.screen = null;
        this.screenMenu = null;
        this.screenLevel = null;
        this.mouseHeld.clear();
        this.lastClickSlot = -1;
        this.nextActionAt = this.combatUntil = 0;
        this.status = "Open inventory to equip armor";
        this.lastStatus = "";
    }

    private void enter(InventoryScreen current, Minecraft client, long now) {
        var menu = client.player.inventoryMenu;
        if (current == this.screen && menu == this.screenMenu && client.level == this.screenLevel)
            return;
        this.failure.reset();
        this.screen = current;
        this.screenMenu = menu;
        this.screenLevel = client.level;
        this.session = new InventorySession();
        this.mouseHeld.clear();
        this.lastClickSlot = -1;
        this.nextActionAt = now + this.openDelay.get() * 1_000_000L;
    }

    private void manualInput(Minecraft client) {
        if (!enabled()
                || !ClientReady.interaction(client)
                || !(MinecraftClientAccess.screen(client) instanceof InventoryScreen current)
                || client.player.containerMenu != client.player.inventoryMenu) return;
        long now = System.nanoTime();
        enter(current, client, now);
        this.lastClickSlot = -1;
        this.session.manualInput(snapshot(client), now, this.manualDelay.get());
    }

    private void update(Minecraft client, ClickTiming driver) {
        long now = System.nanoTime();
        if (!enabled()
                || !ClientReady.interaction(client)
                || !(MinecraftClientAccess.screen(client) instanceof InventoryScreen current)
                || client.player.containerMenu != client.player.inventoryMenu) {
            if (this.screen != null) {
                String previous = this.status;
                reset();
                this.lastStatus = previous;
            }
            return;
        }
        if (this.clickTiming.get() != driver) return;
        enter(current, client, now);
        var snapshot = snapshot(client);
        this.session.observe(snapshot, now);
        if (!client.isWindowActive()
                || client.isPaused()
                || !this.mouseHeld.isEmpty()
                || this.session.paused(now)) {
            this.status = "Paused · manual input";
            return;
        }
        if (!client.player.inventoryMenu.getCarried().isEmpty()) {
            this.status = "Paused · cursor holds an item";
            return;
        }
        if (AutoTotem.INSTANCE.inventoryBusy()
                || InventoryClicks.busyExcept(null)
                || InventoryClicks.recentlyBusy(now)
                || HotbarLease.isHeld()
                || PlacementCoordinator.busy()) {
            this.status = "Paused · another inventory action";
            return;
        }
        if (client.player.isDeadOrDying()
                || client.player.isSpectator()
                || client.player.isUsingItem()
                || client.gameMode.isDestroying()
                || now < this.combatUntil
                || moving(client)) {
            this.status = "Paused · movement or combat";
            return;
        }
        if (now < this.nextActionAt) return;
        var actions = plan(client, snapshot);
        if (actions.isEmpty()) {
            var planned = plan(client, snapshot, this.protectSpecial.get(), false);
            this.status =
                    !planned.isEmpty()
                            ? planned.stream().anyMatch(action -> needsArmorStorage(action)
                                    && !hasArmorStorage(client, action.beforeTarget()))
                                    ? "Paused · free one inventory slot to change armor"
                                    : "Paused · armor action unavailable"
                            : this.protectSpecial.get() && !plan(client, snapshot, false).isEmpty()
                            ? "Paused · Protect special items blocks armor"
                            : this.session.protectedSlots().isEmpty()
                                    ? "Ready"
                                    : "Ready · manual slots protected";
            return;
        }
        var menu = client.player.inventoryMenu;
        var action = choose(menu, snapshot, actions);
        int clickSlot = clickSlot(snapshot, action);
        // Recompute for the current candidate from the same base, including after policy changes.
        // Using now here would postpone a distance-delayed action on every frame forever.
        long actionAt = this.nextActionAt + distanceDelayNanos(menu, clickSlot);
        if (now < actionAt) return;
        if (!canExecute(client, snapshot, action)) {
            this.status = "Inventory changed · waiting to retry";
            return;
        }
        this.status = action.reason();
        int source = snapshot.menuSlot(action.source());
        int target = snapshot.menuSlot(action.target());
        boolean hotbar = action.source() < 9;
        if (this.failure.beforeClick(client, menu, clickSlot, null)) {
            this.status = "Misclick · retrying";
            this.nextActionAt = System.nanoTime() + Math.max(50, nextDelay()) * 1_000_000L;
            return;
        }
        if (!this.session.reserve(action, now)) {
            this.status = "Armor action cooling down";
            this.nextActionAt = now + 1_000_000_000L;
            return;
        }
        boolean changed;
        if (hotbar) {
            changed =
                    InventoryClicks.swap(
                            client,
                            menu,
                            target,
                            source,
                            action.source(),
                            action.beforeTarget(),
                            action.beforeSource());
        } else if (!action.beforeTarget().isEmpty()) {
            changed = InventoryClicks.quickMove(client, menu, target, action.beforeTarget());
        } else {
            changed = InventoryClicks.quickMove(client, menu, source, action.beforeSource());
            changed &= ItemStack.matches(menu.getSlot(target).getItem(), action.beforeSource());
        }
        this.status = changed ? "Armor updated" : "Inventory changed · waiting to retry";
        if (changed) this.lastClickSlot = clickSlot;
        this.nextActionAt = System.nanoTime()
                + (changed ? Math.max(50, nextDelay()) : 1000) * 1_000_000L;
    }

    private InventoryAction choose(
            AbstractContainerMenu menu, InventorySnapshot snapshot, List<InventoryAction> actions) {
        InventoryAction best = actions.getFirst();
        if (this.order.get() != Order.NEAREST
                || this.lastClickSlot < 0
                || this.lastClickSlot >= menu.slots.size()) return best;
        long bestDistance = distanceSquared(menu, this.lastClickSlot, clickSlot(snapshot, best));
        for (int i = 1; i < actions.size(); i++) {
            InventoryAction candidate = actions.get(i);
            boolean empty = candidate.beforeTarget().isEmpty();
            boolean bestEmpty = best.beforeTarget().isEmpty();
            long distance = distanceSquared(menu, this.lastClickSlot, clickSlot(snapshot, candidate));
            if (empty && !bestEmpty || empty == bestEmpty && distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static int clickSlot(InventorySnapshot snapshot, InventoryAction action) {
        return snapshot.menuSlot(
                action.source() < 9 || !action.beforeTarget().isEmpty()
                        ? action.target() : action.source());
    }

    private long distanceDelayNanos(AbstractContainerMenu menu, int clickSlot) {
        if (!this.distanceDelay.get()
                || this.lastClickSlot < 0
                || this.lastClickSlot >= menu.slots.size()) return 0;
        double slots = Math.sqrt(distanceSquared(menu, this.lastClickSlot, clickSlot)) / 18.0;
        return Math.round(slots * this.delayPerSlot.get() * 1_000_000.0);
    }

    private static long distanceSquared(AbstractContainerMenu menu, int from, int to) {
        var previous = menu.getSlot(from);
        var next = menu.getSlot(to);
        long x = (long) next.x - previous.x, y = (long) next.y - previous.y;
        return x * x + y * y;
    }

    private static boolean canExecute(
            Minecraft client, InventorySnapshot snapshot, InventoryAction action) {
        var menu = client.player.inventoryMenu;
        int sourceIndex = snapshot.menuSlot(action.source());
        int targetIndex = snapshot.menuSlot(action.target());
        if (sourceIndex < 0 || targetIndex < 0 || sourceIndex == targetIndex
                || sourceIndex >= menu.slots.size() || targetIndex >= menu.slots.size()) return false;
        var source = menu.getSlot(sourceIndex);
        var target = menu.getSlot(targetIndex);
        if (source.container != client.player.getInventory() || target.container != source.container
                || source.getContainerSlot() != action.source()
                || target.getContainerSlot() != action.target()
                || !source.isActive() || !target.isActive()
                || !source.mayPickup(client.player) || !target.mayPickup(client.player)
                || !ItemStack.matches(source.getItem(), action.beforeSource())
                || !ItemStack.matches(target.getItem(), action.beforeTarget())
                || !target.mayPlace(action.beforeSource())
                || target.getMaxStackSize(action.beforeSource()) < action.beforeSource().getCount()
                || !action.beforeTarget().isEmpty()
                        && (!source.mayPlace(action.beforeTarget())
                                || source.getMaxStackSize(action.beforeTarget())
                                        < action.beforeTarget().getCount())) return false;
        return !needsArmorStorage(action) || hasArmorStorage(client, action.beforeTarget());
    }

    private static boolean hasArmorStorage(Minecraft client, ItemStack item) {
        // QUICK_MOVE needs a real active storage slot. Never drop the old armor to make room.
        return client.player.inventoryMenu.slots.stream().anyMatch(slot ->
                slot.container == client.player.getInventory()
                        && slot.getContainerSlot() >= 0 && slot.getContainerSlot() < 36
                        && slot.isActive() && slot.getItem().isEmpty()
                        && slot.mayPlace(item)
                        && slot.getMaxStackSize(item) >= item.getCount());
    }

    private static boolean needsArmorStorage(InventoryAction action) {
        return action.source() >= 9 && !action.beforeTarget().isEmpty();
    }

    private static boolean moving(Minecraft client) {
        return !client.player.onGround()
                || client.player.getDeltaMovement().horizontalDistanceSqr() > .0001
                || client.options.keyUp.isDown()
                || client.options.keyDown.isDown()
                || client.options.keyLeft.isDown()
                || client.options.keyRight.isDown()
                || client.options.keyJump.isDown();
    }

    private static InventorySnapshot snapshot(Minecraft client) {
        return InventorySnapshot.capture(client.player.inventoryMenu, client.player.getInventory());
    }

    private List<InventoryAction> plan(Minecraft client, InventorySnapshot snapshot) {
        return plan(client, snapshot, this.protectSpecial.get());
    }

    private List<InventoryAction> plan(
            Minecraft client, InventorySnapshot snapshot, boolean protectSpecial) {
        return plan(client, snapshot, protectSpecial, true);
    }

    private List<InventoryAction> plan(
            Minecraft client, InventorySnapshot snapshot,
            boolean protectSpecial, boolean executableOnly) {
        var blocked = this.session.protectedSlots();
        var locks = new BitSet(4);
        for (int i = 0; i < 4; i++) if (this.locks.get(i).get()) locks.set(i);
        for (int i = 0; i < 41; i++) {
            int slot = snapshot.menuSlot(i);
            if (slot < 0 || !client.player.inventoryMenu.getSlot(slot).mayPickup(client.player))
                blocked.set(i);
        }
        if (executableOnly) {
            for (int source = 0; source < 36; source++) {
                if (blocked.get(source)) continue;
                ItemStack item = snapshot.item(source);
                int target = InventoryArmor.slot(item);
                if (target < 36 || target >= 40) continue;
                // Filter before best-source selection, so an unusable main-inventory upgrade
                // cannot hide a valid hotbar upgrade for the same armor part.
                var candidate = new InventoryAction(source, target, item, snapshot.item(target), "");
                if (!canExecute(client, snapshot, candidate)) blocked.set(source);
            }
        }
        return InventoryArmor.plan(
                        snapshot,
                        blocked,
                        InvManagerConfig.roles(),
                        protectSpecial,
                        this.keepElytra.get(),
                        locks);
    }

    public List<ArmorView> preview(Minecraft client) {
        var snapshot = ClientReady.interaction(client) ? snapshot(client) : null;
        var actions = snapshot == null ? List.<InventoryAction>of() : plan(client, snapshot);
        var planned = snapshot == null ? List.<InventoryAction>of()
                : plan(client, snapshot, this.protectSpecial.get(), false);
        var result = new ArrayList<ArmorView>();
        for (int index = 39; index >= 36; index--) {
            final int target = index;
            ItemStack item = snapshot == null ? ItemStack.EMPTY : snapshot.item(index);
            var action =
                    actions.stream().filter(candidate -> candidate.target() == target).findFirst();
            var unavailable = planned.stream()
                    .filter(candidate -> candidate.target() == target).findFirst();
            String unavailableReason = unavailable.map(candidate ->
                    needsArmorStorage(candidate) && !hasArmorStorage(client, candidate.beforeTarget())
                            ? "Free one inventory slot to change armor"
                            : "Armor action unavailable").orElse("No better available armor");
            String reason =
                    !enabled()
                            ? "AutoArmor off"
                            : locked(index)
                                    ? "Locked"
                                    : this.session.protectedSlots().get(index)
                                            ? "Manually placed this session"
                                            : this.keepElytra.get() && item.is(Items.ELYTRA)
                                                    ? "Keeping elytra"
                                                    : this.protectSpecial.get()
                                                                    && !InventoryItems.protection(
                                                                                    item)
                                                                            .isEmpty()
                                                            ? InventoryItems.protection(item)
                                                            : snapshot != null
                                                                            && snapshot.menuSlot(
                                                                                            index)
                                                                                    >= 0
                                                                            && !client.player
                                                                                    .inventoryMenu
                                                                                    .getSlot(
                                                                                            snapshot
                                                                                                    .menuSlot(
                                                                                                            index))
                                                                                    .mayPickup(
                                                                                            client.player)
                                                                    ? "Cannot remove this armor"
                                                                    : action.isPresent()
                                                                            ? action.get().reason()
                                                                            : unavailableReason;
            result.add(
                    new ArmorView(
                            index,
                            item.copy(),
                            action.map(InventoryAction::beforeSource)
                                    .orElse(ItemStack.EMPTY)
                                    .copy(),
                            reason,
                            locked(index)));
        }
        return List.copyOf(result);
    }

    public ModuleModel.Setting[] settings() {
        var result = new ArrayList<ModuleModel.Setting>();
        result.add(this.failure.setting());
        result.add(
                this.keepElytra.describe(
                        "keep_elytra",
                        "Keep elytra",
                        (client, value) -> {
                            this.keepElytra.set(value);
                            return 1;
                        }));
        result.add(
                this.protectSpecial.describe(
                        "protect_special",
                        "Protect special items",
                        (client, value) -> {
                            this.protectSpecial.set(value);
                            return 1;
                        }));
        for (int i = 0; i < 4; i++) {
            int part = i;
            result.add(
                    this.locks
                            .get(i)
                            .describe(
                                    "armor_lock_" + i,
                                    "Lock " + InventoryArmor.label(36 + i),
                                    (client, value) -> {
                                        this.locks.get(part).set(value);
                                        return 1;
                                    }));
        }
        result.add(
                this.openDelay.describe(
                        "open_delay",
                        "Open delay (ms)",
                        10,
                        (client, value) -> {
                            this.openDelay.set(value);
                            return 1;
                        }));
        result.add(
                this.manualDelay.describe(
                        "manual_delay",
                        "Manual pause (ms)",
                        10,
                        (client, value) -> {
                            this.manualDelay.set(value);
                            return 1;
                        }));
        result.add(
                SettingFactory.rangeValue(
                                "delay_ms",
                                "Action delay (ms)",
                                () -> Math.min(this.delayMin.get(), this.delayMax.get()),
                                () -> Math.max(this.delayMin.get(), this.delayMax.get()),
                                0,
                                1000,
                                10,
                                (client, min, max) -> {
                                    this.delayMin.set((int) Math.round(min));
                                    this.delayMax.set((int) Math.round(max));
                                    return 1;
                                })
                        .withDefault(100, 150));
        result.add(this.advanced.describe("advanced", "Advanced", (client, value) ->
                this.advanced.tryDeserialize(value) ? 1 : 0));
        result.add(this.order.describe("order", "Order", (client, value) ->
                this.order.tryDeserialize(value) ? 1 : 0)
                .visibleWhen(() -> this.advanced.get() == Advanced.CLICKING));
        result.add(this.clickTiming.describe("click_timing", "Click timing", (client, value) ->
                this.clickTiming.tryDeserialize(value) ? 1 : 0)
                .visibleWhen(() -> this.advanced.get() == Advanced.CLICKING));
        result.add(this.distanceDelay.describe("distance_delay", "Distance delay", (client, value) -> {
            this.distanceDelay.set(value);
            return 1;
        }).visibleWhen(() -> this.advanced.get() == Advanced.CLICKING));
        result.add(this.delayPerSlot.describe("delay_per_slot", "Delay per slot (ms)", 1,
                (client, value) -> {
                    this.delayPerSlot.set(value);
                    return 1;
                }).visibleWhen(() -> this.advanced.get() == Advanced.CLICKING && this.distanceDelay.get()));
        return result.toArray(ModuleModel.Setting[]::new);
    }

    private int nextDelay() {
        return ThreadLocalRandom.current()
                .nextInt(
                        Math.min(this.delayMin.get(), this.delayMax.get()),
                        Math.max(this.delayMin.get(), this.delayMax.get()) + 1);
    }

    private static BooleanSetting flag(String key, boolean fallback) {
        return new BooleanSetting.Builder().name("autoarmor." + key).defaultValue(fallback).build();
    }

    private static BooleanSetting lock(String name) {
        return flag(
                "armorLock." + name, Settings.getBoolean("invmanager.armorLock." + name, false));
    }

    private static IntSetting delay(String key, int fallback) {
        return new IntSetting.Builder()
                .name("autoarmor." + key)
                .defaultValue(Settings.getInt("invmanager." + key, fallback))
                .range(0, 1000)
                .build();
    }

    @Override
    public boolean isEnabled() {
        return this.enabled();
    }

    @Override
    protected String statusTag() {
        return this.statusText();
    }

    @Override
    protected Setting[] defineSettings() {
        return this.settings();
    }

    @Override
    public ModuleModel.Module toDescriptor() {
        return ModulePreview.attach(super.toDescriptor().withHudTag(""),LocalInventoryPreview::armor);
    }
}
