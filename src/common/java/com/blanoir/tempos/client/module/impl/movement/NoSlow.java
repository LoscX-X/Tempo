package com.blanoir.tempos.client.module.impl.movement;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemUseAnimation;

@ModuleInfo(
        category = ModuleCategory.MOVEMENT,
        description = "Controls the movement multiplier while using an item.")
public final class NoSlow extends ClientFeature {
    public static final NoSlow INSTANCE = new NoSlow();

    private enum Advanced { COLLAPSED, CATEGORIES }

    private final BooleanSetting enabled = bool("noslow.enabled", false);
    private final DoubleSetting multiplier = multiplier("noslow.multiplier");
    private final IntSetting delayTicks = new IntSetting.Builder()
            .name("noslow.delayTicks").defaultValue(0).range(0, 20).build();
    private final ModeSetting<Advanced> advanced = new ModeSetting.Builder<Advanced>()
            .name("noslow.advanced").defaultValue(Advanced.COLLAPSED)
            .option(Advanced.COLLAPSED, "collapsed").option(Advanced.CATEGORIES, "categories").build();
    private final BooleanSetting categoryOverrides = bool("noslow.categoryOverrides", false);
    private final DoubleSetting foodDrink = multiplier("noslow.foodDrink");
    private final DoubleSetting ranged = multiplier("noslow.ranged");
    private final DoubleSetting blocking = multiplier("noslow.blocking");
    private final DoubleSetting other = multiplier("noslow.other");

    private NoSlow() {
        super("noslow", "NoSlow");
    }

    @Override
    public boolean isEnabled() {
        return enabled.get();
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        enabled.set(value);
        return 1;
    }

    /** Called at the native item factor, before sneak scaling and square-input correction. */
    public float itemUseSpeedMultiplier(Minecraft client, Object owner, float original) {
        LocalPlayer player = client == null ? null : client.player;
        if (!enabled.get() || player == null || owner != player || client.level == null
                || !player.isAlive() || player.isSpectator() || player.isPassenger()
                || !player.isUsingItem() || player.getUseItem().isEmpty()
                || player.getTicksUsingItem() < delayTicks.get()) return original;
        if (!categoryOverrides.get()) return (float) multiplier.get();
        ItemUseAnimation animation = player.getUseItem().getUseAnimation();
        return (float) switch (animation) {
            case EAT, DRINK -> foodDrink.get();
            case BOW, CROSSBOW, TRIDENT -> ranged.get();
            case BLOCK -> blocking.get();
            default -> other.get();
        };
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            multiplier.describeStored("multiplier", "Item movement multiplier", .05, (client, value) -> {
                multiplier.set(value);
                return 1;
            }).visibleWhen(() -> !categoryOverrides.get()),
            delayTicks.describeStored("delay_ticks", "Use start delay (ticks)", 1, (client, value) -> {
                delayTicks.set(value);
                return 1;
            }),
            advanced.describeStored("advanced", "Advanced", (client, value) -> {
                advanced.deserialize(value);
                return 1;
            }),
            categoryOverrides.describeStored("category_overrides", "Separate item categories", (client, value) -> {
                categoryOverrides.set(value);
                return 1;
            }).visibleWhen(this::categoriesVisible),
            category(foodDrink, "food_drink", "Food and drink multiplier"),
            category(ranged, "ranged", "Charged ranged multiplier"),
            category(blocking, "blocking", "Blocking multiplier"),
            category(other, "other", "Other use multiplier")
        };
    }

    private Setting category(DoubleSetting setting, String id, String name) {
        return setting.describeStored(id, name, .05, (client, value) -> {
            setting.set(value);
            return 1;
        }).visibleWhen(() -> categoriesVisible() && categoryOverrides.get());
    }

    private boolean categoriesVisible() {
        return advanced.get() == Advanced.CATEGORIES;
    }

    private static BooleanSetting bool(String key, boolean value) {
        return new BooleanSetting.Builder().name(key).defaultValue(value).build();
    }

    private static DoubleSetting multiplier(String key) {
        return new DoubleSetting.Builder().name(key).defaultValue(1).range(0, 1).build();
    }
}
