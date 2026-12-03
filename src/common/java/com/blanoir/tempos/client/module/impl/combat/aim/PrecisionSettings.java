package com.blanoir.tempos.client.module.impl.combat.aim;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;

import java.util.function.BooleanSupplier;

/** RavenXD dda29028 AimAssist options and the global options it directly consumes. */
final class PrecisionSettings {
    final DoubleSetting speed = number("speed", 50, 2, 100);
    final DoubleSetting fov = number("fov", 120, 20, 360);
    final DoubleSetting range = number("range", 5, 3, 10);
    final BooleanSetting advanced = toggle("advanced", false);
    final BooleanSetting rotateYaw = toggle("rotateYaw", true);
    final BooleanSetting rotatePitch = toggle("rotatePitch", true);
    final BooleanSetting aimInvisibles = toggle("aimInvisibles", false);
    final BooleanSetting aimMobs = toggle("aimMobs", false);
    final BooleanSetting throughBlocks = toggle("throughBlocks", true);
    final BooleanSetting clickAim = toggle("clickAim", false);
    final BooleanSetting ignoreTeammates = toggle("ignoreTeammates", true);
    final BooleanSetting silent = toggle("silent", false);
    final BooleanSetting stopOnTarget = toggle("stopOnTarget", false);
    final BooleanSetting stopWhenBreaking = toggle("stopWhenBreaking", false);
    final BooleanSetting weaponOnly = toggle("weaponOnly", true);
    final DoubleSetting closestPoint = number("closestPoint", 90, 0, 100);
    final IntSetting yawJitter = new IntSetting.Builder()
            .name("aimassist.precision.yawJitter").defaultValue(3).range(0, 50).build();
    final BooleanSetting keepMoveDirection = toggle("keepMoveDirection", true);
    final BooleanSetting weaponAxe = toggle("weapon.axe", false);
    final BooleanSetting weaponEnchanted = toggle("weapon.enchanted", false);
    final BooleanSetting weaponFist = toggle("weapon.fist", false);
    final BooleanSetting weaponHoe = toggle("weapon.hoe", false);
    final BooleanSetting weaponRod = toggle("weapon.rod", false);
    final BooleanSetting weaponShovel = toggle("weapon.shovel", false);
    final BooleanSetting weaponStick = toggle("weapon.stick", false);

    Setting[] settings(BooleanSupplier visible, Runnable reset) {
        BooleanSupplier expanded = () -> visible.getAsBoolean() && advanced.get();
        return new Setting[] {
            numberSetting(speed, "precision_speed", "Speed", 2).visibleWhen(visible),
            numberSetting(fov, "precision_fov", "FOV (full angle)", 5).visibleWhen(visible),
            numberSetting(range, "precision_range", "Range", .1).visibleWhen(visible),
            toggleSetting(advanced, "precision_advanced", "Advanced").visibleWhen(visible),
            toggleSetting(rotateYaw, "precision_rotate_yaw", "Rotate yaw").visibleWhen(expanded),
            toggleSetting(rotatePitch, "precision_rotate_pitch", "Rotate pitch").visibleWhen(expanded),
            toggleSetting(aimInvisibles, "precision_aim_invisibles", "Aim invisibles").visibleWhen(expanded),
            toggleSetting(aimMobs, "precision_aim_mobs", "Aim mobs").visibleWhen(expanded),
            toggleSetting(throughBlocks, "precision_through_blocks", "Aim through blocks").visibleWhen(expanded),
            toggleSetting(clickAim, "precision_click_aim", "Click aim").visibleWhen(expanded),
            toggleSetting(ignoreTeammates, "precision_ignore_teammates", "Ignore teammates").visibleWhen(expanded),
            silent.describe("precision_silent", "Silent aim", (client, value) -> {
                boolean changed = silent.get() != value;
                silent.set(value);
                if (changed) reset.run();
                return 1;
            }).visibleWhen(expanded),
            toggleSetting(stopOnTarget, "precision_stop_on_target", "Stop on target").visibleWhen(expanded),
            toggleSetting(stopWhenBreaking, "precision_stop_when_breaking", "Stop when breaking").visibleWhen(expanded),
            toggleSetting(weaponOnly, "precision_weapon_only", "Weapon only").visibleWhen(expanded),
            numberSetting(closestPoint, "precision_closest_point", "Closest point (%)", 2).visibleWhen(expanded),
            yawJitter.describe("precision_yaw_jitter", "Yaw jitter (sensitivity steps)", 1, (client, value) -> {
                yawJitter.set((int) Math.round(value));
                return 1;
            }).visibleWhen(expanded),
            toggleSetting(keepMoveDirection, "precision_keep_move_direction", "Keep move direction").visibleWhen(expanded),
            toggleSetting(weaponAxe, "precision_weapon_axe", "Weapon: axe").visibleWhen(expanded),
            toggleSetting(weaponEnchanted, "precision_weapon_enchanted", "Weapon: enchanted").visibleWhen(expanded),
            toggleSetting(weaponFist, "precision_weapon_fist", "Weapon: fist").visibleWhen(expanded),
            toggleSetting(weaponHoe, "precision_weapon_hoe", "Weapon: hoe").visibleWhen(expanded),
            toggleSetting(weaponRod, "precision_weapon_rod", "Weapon: fishing rod").visibleWhen(expanded),
            toggleSetting(weaponShovel, "precision_weapon_shovel", "Weapon: shovel").visibleWhen(expanded),
            toggleSetting(weaponStick, "precision_weapon_stick", "Weapon: stick").visibleWhen(expanded)
        };
    }

    private static Setting numberSetting(DoubleSetting setting, String id, String label, double step) {
        return setting.describe(id, label, step, (client, value) -> {
            setting.set(value);
            return 1;
        });
    }

    private static Setting toggleSetting(BooleanSetting setting, String id, String label) {
        return setting.describe(id, label, (client, value) -> {
            setting.set(value);
            return 1;
        });
    }

    private static DoubleSetting number(String suffix, double value, double min, double max) {
        return new DoubleSetting.Builder().name("aimassist.precision." + suffix)
                .defaultValue(value).range(min, max).build();
    }

    private static BooleanSetting toggle(String suffix, boolean value) {
        return new BooleanSetting.Builder().name("aimassist.precision." + suffix).defaultValue(value).build();
    }
}
