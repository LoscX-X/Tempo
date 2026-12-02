package com.blanoir.tempos.client.module.impl.world;


import static com.blanoir.tempos.client.module.framework.SettingFactory.customChoice;
import static com.blanoir.tempos.client.module.framework.SettingFactory.rangeValue;

import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.chat.ClientChat;
import com.blanoir.tempos.client.config.Settings;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.config.settings.StringSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.manager.inventory.InventoryClickFailure;
import com.blanoir.tempos.client.manager.inventory.InventoryClicks;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.framework.SettingFactory;
import com.blanoir.tempos.client.module.impl.world.cheststealer.ChestLootSelection;
import com.blanoir.tempos.client.module.impl.world.cheststealer.ChestStealPlan;

import net.minecraft.IdentifierException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@ModuleInfo(
        category = ModuleCategory.PLAYER,
        description = "Transfers items from an open container using the selected timing.")
public final class ChestStealer extends ClientFeature {
    public static final ChestStealer INSTANCE = new ChestStealer();

    private final InventoryClickFailure failure = new InventoryClickFailure("cheststealer");
    private long failureResumeAt;

    public com.blanoir.tempos.client.module.framework.ModuleModel.Setting failureSetting() {
        return this.failure.setting();
    }

    private final BooleanSetting enabled =
            new BooleanSetting.Builder().name("cheststealer.enabled").defaultValue(false).build();

    private final BooleanSetting all =
            new BooleanSetting.Builder().name("cheststealer.all").defaultValue(true).build();
    private final ModeSetting<String> mode =
            new ModeSetting.Builder<String>()
                    .name("cheststealer.mode")
                    .defaultValue("legit")
                    .option("legit", "legit")
                    .option("blatant", "blatant")
                    .build();
    private final BooleanSetting autoClose =
            new BooleanSetting.Builder().name("cheststealer.autoClose").defaultValue(true).build();
    private final IntSetting closeDelayMinMs =
            new IntSetting.Builder()
                    .name("cheststealer.closeDelayMinMs")
                    .defaultValue(0)
                    .range(0, 5000)
                    .build();
    private final IntSetting closeDelayMaxMs =
            new IntSetting.Builder()
                    .name("cheststealer.closeDelayMaxMs")
                    .defaultValue(0)
                    .range(0, 5000)
                    .build();

    private final StringSetting items =
            new StringSetting.Builder().name("cheststealer.items").defaultValue("").build();

    private final IntSetting delayMinMs =
            new IntSetting.Builder()
                    .name("cheststealer.delayMinMs")
                    .defaultValue(legacyDelay(100))
                    .range(0, 1000)
                    .build();
    private final IntSetting delayMaxMs =
            new IntSetting.Builder()
                    .name("cheststealer.delayMaxMs")
                    .defaultValue(legacyDelay(150))
                    .range(0, 1000)
                    .build();

    private enum Advanced { COLLAPSED, SELECTION, TIMING }

    private final ModeSetting<Advanced> advanced = new ModeSetting.Builder<Advanced>()
            .name("cheststealer.advanced").defaultValue(Advanced.COLLAPSED)
            .option(Advanced.COLLAPSED, "collapsed").option(Advanced.SELECTION, "selection")
            .option(Advanced.TIMING, "timing").build();
    private final ModeSetting<ChestLootSelection.Order> order =
            new ModeSetting.Builder<ChestLootSelection.Order>()
                    .name("cheststealer.order").defaultValue(ChestLootSelection.Order.INDEX)
                    .option(ChestLootSelection.Order.INDEX, "index")
                    .option(ChestLootSelection.Order.NEAREST, "nearest")
                    .option(ChestLootSelection.Order.RANDOM, "random")
                    .option(ChestLootSelection.Order.SERPENTINE, "serpentine").build();
    private final BooleanSetting smartLoot = new BooleanSetting.Builder()
            .name("cheststealer.smartLoot").defaultValue(false).build();
    private final BooleanSetting customStartDelay = new BooleanSetting.Builder()
            .name("cheststealer.customStartDelay").defaultValue(false).build();
    private final IntSetting startDelayMinMs = new IntSetting.Builder()
            .name("cheststealer.startDelayMinMs").defaultValue(100).range(0, 1000).build();
    private final IntSetting startDelayMaxMs = new IntSetting.Builder()
            .name("cheststealer.startDelayMaxMs").defaultValue(150).range(0, 1000).build();
    private final IntSetting minimumOpenMs = new IntSetting.Builder()
            .name("cheststealer.minimumOpenMs").defaultValue(0).range(0, 5000).build();
    private final BooleanSetting closeWhenFull = new BooleanSetting.Builder()
            .name("cheststealer.closeWhenFull").defaultValue(false).build();

    private final Set<Identifier> lockedItems = loadLockedItems();
    private AbstractContainerMenu lastHandler;
    private long nextStealAtNanos;
    private boolean tookItems;
    private int closeAfterTick = Integer.MIN_VALUE;
    private long closeAtNanos;
    private boolean blatantStalled;
    private long openedAtNanos;
    private boolean awaitingStart;
    private final ChestLootSelection selection = new ChestLootSelection();
    private final Object inventoryOwner = new Object();

    private ChestStealer() {
        super("cheststealer", "ChestStealer");
    }

    @Override
    public void registerEvents() {
        InventoryClicks.init();
        EventBus.CLIENT_CONTEXT_CHANGED.register(
                "ChestStealer.context", event -> resetScreenState());
        EventBus.TICK.register(
                "ChestStealer.tick",
                event -> {
                    if (!legitMode()) tick(event.client());
                });
        EventBus.FRAME.register(
                "ChestStealer.frame",
                event -> {
                    if (legitMode()) tick(event.client());
                });
    }

    private void tick(Minecraft client) {
        var currentPlayer = client == null ? null : client.player;
        var currentGameMode = client == null ? null : client.gameMode;
        if (!this.enabled.get()
                || client == null
                || currentPlayer == null
                || currentGameMode == null) {
            resetScreenState();
            return;
        }

        // Only steal from chest-like storage (chests, barrels, ender chests, shulker boxes).
        // Crafting tables, furnaces, anvils and other utility screens are ignored.
        if (!(MinecraftClientAccess.screen(client) instanceof ContainerScreen)
                && !(MinecraftClientAccess.screen(client) instanceof ShulkerBoxScreen)) {
            resetScreenState();
            return;
        }

        AbstractContainerMenu handler =
                ((AbstractContainerScreen<?>) MinecraftClientAccess.screen(client)).getMenu();
        if (currentPlayer.containerMenu != handler
                || !handler.getCarried().isEmpty()
                || InventoryClicks.busyExcept(this.inventoryOwner)) {
            resetCloseState();
            return;
        }
        long now = System.nanoTime();

        if (handler != this.lastHandler) {
            this.failure.reset();
            this.failureResumeAt = 0;
            this.lastHandler = handler;
            this.openedAtNanos = now;
            int initialDelay = this.customStartDelay.get()
                    ? ThreadLocalRandom.current().nextInt(
                            Math.min(this.startDelayMinMs.get(), this.startDelayMaxMs.get()),
                            Math.max(this.startDelayMinMs.get(), this.startDelayMaxMs.get()) + 1)
                    : legitMode() ? nextDelayMs() : 0;
            this.nextStealAtNanos = now + initialDelay * 1_000_000L;
            this.awaitingStart = true;
            this.selection.begin(handler, this.order.get());
            this.tookItems = false;
            resetCloseState();
            this.blatantStalled = false;
        }
        if (this.awaitingStart) {
            if (now - this.nextStealAtNanos < 0L) return;
            this.awaitingStart = false;
        }
        if (now < this.failureResumeAt) {
            resetCloseState();
            return;
        }

        if (!legitMode()) {
            if (this.blatantStalled) {
                resetCloseState();
                return;
            }
            if (this.closeAfterTick != Integer.MIN_VALUE) {
                closeIfFinished(client, handler);
                return;
            }
            stealBlatant(client, handler);
            closeIfFinished(client, handler);
            return;
        }

        var scan = scan(client, handler);
        List<Integer> candidates = this.selection.ordered(handler, scan.available(), this.order.get());
        if (candidates.isEmpty()) {
            closeIfFinished(client, handler);
            return;
        }
        resetCloseState();
        if (now - this.nextStealAtNanos < 0L) {
            return;
        }

        int index = candidates.getFirst();
        Slot source = handler.slots.get(index);
        ItemStack expected = source.getItem().copy();
        if (!InventoryClicks.acquire(this.inventoryOwner)) return;
        boolean moved = false;
        try {
            if (this.failure.beforeClick(client, handler, index, this.inventoryOwner)) {
                this.nextStealAtNanos = now + Math.max(50, nextDelayMs()) * 1_000_000L;
                this.failureResumeAt = this.nextStealAtNanos;
                return;
            }
            if (currentPlayer.containerMenu != handler || !handler.getCarried().isEmpty()
                    || InventoryClicks.busyExcept(this.inventoryOwner)
                    || !ItemStack.matches(expected, source.getItem())
                    || !shouldSteal(expected) || !ChestLootSelection.canTransfer(client, handler, index, true)) {
                this.failureResumeAt = now + Math.max(50, nextDelayMs()) * 1_000_000L;
                return;
            }
            currentGameMode.handleContainerInput(
                    handler.containerId, index, 0, ContainerInput.QUICK_MOVE, currentPlayer);
            ItemStack after = source.getItem();
            moved = currentPlayer.containerMenu == handler && handler.getCarried().isEmpty()
                    && (after.isEmpty() || ItemStack.isSameItemSameComponents(after, expected)
                            && after.getCount() < expected.getCount());
            if (moved) {
                this.tookItems = true;
                this.selection.transferred(index);
            }
        } finally {
            InventoryClicks.release(this.inventoryOwner);
        }
        this.nextStealAtNanos = System.nanoTime() + nextDelayMs() * 1_000_000L;
        if (moved) closeIfFinished(client, handler);
    }

    private void stealBlatant(Minecraft client, AbstractContainerMenu handler) {
        if (!InventoryClicks.acquire(this.inventoryOwner)) return;
        try {
            int[] inventorySlots = ChestLootSelection.playerSlots(handler, client.player.getInventory());
            var sources = this.selection.ordered(handler, scan(client, handler).available(), this.order.get());
            var plan =
                    ChestStealPlan.build(
                            handler.slots.stream().map(slot -> slot.getItem().copy()).toList(),
                            inventorySlots,
                            sources,
                            (index, item) -> ChestLootSelection.acceptsSwap(client, handler, index, item));
            // Native prediction updates each pair before the next pair in the same client tick.
            // A 36-stack batch uses at most 63 swaps (27 are internal hotbar shuttles).
            for (var action : plan) {
                if (this.failure.beforeClick(client, handler, action.slot(), this.inventoryOwner)) {
                    resetCloseState();
                    this.failureResumeAt =
                            System.nanoTime() + Math.max(50, nextDelayMs()) * 1_000_000L;
                    return;
                }
                if (!preparedSwap(client, handler, action)) {
                    this.blatantStalled = true;
                    resetCloseState();
                    return;
                }
                this.tookItems |= action.fromContainer();
                if (action.fromContainer()) this.selection.transferred(action.slot());
            }
        } finally {
            InventoryClicks.release(this.inventoryOwner);
        }
    }

    private static boolean preparedSwap(
            Minecraft client, AbstractContainerMenu handler, ChestStealPlan.Swap action) {
        if (!swapReady(client, handler, action)) return false;
        Slot slot = handler.getSlot(action.slot()), hotbar = handler.getSlot(action.hotbarSlot());
        // Survival middle click is CLONE/button 2, interpreted as MIDDLE/NOTHING by
        // Bukkit. It must target the very same slot as the following NUMBER_KEY/SWAP.
        // Creative CLONE creates a carried item, so creative uses only the real swap.
        if (!client.player.getAbilities().instabuild) {
            client.gameMode.handleContainerInput(
                    handler.containerId, action.slot(), 2, ContainerInput.CLONE, client.player);
            if (!swapReady(client, handler, action)) return false;
        }
        client.gameMode.handleContainerInput(
                handler.containerId,
                action.slot(),
                action.button(),
                ContainerInput.SWAP,
                client.player);
        return handler.getCarried().isEmpty()
                && ItemStack.matches(slot.getItem(), action.beforeHotbar())
                && ItemStack.matches(hotbar.getItem(), action.beforeSlot());
    }

    private static boolean swapReady(
            Minecraft client, AbstractContainerMenu handler, ChestStealPlan.Swap action) {
        if (client.player == null || client.gameMode == null
                || client.player.containerMenu != handler || !handler.getCarried().isEmpty()) return false;
        Slot slot = handler.getSlot(action.slot()), hotbar = handler.getSlot(action.hotbarSlot());
        return slot.isActive() && hotbar.isActive()
                && ItemStack.matches(slot.getItem(), action.beforeSlot())
                && ItemStack.matches(hotbar.getItem(), action.beforeHotbar())
                && slot.mayPickup(client.player) && hotbar.mayPickup(client.player)
                && (action.beforeSlot().isEmpty() || hotbar.mayPlace(action.beforeSlot())
                        && hotbar.getMaxStackSize(action.beforeSlot()) >= action.beforeSlot().getCount())
                && (action.beforeHotbar().isEmpty() || slot.mayPlace(action.beforeHotbar())
                        && slot.getMaxStackSize(action.beforeHotbar()) >= action.beforeHotbar().getCount());
    }

    private ChestLootSelection.Scan scan(Minecraft client, AbstractContainerMenu handler) {
        return ChestLootSelection.scan(client, handler, legitMode(), this.smartLoot.get(), this::shouldSteal);
    }

    private boolean shouldSteal(ItemStack stack) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return this.all.get() || this.lockedItems.contains(id);
    }

    private void closeIfFinished(Minecraft client, AbstractContainerMenu handler) {
        // Finish a real looting session; an opening menu can be temporarily empty
        // before its contents arrive. Failed/full-inventory clicks do not finish it.
        if (!this.autoClose.get() || this.blatantStalled || System.nanoTime() < this.failureResumeAt
                || client.player.containerMenu != handler || !handler.getCarried().isEmpty()
                || InventoryClicks.busyExcept(this.inventoryOwner)) {
            resetCloseState();
            return;
        }
        var scan = scan(client, handler);
        boolean finished = this.tookItems && !scan.wanted();
        boolean full = this.closeWhenFull.get() && scan.full();
        if (!scan.available().isEmpty() || !finished && !full) {
            resetCloseState();
            return;
        }
        // Sample once after looting finishes. Keep Blatant's next-tick safeguard;
        // every waiting pass still rechecks contents so late slot updates resume looting.
        long now = System.nanoTime();
        if (this.closeAfterTick == Integer.MIN_VALUE) {
            this.closeAfterTick = client.player.tickCount + (legitMode() ? 0 : 1);
            int delay =
                    ThreadLocalRandom.current().nextInt(closeDelayMinMs(), closeDelayMaxMs() + 1);
            this.closeAtNanos = now + delay * 1_000_000L;
        }
        if (client.player.tickCount - this.closeAfterTick < 0 || now - this.closeAtNanos < 0L
                || now - this.openedAtNanos < this.minimumOpenMs.get() * 1_000_000L)
            return;
        client.player.closeContainer();
        resetScreenState();
    }

    private void resetScreenState() {
        this.failure.reset();
        this.failureResumeAt = 0;
        this.lastHandler = null;
        this.nextStealAtNanos = 0L;
        this.openedAtNanos = 0L;
        this.awaitingStart = false;
        this.selection.reset();
        this.tookItems = false;
        resetCloseState();
        this.blatantStalled = false;
    }

    private void resetCloseState() {
        this.closeAfterTick = Integer.MIN_VALUE;
        this.closeAtNanos = 0L;
    }

    public int showStatus(Minecraft client) {
        ClientChat.send(
                client,
                "ChestStealer: "
                        + statusText()
                        + ", mode: "
                        + modeName()
                        + ", delay: "
                        + delayMinMs()
                        + "-"
                        + delayMaxMs()
                        + "ms"
                        + ", close delay: "
                        + closeDelayMinMs()
                        + "-"
                        + closeDelayMaxMs()
                        + "ms"
                        + ", locked items: "
                        + lockedItemsText()
                        + ".");
        return 1;
    }

    @Override
    public int setEnabled(Minecraft client, boolean newEnabled) {
        this.enabled.set(newEnabled);
        resetScreenState();
        ClientChat.send(client, "ChestStealer " + statusText() + ". Mode: " + modeName() + ".");
        return 1;
    }

    public int setDelayMs(Minecraft ignoredClient, int delayMs) {
        return setDelayRange(ignoredClient, delayMs, delayMs);
    }

    public int setDelayRange(Minecraft ignoredClient, int minMs, int maxMs) {
        this.delayMinMs.set(Math.min(minMs, maxMs));
        this.delayMaxMs.set(Math.max(minMs, maxMs));
        resetScreenState();
        return 1;
    }

    public int delayMinMs() {
        return Math.min(this.delayMinMs.get(), this.delayMaxMs.get());
    }

    public int delayMaxMs() {
        return Math.max(this.delayMinMs.get(), this.delayMaxMs.get());
    }

    private int nextDelayMs() {
        return ThreadLocalRandom.current().nextInt(delayMinMs(), delayMaxMs() + 1);
    }

    private static int legacyDelay(int fallback) {
        return Math.clamp(Settings.getInt("cheststealer.delayMs", fallback), 0, 1000);
    }

    public int setAll(Minecraft ignoredClient, boolean all) {
        this.all.set(all);
        resetScreenState();
        return 1;
    }

    public int setMode(Minecraft client, String mode) {
        if (!this.mode.tryDeserialize(mode)) {
            throw new IllegalArgumentException("ChestStealer mode must be legit or blatant.");
        }
        resetScreenState();
        return 1;
    }

    public int setAutoClose(Minecraft ignoredClient, boolean autoClose) {
        this.autoClose.set(autoClose);
        resetCloseState();
        return 1;
    }

    public boolean autoClose() {
        return this.autoClose.get();
    }

    public int setCloseDelayRange(Minecraft ignoredClient, int minMs, int maxMs) {
        this.closeDelayMinMs.set(Math.min(minMs, maxMs));
        this.closeDelayMaxMs.set(Math.max(minMs, maxMs));
        resetCloseState();
        return 1;
    }

    public int closeDelayMinMs() {
        return Math.min(this.closeDelayMinMs.get(), this.closeDelayMaxMs.get());
    }

    public int closeDelayMaxMs() {
        return Math.max(this.closeDelayMinMs.get(), this.closeDelayMaxMs.get());
    }

    public boolean legitMode() {
        return this.mode.get().equals("legit");
    }

    public boolean allItems() {
        return this.all.get();
    }

    public String modeName() {
        return this.mode.serialized();
    }

    public String statusText() {
        return this.enabled.get() ? "enabled" : "disabled";
    }

    public com.google.gson.JsonArray selectedItems() {
        var result = new com.google.gson.JsonArray();
        this.lockedItems.forEach(id -> result.add(SettingFactory.entry(id.toString(), null)));
        return result;
    }

    public void setSelectedItems(Minecraft client, com.google.gson.JsonElement value) {
        if (!SettingFactory.valid("item_list", value))
            throw new IllegalArgumentException("Invalid item list");
        this.lockedItems.clear();
        value.getAsJsonArray()
                .forEach(
                        entry ->
                                this.lockedItems.add(
                                        Identifier.parse(
                                                entry.getAsJsonObject().get("id").getAsString())));
        this.items.set(
                this.lockedItems.stream()
                        .map(Identifier::toString)
                        .collect(Collectors.joining(",")));
        resetCloseState();
    }

    private String lockedItemsText() {
        if (this.all.get()) return "all";
        if (this.lockedItems.isEmpty()) {
            return "none";
        }

        return this.lockedItems.stream()
                .map(Identifier::toString)
                .collect(Collectors.joining(", "));
    }

    private Set<Identifier> loadLockedItems() {
        String value = this.items.get();

        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .map(ChestStealer::normalizeItemId)
                .filter(id -> id != null)
                .filter(ChestStealer::itemExists)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Identifier normalizeItemId(String itemName) {
        String normalized = itemName.trim().toLowerCase();

        if (!normalized.contains(":")) {
            normalized = "minecraft:" + normalized;
        }

        try {
            return Identifier.parse(normalized);
        } catch (IdentifierException exception) {
            return null;
        }
    }

    private static boolean itemExists(Identifier id) {
        return BuiltInRegistries.ITEM.getOptional(id).isPresent();
    }

    @Override
    public boolean isEnabled() {
        return Settings.getBoolean("cheststealer.enabled", false);
    }

    @Override
    protected String statusTag() {
        return this.modeName();
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            customChoice(
                            "mode",
                            "Mode",
                            this::modeName,
                            java.util.List.of("legit", "blatant"),
                            this::setMode)
                    .withDefault("legit"),
            all.describeStored("all", "All", this::setAll),
            this.failureSetting(),
            autoClose.describeStored("auto_close", "Auto close", this::setAutoClose),
            rangeValue(
                            "close_delay_ms",
                            "Close delay (ms)",
                            this::closeDelayMinMs,
                            this::closeDelayMaxMs,
                            0,
                            5000,
                            10,
                            (client, low, high) ->
                                    this.setCloseDelayRange(client, (int) low, (int) high))
                    .withDefault(0, 0)
                    .visibleWhen(this::autoClose),
            rangeValue(
                            "delay_ms",
                            "Delay (ms)",
                            this::delayMinMs,
                            this::delayMaxMs,
                            0,
                            1000,
                            1,
                            (client, low, high) ->
                                    this.setDelayRange(client, (int) low, (int) high))
                    .withDefault(100, 150)
                    .visibleWhen(this::legitMode),
            SettingFactory.registryList(
                            "items",
                            "Items",
                            "item",
                            this::selectedItems,
                            this::setSelectedItems,
                            new com.google.gson.JsonArray())
                    .visibleWhen(() -> !this.allItems()),
            this.advanced.describe("advanced", "Advanced", (client, value) ->
                    this.advanced.tryDeserialize(value) ? 1 : 0),
            this.order.describe("order", "Order", (client, value) -> {
                var before = this.order.get();
                if (!this.order.tryDeserialize(value)) return 0;
                if (before != this.order.get()) resetScreenState();
                return 1;
            }).visibleWhen(() -> this.advanced.get() == Advanced.SELECTION),
            this.smartLoot.describe("smart_loot", "Smart loot", (client, value) -> {
                if (this.smartLoot.get() != value) { this.smartLoot.set(value); resetScreenState(); }
                return 1;
            }).visibleWhen(() -> this.advanced.get() == Advanced.SELECTION),
            this.customStartDelay.describe("custom_start_delay", "Custom start delay", (client, value) -> {
                if (this.customStartDelay.get() != value) { this.customStartDelay.set(value); resetScreenState(); }
                return 1;
            }).visibleWhen(() -> this.advanced.get() == Advanced.TIMING),
            this.startDelayMinMs.describeStoredRange("start_delay_ms", "Start delay (ms)",
                    this.startDelayMaxMs, 1, (client, low, high) -> {
                        this.startDelayMinMs.set(Math.min(low, high));
                        this.startDelayMaxMs.set(Math.max(low, high));
                        resetScreenState();
                        return 1;
                    }).visibleWhen(() -> this.advanced.get() == Advanced.TIMING && this.customStartDelay.get()),
            this.minimumOpenMs.describe("minimum_open_ms", "Minimum open time (ms)", 10, (client, value) -> {
                if (this.minimumOpenMs.get() != value) { this.minimumOpenMs.set(value); resetScreenState(); }
                return 1;
            }).visibleWhen(() -> this.advanced.get() == Advanced.TIMING && this.autoClose.get()),
            this.closeWhenFull.describe("close_when_full", "Close when full", (client, value) -> {
                if (this.closeWhenFull.get() != value) { this.closeWhenFull.set(value); resetScreenState(); }
                return 1;
            }).visibleWhen(() -> this.advanced.get() == Advanced.TIMING && this.autoClose.get())
        };
    }
}
