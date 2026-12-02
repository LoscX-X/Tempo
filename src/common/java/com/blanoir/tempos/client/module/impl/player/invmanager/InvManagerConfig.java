package com.blanoir.tempos.client.module.impl.player.invmanager;

import com.blanoir.tempos.client.config.Settings;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.module.framework.ModuleModel;
import com.blanoir.tempos.client.module.framework.SettingFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class InvManagerConfig {
    private static final BooleanSetting ENABLED = bool("enabled", false);
    private static final BooleanSetting SORT = bool("sort", true);
    private static final BooleanSetting REFILL = bool("refill", true);
    private static final BooleanSetting PROTECT_SPECIAL = bool("protectSpecial", true);
    private static final IntSetting OPEN_DELAY = delay("openDelayMs", 250);
    private static final IntSetting MANUAL_DELAY = delay("manualDelayMs", 500);
    private static final IntSetting DELAY_MIN = delay("delayMinMs", 100);
    private static final IntSetting DELAY_MAX = delay("delayMaxMs", 150);
    private static final List<ModeSetting<InventoryRole>> ROLES = createRoles();
    private enum Advanced { COLLAPSED, STACKING, TIMING }
    private static final ModeSetting<Advanced> ADVANCED = new ModeSetting.Builder<Advanced>()
            .name("invmanager.advanced").defaultValue(Advanced.COLLAPSED)
            .option(Advanced.COLLAPSED, "collapsed").option(Advanced.STACKING, "stacking")
            .option(Advanced.TIMING, "timing").build();
    private static final BooleanSetting MERGE = bool("mergeStacks", false);
    private static final ModeSetting<InventoryMergePlan.Destination> MERGE_DESTINATION =
            new ModeSetting.Builder<InventoryMergePlan.Destination>()
                    .name("invmanager.mergeDestination").defaultValue(InventoryMergePlan.Destination.BOTH)
                    .option(InventoryMergePlan.Destination.HOTBAR, "hotbar")
                    .option(InventoryMergePlan.Destination.STORAGE, "storage")
                    .option(InventoryMergePlan.Destination.BOTH, "both").build();
    private static final BooleanSetting CUSTOM_OPEN_DELAY = bool("customOpenDelay", false);
    private static final IntSetting OPEN_MIN = delay("openDelayMinMs", 150);
    private static final IntSetting OPEN_MAX = delay("openDelayMaxMs", 250);
    private static final BooleanSetting AUTO_CLOSE = bool("autoClose", false);
    private static final IntSetting CLOSE_MIN = delay("closeDelayMinMs", 100);
    private static final IntSetting CLOSE_MAX = delay("closeDelayMaxMs", 200);
    private static final IntSetting MINIMUM_OPEN = new IntSetting.Builder()
            .name("invmanager.minimumOpenMs").defaultValue(0).range(0, 5000).build();
    public static final String ONCE_KEY = "keybind.action.invmanager_once";

    private InvManagerConfig() {}

    public static boolean enabled() {
        return ENABLED.get();
    }

    static void enabled(boolean value) {
        ENABLED.set(value);
    }

    static boolean sort() {
        return SORT.get();
    }

    static boolean refill() {
        return REFILL.get();
    }

    static boolean protectSpecial() {
        return PROTECT_SPECIAL.get();
    }

    static int nextOpenDelay() {
        return CUSTOM_OPEN_DELAY.get() ? between(OPEN_MIN, OPEN_MAX) : OPEN_DELAY.get();
    }

    static boolean mergeStacks() {
        return MERGE.get();
    }

    static InventoryMergePlan.Destination mergeDestination() {
        return MERGE_DESTINATION.get();
    }

    static boolean autoClose() {
        return AUTO_CLOSE.get();
    }

    static int nextCloseDelay() {
        return between(CLOSE_MIN, CLOSE_MAX);
    }

    static int minimumOpen() {
        return MINIMUM_OPEN.get();
    }

    private static int between(IntSetting min, IntSetting max) {
        return ThreadLocalRandom.current().nextInt(
                Math.min(min.get(), max.get()), Math.max(min.get(), max.get()) + 1);
    }

    /** Value-only change detection. Category, key binding and random samples are excluded. */
    static List<Object> behavior() {
        return List.of(SORT.get(), REFILL.get(), PROTECT_SPECIAL.get(), OPEN_DELAY.get(),
                MANUAL_DELAY.get(), DELAY_MIN.get(), DELAY_MAX.get(), roles(), MERGE.get(),
                MERGE_DESTINATION.get(), CUSTOM_OPEN_DELAY.get(), OPEN_MIN.get(), OPEN_MAX.get(),
                AUTO_CLOSE.get(), CLOSE_MIN.get(), CLOSE_MAX.get(), MINIMUM_OPEN.get(),
                Settings.getInt("invmanager.failureRate", 0),
                Settings.getString("invmanager.rules", ""),
                java.util.stream.IntStream.range(0, 10)
                        .mapToObj(index -> Settings.getString("invmanager.rule.slot." + index, "")).toList());
    }

    static int manualDelay() {
        return MANUAL_DELAY.get();
    }

    static int nextDelay() {
        return ThreadLocalRandom.current()
                .nextInt(
                        Math.min(DELAY_MIN.get(), DELAY_MAX.get()),
                        Math.max(DELAY_MIN.get(), DELAY_MAX.get()) + 1);
    }

    public static List<InventoryRole> roles() {
        return ROLES.stream().map(ModeSetting::get).toList();
    }

    public static void setRole(int slot, InventoryRole role) {
        if (slot < 0 || slot >= ROLES.size())
            throw new IllegalArgumentException("Invalid role slot");
        ROLES.get(slot).set(role);
    }

    public static String onceKey() {
        return Settings.getString(ONCE_KEY, "");
    }

    public static ModuleModel.Setting[] settings() {
        var result = new ArrayList<ModuleModel.Setting>();
        result.add(InvManager.INSTANCE.failureSetting());
        result.add(
                SettingFactory.text(
                                "item_rules",
                                "Item rules",
                                () -> Settings.getString("invmanager.rules", ""),
                                (client, value) -> {
                                    Settings.setString("invmanager.rules", value);
                                    return 1;
                                })
                        .withDefault("")
                        .visibleWhen(() -> false));
        for (int i = 0; i < 10; i++) {
            final String key = "invmanager.rule.slot." + i;
            result.add(
                    SettingFactory.text(
                                    "rule_slot_" + i,
                                    "Item group " + (i + 1),
                                    () -> Settings.getString(key, ""),
                                    (client, value) -> {
                                        Settings.setString(key, value);
                                        return 1;
                                    })
                            .withDefault("")
                            .visibleWhen(() -> false));
        }
        result.add(
                SORT.describe(
                        "sort",
                        "Sort hotbar",
                        (client, value) -> {
                            SORT.set(value);
                            return 1;
                        }));
        result.add(
                REFILL.describe(
                        "refill",
                        "Refill empty slots",
                        (client, value) -> {
                            REFILL.set(value);
                            return 1;
                        }));
        result.add(
                PROTECT_SPECIAL.describe(
                        "protect_special",
                        "Protect special items",
                        (client, value) -> {
                            PROTECT_SPECIAL.set(value);
                            return 1;
                        }));
        result.add(
                OPEN_DELAY.describe(
                        "open_delay",
                        "Open delay (ms)",
                        10,
                        (client, value) -> {
                            OPEN_DELAY.set(value);
                            return 1;
                        }).visibleWhen(() -> !CUSTOM_OPEN_DELAY.get()));
        result.add(
                MANUAL_DELAY.describe(
                        "manual_delay",
                        "Manual pause (ms)",
                        10,
                        (client, value) -> {
                            MANUAL_DELAY.set(value);
                            return 1;
                        }));
        result.add(
                SettingFactory.rangeValue(
                                "delay_ms",
                                "Action delay (ms)",
                                () -> Math.min(DELAY_MIN.get(), DELAY_MAX.get()),
                                () -> Math.max(DELAY_MIN.get(), DELAY_MAX.get()),
                                0,
                                1000,
                                1,
                                (client, low, high) -> {
                                    DELAY_MIN.set((int) Math.min(low, high));
                                    DELAY_MAX.set((int) Math.max(low, high));
                                    return 1;
                                })
                        .withDefault(100, 150));
        for (int i = 0; i < ROLES.size(); i++) {
            int index = i;
            result.add(
                    ROLES.get(i)
                            .describe(
                                    "slot_" + (i + 1),
                                    i == 9 ? "Offhand" : "Slot " + (i + 1),
                                    (client, value) -> {
                                        if (!ROLES.get(index).tryDeserialize(value))
                                            throw new IllegalArgumentException("Unknown slot role");
                                        return 1;
                                    }));
        }
        result.add(ADVANCED.describe("advanced", "Advanced", (client, value) ->
                ADVANCED.tryDeserialize(value) ? 1 : 0));
        result.add(MERGE.describe("merge_stacks", "Merge stacks", (client, value) -> {
            MERGE.set(value);
            return 1;
        }).visibleWhen(() -> ADVANCED.get() == Advanced.STACKING));
        result.add(MERGE_DESTINATION.describe("merge_destination", "Merge destination", (client, value) ->
                MERGE_DESTINATION.tryDeserialize(value) ? 1 : 0)
                .visibleWhen(() -> ADVANCED.get() == Advanced.STACKING && MERGE.get()));
        result.add(CUSTOM_OPEN_DELAY.describe("custom_open_delay", "Custom open delay", (client, value) -> {
            CUSTOM_OPEN_DELAY.set(value);
            return 1;
        }).visibleWhen(() -> ADVANCED.get() == Advanced.TIMING));
        result.add(OPEN_MIN.describeStoredRange("open_delay_range", "Open delay range (ms)", OPEN_MAX, 10,
                (client, min, max) -> {
                    OPEN_MIN.set(Math.min(min, max));
                    OPEN_MAX.set(Math.max(min, max));
                    return 1;
                }).visibleWhen(() -> ADVANCED.get() == Advanced.TIMING && CUSTOM_OPEN_DELAY.get()));
        result.add(AUTO_CLOSE.describe("auto_close", "Auto close", (client, value) -> {
            AUTO_CLOSE.set(value);
            return 1;
        }).visibleWhen(() -> ADVANCED.get() == Advanced.TIMING));
        result.add(CLOSE_MIN.describeStoredRange("close_delay", "Close delay (ms)", CLOSE_MAX, 10,
                (client, min, max) -> {
                    CLOSE_MIN.set(Math.min(min, max));
                    CLOSE_MAX.set(Math.max(min, max));
                    return 1;
                }).visibleWhen(() -> ADVANCED.get() == Advanced.TIMING && AUTO_CLOSE.get()));
        result.add(MINIMUM_OPEN.describe("minimum_open", "Minimum open time (ms)", 10, (client, value) -> {
            MINIMUM_OPEN.set(value);
            return 1;
        }).visibleWhen(() -> ADVANCED.get() == Advanced.TIMING && AUTO_CLOSE.get()));
        return result.toArray(ModuleModel.Setting[]::new);
    }

    private static List<ModeSetting<InventoryRole>> createRoles() {
        InventoryRole[] defaults = {
            InventoryRole.SWORD,
            InventoryRole.BLOCK,
            InventoryRole.PICKAXE,
            InventoryRole.AXE,
            InventoryRole.FREE,
            InventoryRole.FREE,
            InventoryRole.PEARL,
            InventoryRole.BOW,
            InventoryRole.FOOD,
            InventoryRole.LOCKED
        };
        var roles = new ArrayList<ModeSetting<InventoryRole>>();
        for (int i = 0; i < defaults.length; i++) {
            var builder =
                    new ModeSetting.Builder<InventoryRole>()
                            .name("invmanager.slot." + i)
                            .defaultValue(defaults[i]);
            for (InventoryRole role : InventoryRole.values()) builder.option(role, role.id());
            roles.add(builder.build());
        }
        return List.copyOf(roles);
    }

    private static BooleanSetting bool(String name, boolean value) {
        return new BooleanSetting.Builder().name("invmanager." + name).defaultValue(value).build();
    }

    private static IntSetting delay(String name, int value) {
        return new IntSetting.Builder()
                .name("invmanager." + name)
                .defaultValue(value)
                .range(0, 1000)
                .build();
    }
}
