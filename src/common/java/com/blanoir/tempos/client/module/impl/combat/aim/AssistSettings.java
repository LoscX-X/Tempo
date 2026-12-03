package com.blanoir.tempos.client.module.impl.combat.aim;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.framework.SettingFactory;

import java.util.function.BooleanSupplier;

/** Settings for the tick-selected, frame-stepped assist modes; legacy keys remain separate. */
final class AssistSettings {
    enum TargetMode { SINGLE, SWITCH }
    enum Sort { DISTANCE, HEALTH, HURT_TIME, AIM_ANGLE }

    final DoubleSetting horizontalSpeed = number("horizontalSpeed", 15, 0, 30);
    final DoubleSetting verticalSpeed = number("verticalSpeed", 0, 0, 30);
    final DoubleSetting rangeMin = number("rangeMin", 1, 0, 10);
    final DoubleSetting rangeMax = number("rangeMax", 4, 0, 10);
    // Store/display full cone angles. The source controller uses half angles internally.
    final DoubleSetting fovMin = number("fovMin", 8, 0, 360);
    final DoubleSetting fovMax = number("fovMax", 120, 0, 360);
    final DoubleSetting predict = number("predict", 0, 0, 100);
    final DoubleSetting randomization = number("randomization", 50, 0, 100);
    final DoubleSetting horizontalCorrection = number("horizontalCorrection", 0, 0, 100);
    final DoubleSetting verticalCorrection = number("verticalCorrection", 100, 0, 100);
    final IntSetting delayMillis = new IntSetting.Builder()
            .name("aimassist.assist.delayMillis").defaultValue(0).range(0, 500).build();
    final BooleanSetting advanced = toggle("advanced", false);
    final BooleanSetting keepMoveDirection = toggle("keepMoveDirection", true);
    final BooleanSetting increasedLockedFov = toggle("increasedLockedFov", false);
    final BooleanSetting mouseMoved = toggle("mouseMoved", false);
    final BooleanSetting sprinting = toggle("sprinting", false);
    final BooleanSetting mousePressed = toggle("mousePressed", false);
    final BooleanSetting disableWhileBreaking = toggle("disableWhileBreaking", false);
    final BooleanSetting holdingWeapon = toggle("holdingWeapon", false);
    final BooleanSetting ignoreInvisibles = toggle("ignoreInvisibles", true);
    final BooleanSetting notBehindBlocks = toggle("notBehindBlocks", true);
    final ModeSetting<TargetMode> targetMode = new ModeSetting.Builder<TargetMode>()
            .name("aimassist.assist.targetMode").defaultValue(TargetMode.SINGLE)
            .option(TargetMode.SINGLE, "single").option(TargetMode.SWITCH, "switch").build();
    final ModeSetting<Sort> sort = new ModeSetting.Builder<Sort>()
            .name("aimassist.assist.sort").defaultValue(Sort.DISTANCE)
            .option(Sort.DISTANCE, "distance").option(Sort.HEALTH, "health")
            .option(Sort.HURT_TIME, "hurt_time").option(Sort.AIM_ANGLE, "aim_angle").build();

    Setting[] settings(BooleanSupplier active, BooleanSupplier silent, Runnable resetTargeting) {
        BooleanSupplier expanded = () -> active.getAsBoolean() && advanced.get();
        BooleanSupplier cameraConditions = () -> expanded.getAsBoolean() && !silent.getAsBoolean();
        return new Setting[] {
            numeric(horizontalSpeed, "horizontal_speed", "Horizontal speed", .1).visibleWhen(active),
            numeric(verticalSpeed, "vertical_speed", "Vertical speed", .1).visibleWhen(active),
            SettingFactory.rangeValue("assist_range", "Range", rangeMin::get, rangeMax::get,
                    0, 10, .1, (client, low, high) -> {
                        rangeMin.set(Math.min(low, high));
                        rangeMax.set(Math.max(low, high));
                        return 1;
                    }).withDefault(1D, 4D).visibleWhen(active),
            SettingFactory.rangeValue("assist_fov", "FOV (full angle)", fovMin::get, fovMax::get,
                    0, 360, 1, (client, low, high) -> {
                        fovMin.set(Math.min(low, high));
                        fovMax.set(Math.max(low, high));
                        return 1;
                    }).withDefault(8D, 120D).visibleWhen(active),
            booleanSetting(advanced, "advanced", "Advanced").visibleWhen(active),
            booleanSetting(keepMoveDirection, "keep_move_direction", "Keep move direction")
                    .visibleWhen(() -> expanded.getAsBoolean() && silent.getAsBoolean()),
            numeric(predict, "predict", "Predict (%)", 1).visibleWhen(expanded),
            numeric(randomization, "randomization", "Randomization (%)", 1).visibleWhen(expanded),
            numeric(horizontalCorrection, "horizontal_correction", "Horizontal hitbox correction (%)", 1)
                    .visibleWhen(expanded),
            numeric(verticalCorrection, "vertical_correction", "Vertical hitbox correction (%)", 1)
                    .visibleWhen(expanded),
            targetMode.describe("target_mode", "Target mode", (client, value) -> {
                if (!targetMode.tryDeserialize(value)) return 0;
                resetTargeting.run();
                return 1;
            }).visibleWhen(expanded),
            sort.describe("sort", "Sort by", (client, value) -> {
                if (!sort.tryDeserialize(value)) return 0;
                resetTargeting.run();
                return 1;
            }).visibleWhen(() -> expanded.getAsBoolean() && targetMode.get() == TargetMode.SWITCH),
            delayMillis.describe("delay", "Delay (ms)", 50, (client, value) -> {
                delayMillis.set((int) Math.round(value / 50D) * 50);
                return 1;
            }).visibleWhen(expanded),
            booleanSetting(increasedLockedFov, "increased_locked_fov", "Increased FOV while locked")
                    .visibleWhen(() -> expanded.getAsBoolean() && targetMode.get() == TargetMode.SINGLE),
            booleanSetting(mouseMoved, "mouse_moved", "Mouse moved").visibleWhen(cameraConditions),
            booleanSetting(sprinting, "sprinting", "Sprinting").visibleWhen(cameraConditions),
            booleanSetting(mousePressed, "mouse_pressed", "Mouse pressed").visibleWhen(expanded),
            booleanSetting(disableWhileBreaking, "disable_while_breaking", "Disable while breaking blocks")
                    .visibleWhen(expanded),
            booleanSetting(holdingWeapon, "holding_weapon", "Holding weapon").visibleWhen(expanded),
            booleanSetting(ignoreInvisibles, "ignore_invisibles", "Ignore invisibles").visibleWhen(expanded),
            booleanSetting(notBehindBlocks, "not_behind_blocks", "Not behind blocks").visibleWhen(expanded)
        };
    }

    double minimumRange() { return Math.min(rangeMin.get(), rangeMax.get()); }
    double maximumRange() { return Math.max(rangeMin.get(), rangeMax.get()); }
    double minimumHalfFov() { return Math.min(fovMin.get(), fovMax.get()) * .5D; }
    double maximumHalfFov() { return Math.max(fovMin.get(), fovMax.get()) * .5D; }
    double delayTicks() { return delayMillis.get() / 50D; }

    private static Setting numeric(DoubleSetting setting, String id, String label, double step) {
        return setting.describe(id, label, step, (client, value) -> {
            setting.set(value);
            return 1;
        });
    }

    private static Setting booleanSetting(BooleanSetting setting, String id, String label) {
        return setting.describe(id, label, (client, value) -> {
            setting.set(value);
            return 1;
        });
    }

    private static DoubleSetting number(String key, double value, double min, double max) {
        return new DoubleSetting.Builder().name("aimassist.assist." + key)
                .defaultValue(value).range(min, max).build();
    }

    private static BooleanSetting toggle(String key, boolean value) {
        return new BooleanSetting.Builder().name("aimassist.assist." + key).defaultValue(value).build();
    }
}
