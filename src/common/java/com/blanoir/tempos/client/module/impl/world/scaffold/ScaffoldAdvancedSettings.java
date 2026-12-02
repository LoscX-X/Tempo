package com.blanoir.tempos.client.module.impl.world.scaffold;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.framework.SettingFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Scaffold-local optional policies; the category selector changes presentation only. */
final class ScaffoldAdvancedSettings {
    private enum Category {
        COLLAPSED,
        POINT,
        MOTION,
        RESCUE,
        CURVE
    }

    private static final ModeSetting<Category> CATEGORY =
            new ModeSetting.Builder<Category>()
                    .name("scaffold.advanced")
                    .defaultValue(Category.COLLAPSED)
                    .option(Category.COLLAPSED, "collapsed")
                    .option(Category.POINT, "point")
                    .option(Category.MOTION, "motion")
                    .option(Category.RESCUE, "rescue")
                    .option(Category.CURVE, "curve")
                    .build();
    private static final BooleanSetting CUSTOM_POINTS = bool("scaffold.customPoints", false);
    private static final ModeSetting<ScaffoldFacePoints.Selection> POINT_SELECTION =
            selection("scaffold.pointSelection");
    private static final DoubleSetting CONTINUITY = decimal("scaffold.pointContinuity", 2, 0, 10);
    private static final DoubleSetting YAW_WEIGHT = decimal("scaffold.pointYawWeight", 1, 0, 3);
    private static final DoubleSetting PITCH_WEIGHT = decimal("scaffold.pointPitchWeight", 1, 0, 3);

    private static final BooleanSetting CUSTOM_LIMITS = bool("scaffold.customCorrectionLimits", false);
    private static final DoubleSetting MAX_YAW = decimal("scaffold.maxYawCorrection", 180, 0, 180);
    private static final DoubleSetting MAX_PITCH = decimal("scaffold.maxPitchCorrection", 180, 0, 180);
    private static final IntSetting TELLY_AIM_LOSS_HOLD_TICKS =
            new IntSetting.Builder().name("scaffold.tellyAimLossHoldTicks")
                    .defaultValue(1).range(0, 3).build();

    private static final BooleanSetting CUSTOM_RESCUE = bool("scaffold.customRescueAim", false);
    private static final ModeSetting<ScaffoldFacePoints.Selection> RESCUE_SELECTION =
            selection("scaffold.rescuePointSelection");
    private static final DoubleSetting RESCUE_CONTINUITY =
            decimal("scaffold.rescuePointContinuity", 2, 0, 10);
    private static final DoubleSetting RESCUE_YAW_WEIGHT =
            decimal("scaffold.rescuePointYawWeight", 1, 0, 3);
    private static final DoubleSetting RESCUE_PITCH_WEIGHT =
            decimal("scaffold.rescuePointPitchWeight", 1, 0, 3);
    private static final DoubleSetting RESCUE_MAX_YAW =
            decimal("scaffold.rescueMaxYawCorrection", 180, 0, 180);
    private static final DoubleSetting RESCUE_MAX_PITCH =
            decimal("scaffold.rescueMaxPitchCorrection", 180, 0, 180);

    private static final BooleanSetting CURVE = bool("scaffold.curve", false);
    private static final IntSetting CURVE_TICKS =
            new IntSetting.Builder().name("scaffold.curveTicks").defaultValue(4).range(1, 8).build();
    private static final DoubleSetting CURVE_BEND = decimal("scaffold.curveBend", .2, -1, 1);
    private static final DoubleSetting CURVE_BRAKING = decimal("scaffold.curveBraking", .75, 0, 1);
    private static final DoubleSetting CURVE_REBUILD = decimal("scaffold.curveRebuildAngle", 8, .5, 90);

    record AimPolicy(ScaffoldFacePoints.Preference points, double continuity) {}

    record Configuration(boolean customPoints, boolean customLimits, boolean customRescue,
            AimPolicy normal, AimPolicy rescue, int tellyAimLossHoldTicks, boolean curve,
            ScaffoldAimMotion.CurveProfile curveProfile) {}

    private ScaffoldAdvancedSettings() {}

    static Configuration configuration() {
        boolean points = CUSTOM_POINTS.get();
        boolean limits = CUSTOM_LIMITS.get();
        boolean rescue = CUSTOM_RESCUE.get();
        return new Configuration(
                points,
                limits,
                rescue,
                new AimPolicy(
                        new ScaffoldFacePoints.Preference(
                                points ? POINT_SELECTION.get() : ScaffoldFacePoints.Selection.DEFAULT,
                                points ? YAW_WEIGHT.get() : 1,
                                points ? PITCH_WEIGHT.get() : 1,
                                limits ? MAX_YAW.get() : 180,
                                limits ? MAX_PITCH.get() : 180),
                        points ? CONTINUITY.get() : 2),
                new AimPolicy(
                        rescue
                                ? new ScaffoldFacePoints.Preference(
                                        RESCUE_SELECTION.get(), RESCUE_YAW_WEIGHT.get(),
                                        RESCUE_PITCH_WEIGHT.get(), RESCUE_MAX_YAW.get(),
                                        RESCUE_MAX_PITCH.get())
                                : ScaffoldFacePoints.Preference.DEFAULT,
                        rescue ? RESCUE_CONTINUITY.get() : 2),
                TELLY_AIM_LOSS_HOLD_TICKS.get(),
                CURVE.get(),
                new ScaffoldAimMotion.CurveProfile(
                        CURVE_TICKS.get(), CURVE_BEND.get(), CURVE_BRAKING.get(), CURVE_REBUILD.get()));
    }

    static boolean pointVisible() {
        return ScaffoldManager.tellySelected() && CATEGORY.get() == Category.POINT;
    }

    static boolean motionVisible() {
        return ScaffoldManager.standardBridgeSelected() && CATEGORY.get() == Category.MOTION;
    }

    private static boolean rescueVisible() {
        return ScaffoldManager.tellySelected() && CATEGORY.get() == Category.RESCUE;
    }

    private static boolean curveVisible() {
        return ScaffoldManager.plannedTellySelected() && CATEGORY.get() == Category.CURVE;
    }

    static Setting[] append(Setting... settings) {
        List<Setting> result = new ArrayList<>(List.of(settings));
        result.add(CATEGORY.describeStored("advanced", "Advanced", (client, value) -> {
            CATEGORY.deserialize(value);
            return 1;
        }).visibleWhen(ScaffoldManager::tellySelected));
        result.add(toggle(CUSTOM_POINTS, "custom_points", "Custom face preferences",
                () -> pointVisible() && ScaffoldManager.standardBridgeSelected()));
        BooleanSupplier customPoints = () -> pointVisible() && CUSTOM_POINTS.get()
                && ScaffoldManager.standardBridgeSelected();
        result.add(POINT_SELECTION.describeStored("point_selection", "Face preference", (client, value) -> {
            POINT_SELECTION.deserialize(value);
            ScaffoldManager.aimConfigurationChanged();
            return 1;
        }).visibleWhen(customPoints));
        result.add(number(CONTINUITY, "point_continuity", "Support continuity (deg)", .25, customPoints));
        result.add(number(YAW_WEIGHT, "point_yaw_weight", "Yaw angle weight", .1, customPoints));
        result.add(number(PITCH_WEIGHT, "point_pitch_weight", "Pitch angle weight", .1, customPoints));
        // These are the existing controls and stored keys, moved into the relevant category.
        result.add(SettingFactory.number("point_jitter_strength", "Point jitter strength",
                "scaffold.pointJitterStrength", .38, 0, 1, .01, Scaffold::setPointJitterStrength)
                .visibleWhen(ScaffoldAdvancedSettings::pointVisible));
        result.add(SettingFactory.number("point_jitter_speed", "Point jitter speed",
                "scaffold.pointJitterSpeed", .85, .1, 3, .05, Scaffold::setPointJitterSpeed)
                .visibleWhen(ScaffoldAdvancedSettings::pointVisible));

        result.add(toggle(CUSTOM_LIMITS, "custom_correction_limits", "Limit candidate correction",
                ScaffoldAdvancedSettings::motionVisible));
        BooleanSupplier customLimits = () -> motionVisible() && CUSTOM_LIMITS.get();
        result.add(number(MAX_YAW, "max_yaw_correction", "Candidate yaw limit (deg)", 1, customLimits));
        result.add(number(MAX_PITCH, "max_pitch_correction", "Candidate pitch limit (deg)", 1, customLimits));
        result.add(TELLY_AIM_LOSS_HOLD_TICKS.describeStored(
                "telly_aim_loss_hold_ticks", "Aim loss hold (ticks)", 1, (client, value) -> {
                    TELLY_AIM_LOSS_HOLD_TICKS.set(value);
                    ScaffoldManager.aimConfigurationChanged();
                    return 1;
                }).visibleWhen(() -> motionVisible() && ScaffoldManager.returningTellySelected()));
        BooleanSupplier plannedMotion = () -> motionVisible() && ScaffoldManager.plannedTellySelected();
        result.add(SettingFactory.number("yaw_acceleration", "Yaw accel (deg/tick^2)",
                "scaffold.yawAcceleration", 40, 2, 180, 1, Scaffold::setYawAcceleration)
                .visibleWhen(plannedMotion));
        result.add(SettingFactory.number("pitch_acceleration", "Pitch accel (deg/tick^2)",
                "scaffold.pitchAcceleration", 20, 2, 180, .5, Scaffold::setPitchAcceleration)
                .visibleWhen(plannedMotion));
        result.add(SettingFactory.number("acceleration_variation", "Accel variation (%)",
                "scaffold.accelerationVariation", 15, 0, 50, 1, Scaffold::setAccelerationVariation)
                .visibleWhen(plannedMotion));
        result.add(SettingFactory.number("acceleration_response", "Accel response",
                "scaffold.accelerationResponse", .3, .05, 1, .05, Scaffold::setAccelerationResponse)
                .visibleWhen(plannedMotion));

        result.add(toggle(CUSTOM_RESCUE, "custom_rescue_aim", "Independent rescue aim",
                ScaffoldAdvancedSettings::rescueVisible));
        BooleanSupplier customRescue = () -> rescueVisible() && CUSTOM_RESCUE.get();
        result.add(RESCUE_SELECTION.describeStored("rescue_point_selection", "Rescue face preference", (client, value) -> {
            RESCUE_SELECTION.deserialize(value);
            ScaffoldManager.aimConfigurationChanged();
            return 1;
        }).visibleWhen(customRescue));
        result.add(number(RESCUE_CONTINUITY, "rescue_point_continuity", "Rescue support continuity (deg)", .25, customRescue));
        result.add(number(RESCUE_YAW_WEIGHT, "rescue_point_yaw_weight", "Rescue yaw angle weight", .1, customRescue));
        result.add(number(RESCUE_PITCH_WEIGHT, "rescue_point_pitch_weight", "Rescue pitch angle weight", .1, customRescue));
        result.add(number(RESCUE_MAX_YAW, "rescue_max_yaw_correction", "Rescue candidate yaw limit (deg)", 1, customRescue));
        result.add(number(RESCUE_MAX_PITCH, "rescue_max_pitch_correction", "Rescue candidate pitch limit (deg)", 1, customRescue));

        result.add(toggle(CURVE, "curve", "Curve path", ScaffoldAdvancedSettings::curveVisible));
        BooleanSupplier customCurve = () -> curveVisible() && CURVE.get();
        result.add(CURVE_TICKS.describeStored("curve_ticks", "Curve duration (ticks)", 1, (client, value) -> {
            CURVE_TICKS.set(value);
            ScaffoldManager.aimConfigurationChanged();
            return 1;
        }).visibleWhen(customCurve));
        result.add(number(CURVE_BEND, "curve_bend", "Curve bend", .05, customCurve));
        result.add(number(CURVE_BRAKING, "curve_braking", "Curve braking", .05, customCurve));
        result.add(number(CURVE_REBUILD, "curve_rebuild_angle", "Curve rebuild angle (deg)", .5, customCurve));
        return result.toArray(Setting[]::new);
    }

    private static Setting toggle(BooleanSetting setting, String id, String label, BooleanSupplier visible) {
        return setting.describeStored(id, label, (client, value) -> {
            setting.set(value);
            ScaffoldManager.aimConfigurationChanged();
            return 1;
        }).visibleWhen(visible);
    }

    private static Setting number(DoubleSetting setting, String id, String label, double step,
            BooleanSupplier visible) {
        return setting.describeStored(id, label, step, (client, value) -> {
            setting.set(value);
            ScaffoldManager.aimConfigurationChanged();
            return 1;
        }).visibleWhen(visible);
    }

    private static ModeSetting<ScaffoldFacePoints.Selection> selection(String key) {
        return new ModeSetting.Builder<ScaffoldFacePoints.Selection>()
                .name(key)
                .defaultValue(ScaffoldFacePoints.Selection.DEFAULT)
                .option(ScaffoldFacePoints.Selection.DEFAULT, "default")
                .option(ScaffoldFacePoints.Selection.NEAREST_PITCH, "nearest_pitch")
                .option(ScaffoldFacePoints.Selection.MID, "mid")
                .build();
    }

    private static BooleanSetting bool(String key, boolean value) {
        return new BooleanSetting.Builder().name(key).defaultValue(value).build();
    }

    private static DoubleSetting decimal(String key, double value, double min, double max) {
        return new DoubleSetting.Builder().name(key).defaultValue(value).range(min, max).build();
    }
}
