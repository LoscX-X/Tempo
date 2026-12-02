package com.blanoir.tempos.client.module.impl.combat.silentaura;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.module.framework.ModuleModel;
import com.google.gson.JsonPrimitive;

import java.util.List;
import java.util.Locale;

/** Optional trajectory settings; the Advanced selector is presentation state only. */
final class AdvancedAimSettings {
    enum Trajectory { PREDICT, ADAPTIVE, CURVE }

    private enum Category { COLLAPSED, PREDICTION, POINT, MOTION, NOISE, CORRECTION, CURVE }

    private static final ModeSetting<Trajectory> TRAJECTORY =
            new ModeSetting.Builder<Trajectory>()
                    .name("silentaura.trajectory")
                    .defaultValue(Trajectory.PREDICT)
                    .option(Trajectory.PREDICT, "predict")
                    .option(Trajectory.ADAPTIVE, "adaptive")
                    .option(Trajectory.CURVE, "curve")
                    .build();
    private static final ModeSetting<Category> ADVANCED =
            new ModeSetting.Builder<Category>()
                    .name("silentaura.advanced")
                    .defaultValue(Category.COLLAPSED)
                    .option(Category.COLLAPSED, "collapsed")
                    .option(Category.PREDICTION, "prediction")
                    .option(Category.POINT, "point")
                    .option(Category.MOTION, "motion")
                    .option(Category.NOISE, "noise")
                    .option(Category.CORRECTION, "correction")
                    .option(Category.CURVE, "curve")
                    .build();

    private static final DoubleSetting REACTION_MIN = decimal("prediction.reactionMin", .5D, 0D, 8D);
    private static final DoubleSetting REACTION_MAX = decimal("prediction.reactionMax", 1.5D, 0D, 8D);
    private static final IntSetting HISTORY = integer("prediction.historyTicks", 5, 1, 20);
    private static final DoubleSetting LOOKAHEAD = decimal("prediction.lookaheadTicks", 0D, 0D, 3D);
    private static final DoubleSetting ERROR_THRESHOLD = decimal("prediction.errorThreshold", .25D, .01D, 2D);
    private static final DoubleSetting ERROR_FALLBACK = decimal("prediction.errorFallback", .35D, 0D, 1D);
    private static final DoubleSetting TARGET_RESPONSE = decimal("prediction.targetResponse", 1D, 0D, 3D);
    private static final DoubleSetting SELF_RESPONSE = decimal("prediction.selfResponse", 1D, 0D, 3D);
    private static final BooleanSetting SELF_INPUT = bool("prediction.selfInput", false);
    private static final DoubleSetting SELF_INPUT_TICKS = decimal("prediction.selfInputTicks", 1D, 0D, 2D);
    private static final DoubleSetting SELF_INPUT_WEIGHT = decimal("prediction.selfInputWeight", .5D, 0D, 1D);

    private static final DoubleSetting ANCHOR_YAW = decimal("point.anchorYaw", 1D, 0D, 3D);
    private static final DoubleSetting CENTER_YAW = decimal("point.centerYaw", .25D, 0D, 3D);
    private static final DoubleSetting NEAREST_YAW = decimal("point.nearestYaw", .15D, 0D, 3D);
    private static final DoubleSetting RAY_YAW = decimal("point.rayYaw", .5D, 0D, 3D);
    private static final DoubleSetting PREDICTED_YAW = decimal("point.predictedYaw", 1D, 0D, 3D);
    private static final DoubleSetting ANCHOR_PITCH = decimal("point.anchorPitch", 1D, 0D, 3D);
    private static final DoubleSetting CENTER_PITCH = decimal("point.centerPitch", .25D, 0D, 3D);
    private static final DoubleSetting NEAREST_PITCH = decimal("point.nearestPitch", 0D, 0D, 3D);
    private static final DoubleSetting RAY_PITCH = decimal("point.rayPitch", .5D, 0D, 3D);
    private static final DoubleSetting PREDICTED_PITCH = decimal("point.predictedPitch", .5D, 0D, 3D);
    private static final BooleanSetting ANGULAR_MIX = bool("point.angularMix", false);

    private static final DoubleSetting YAW_SPEED = decimal("motion.yawSpeedScale", 1D, .1D, 2D);
    private static final DoubleSetting PITCH_SPEED = decimal("motion.pitchSpeedScale", 1D, .1D, 2D);
    private static final DoubleSetting YAW_ACCELERATION = decimal("motion.yawAcceleration", 3600D, 50D, 12000D);
    private static final DoubleSetting PITCH_ACCELERATION = decimal("motion.pitchAcceleration", 2600D, 50D, 12000D);
    private static final DoubleSetting LARGE_ANGLE = decimal("motion.largeAngle", 30D, 1D, 180D);
    private static final DoubleSetting START_BOOST = decimal("motion.startBoost", 1.15D, 1D, 2D);
    private static final DoubleSetting APPROACH_BRAKING = decimal("motion.approachBraking", .65D, 0D, 1D);
    private static final DoubleSetting AXIS_COORDINATION = decimal("motion.axisCoordination", 0D, 0D, 1D);
    private static final DoubleSetting REVERSE_BRAKING = decimal("motion.reverseBrakingScale", 1D, .25D, 4D);
    private static final IntSetting INTEGRATION_STEPS = integer("motion.integrationSteps", 1, 1, 4);

    private static final DoubleSetting SINE_BLEND = decimal("noise.sineBlend", .25D, 0D, 1D);
    private static final DoubleSetting NOISE_PERIOD = decimal("noise.periodTicks", 20D, 2D, 120D);
    private static final DoubleSetting NOISE_RESPONSE = decimal("noise.responseTicks", 2D, .1D, 10D);
    private static final DoubleSetting NOISE_YAW_SCALE = decimal("noise.yawScale", 1D, 0D, 2D);
    private static final DoubleSetting NOISE_PITCH_SCALE = decimal("noise.pitchScale", 1D, 0D, 2D);
    private static final BooleanSetting BALANCE_PITCH = bool("noise.balancePitch", false);
    private static final DoubleSetting NEAR_TARGET_FADE = decimal("noise.nearTargetFade", 0D, 0D, 1D);
    private static final DoubleSetting NEAR_TARGET_DEGREES = decimal("noise.nearTargetDegrees", 2D, .1D, 10D);

    private static final DoubleSetting OVERSHOOT = decimal("correction.overshoot", 0D, 0D, 1D);
    private static final DoubleSetting OVERSHOOT_LIMIT = decimal("correction.overshootDegrees", 2D, 0D, 8D);
    private static final DoubleSetting CORRECTION_RATE = decimal("correction.rate", 1D, .1D, 3D);
    private static final DoubleSetting PAUSE_CHANCE = decimal("correction.pauseChance", 0D, 0D, 1D);
    private static final IntSetting PAUSE_TICKS = integer("correction.pauseTicks", 1, 0, 5);
    private static final DoubleSetting EXTRA_SMOOTHING = decimal("correction.smoothingTicks", 0D, 0D, 4D);

    private static final DoubleSetting CURVE_DURATION = decimal("curve.durationTicks", 3D, .5D, 10D);
    private static final DoubleSetting CURVE_REBUILD = decimal("curve.rebuildDegrees", 6D, .1D, 30D);
    private static final DoubleSetting CURVE_BEND = decimal("curve.bend", .2D, -1D, 1D);
    private static final DoubleSetting CURVE_BRAKING = decimal("curve.braking", .8D, 0D, 1D);
    private static final DoubleSetting CURVE_REACTION = decimal("curve.reactionTicks", 1D, 0D, 5D);
    private static final DoubleSetting CURVE_LOOKAHEAD = decimal("curve.lookaheadTicks", .5D, 0D, 3D);

    private AdvancedAimSettings() {}

    /** FullLock does not activate the saved optional trajectory in its calculation. */
    static Trajectory trajectory() {
        return SilentAuraConfig.fullLockMode() ? Trajectory.PREDICT : TRAJECTORY.get();
    }

    static String effectiveTrajectoryId() {
        return switch (trajectory()) {
            case PREDICT -> "predict";
            case ADAPTIVE -> "adaptive";
            case CURVE -> "curve";
        };
    }

    static Parameters parameters() {
        return new Parameters(
                trajectory(),
                new Prediction(
                        Math.min(REACTION_MIN.get(), REACTION_MAX.get()),
                        Math.max(REACTION_MIN.get(), REACTION_MAX.get()),
                        HISTORY.get(), LOOKAHEAD.get(), ERROR_THRESHOLD.get(), ERROR_FALLBACK.get(),
                        TARGET_RESPONSE.get(), SELF_RESPONSE.get(), SELF_INPUT.get(),
                        SELF_INPUT_TICKS.get(), SELF_INPUT_WEIGHT.get()),
                new Points(
                        ANCHOR_YAW.get(), CENTER_YAW.get(), NEAREST_YAW.get(), RAY_YAW.get(), PREDICTED_YAW.get(),
                        ANCHOR_PITCH.get(), CENTER_PITCH.get(), NEAREST_PITCH.get(), RAY_PITCH.get(), PREDICTED_PITCH.get(),
                        ANGULAR_MIX.get()),
                new Motion(
                        YAW_SPEED.get(), PITCH_SPEED.get(), YAW_ACCELERATION.get(), PITCH_ACCELERATION.get(),
                        LARGE_ANGLE.get(), START_BOOST.get(), APPROACH_BRAKING.get(),
                        AXIS_COORDINATION.get(), REVERSE_BRAKING.get(), INTEGRATION_STEPS.get()),
                new Noise(SINE_BLEND.get(), NOISE_PERIOD.get(), NOISE_RESPONSE.get(),
                        NOISE_YAW_SCALE.get(), NOISE_PITCH_SCALE.get(), BALANCE_PITCH.get(),
                        NEAR_TARGET_FADE.get(), NEAR_TARGET_DEGREES.get()),
                new Correction(OVERSHOOT.get(), OVERSHOOT_LIMIT.get(), CORRECTION_RATE.get(), PAUSE_CHANCE.get(), PAUSE_TICKS.get(), EXTRA_SMOOTHING.get()),
                new Curve(CURVE_DURATION.get(), CURVE_REBUILD.get(), CURVE_BEND.get(), CURVE_BRAKING.get(), CURVE_REACTION.get(), CURVE_LOOKAHEAD.get()));
    }

    static ModuleModel.Setting[] settings() {
        return new ModuleModel.Setting[] {
            ADVANCED.describe("advanced", "Advanced", (client, value) -> ADVANCED.tryDeserialize(value) ? 1 : 0)
                    .visibleWhen(() -> !SilentAuraConfig.fullLockMode()),
            TRAJECTORY.describe("trajectory", "Aim trajectory", (client, value) -> {
                Trajectory previous = TRAJECTORY.get();
                if (!TRAJECTORY.tryDeserialize(value)) return 0;
                if (previous != TRAJECTORY.get() && !SilentAuraConfig.fullLockMode()) {
                    SilentAuraRuntime.resetTargeting();
                }
                return 1;
            }).visibleWhen(() -> !SilentAuraConfig.fullLockMode()
                    && ADVANCED.get() != Category.COLLAPSED),
            REACTION_MIN.describeRange("advanced_reaction", "Lead horizon refresh ticks", REACTION_MAX, .05, (client, value) -> {
                try {
                    NumberRange range = NumberRange.parse(value);
                    double previousMin = REACTION_MIN.get();
                    double previousMax = REACTION_MAX.get();
                    REACTION_MIN.set(range.min());
                    REACTION_MAX.set(range.max());
                    if (previousMin != REACTION_MIN.get() || previousMax != REACTION_MAX.get()) resetActiveStrategy();
                    return 1;
                } catch (IllegalArgumentException failure) {
                    return 0;
                }
            }).visibleWhen(() -> visible(Category.PREDICTION)),
            number(HISTORY, "advanced_history", "Error history ticks", Category.PREDICTION),
            number(LOOKAHEAD, "advanced_lookahead", "Extra lead ticks", .05, Category.PREDICTION),
            number(ERROR_THRESHOLD, "advanced_error_threshold", "Prediction error (blocks)", .01, Category.PREDICTION),
            number(ERROR_FALLBACK, "advanced_error_fallback", "Lead retained after error", .01, Category.PREDICTION),
            number(TARGET_RESPONSE, "advanced_target_response", "Target response time scale", .05, Category.PREDICTION),
            number(SELF_RESPONSE, "advanced_self_response", "Self response time scale", .05, Category.PREDICTION),
            SELF_INPUT.describe("advanced_self_input", "Known self input", (client, value) -> {
                boolean changed = SELF_INPUT.get() != value;
                SELF_INPUT.set(value);
                if (changed) resetActiveStrategy();
                return 1;
            })
                    .visibleWhen(() -> visible(Category.PREDICTION)),
            number(SELF_INPUT_TICKS, "advanced_self_input_ticks", "Self input window ticks", .05, Category.PREDICTION),
            number(SELF_INPUT_WEIGHT, "advanced_self_input_weight", "Self input weight", .05, Category.PREDICTION),
            toggle(ANGULAR_MIX, "advanced_angular_mix", "Mix candidates in angle space", Category.POINT),
            contribution("advanced_horizontal_contribution", "Configured horizontal % (read-only; retention/fallback can override)", false),
            contribution("advanced_height_contribution", "Configured height % (read-only; retention/fallback can override)", true),
            number(ANCHOR_YAW, "advanced_anchor_yaw", "Anchor horizontal weight", .05, Category.POINT),
            number(CENTER_YAW, "advanced_center_yaw", "Center horizontal weight", .05, Category.POINT),
            number(NEAREST_YAW, "advanced_nearest_yaw", "Nearest horizontal weight", .05, Category.POINT),
            number(RAY_YAW, "advanced_ray_yaw", "Current ray horizontal weight", .05, Category.POINT),
            number(PREDICTED_YAW, "advanced_predicted_yaw", "Predicted horizontal weight", .05, Category.POINT),
            number(ANCHOR_PITCH, "advanced_anchor_pitch", "Anchor height weight", .05, Category.POINT),
            number(CENTER_PITCH, "advanced_center_pitch", "Center height weight", .05, Category.POINT),
            number(NEAREST_PITCH, "advanced_nearest_pitch", "Nearest height weight", .05, Category.POINT),
            number(RAY_PITCH, "advanced_ray_pitch", "Current ray height weight", .05, Category.POINT),
            number(PREDICTED_PITCH, "advanced_predicted_pitch", "Predicted height weight", .05, Category.POINT),
            number(YAW_SPEED, "advanced_yaw_speed", "Yaw speed scale", .05, Category.MOTION),
            number(PITCH_SPEED, "advanced_pitch_speed", "Pitch speed scale", .05, Category.MOTION),
            number(YAW_ACCELERATION, "advanced_yaw_acceleration", "Yaw base acceleration (deg/s2)", 50, Category.MOTION),
            number(PITCH_ACCELERATION, "advanced_pitch_acceleration", "Pitch base acceleration (deg/s2)", 50, Category.MOTION),
            number(LARGE_ANGLE, "advanced_large_angle", "Large turn degrees", 1, Category.MOTION),
            number(START_BOOST, "advanced_start_boost", "Large turn start scale", .05, Category.MOTION),
            number(APPROACH_BRAKING, "advanced_approach_braking", "Approach braking", .05, Category.MOTION),
            number(AXIS_COORDINATION, "advanced_axis_coordination", "Axis arrival coordination", .05, Category.MOTION),
            number(REVERSE_BRAKING, "advanced_reverse_braking", "Reverse braking scale", .05, Category.MOTION),
            number(INTEGRATION_STEPS, "advanced_integration_steps", "Integration substeps per frame", Category.MOTION),
            number(SINE_BLEND, "advanced_sine_blend", "Sine noise blend", .05, Category.NOISE),
            number(NOISE_PERIOD, "advanced_noise_period", "Noise period ticks", 1, Category.NOISE),
            number(NOISE_RESPONSE, "advanced_noise_response", "Noise response ticks", .05, Category.NOISE),
            number(NOISE_YAW_SCALE, "advanced_noise_yaw_scale", "Yaw noise scale", .05, Category.NOISE),
            toggle(BALANCE_PITCH, "advanced_balance_pitch", "Allow Balance pitch noise", Category.NOISE)
                    .visibleWhen(() -> visible(Category.NOISE) && SilentAuraConfig.balanceMode()),
            number(NOISE_PITCH_SCALE, "advanced_noise_pitch_scale", "Pitch noise scale", .05, Category.NOISE)
                    .visibleWhen(() -> visible(Category.NOISE) && (!SilentAuraConfig.balanceMode() || BALANCE_PITCH.get())),
            number(NEAR_TARGET_FADE, "advanced_near_target_fade", "Near-target noise fade", .05, Category.NOISE),
            number(NEAR_TARGET_DEGREES, "advanced_near_target_degrees", "Noise fade radius degrees", .1, Category.NOISE)
                    .visibleWhen(() -> visible(Category.NOISE) && NEAR_TARGET_FADE.get() > 0.0D),
            number(OVERSHOOT, "advanced_overshoot", "Overshoot strength", .05, Category.CORRECTION),
            number(OVERSHOOT_LIMIT, "advanced_overshoot_limit", "Overshoot limit degrees", .1, Category.CORRECTION),
            number(CORRECTION_RATE, "advanced_correction_rate", "Correction response scale", .05, Category.CORRECTION),
            number(PAUSE_CHANCE, "advanced_pause_chance", "Pause chance per tick", .01, Category.CORRECTION),
            number(PAUSE_TICKS, "advanced_pause_ticks", "Pause duration ticks", Category.CORRECTION),
            number(EXTRA_SMOOTHING, "advanced_extra_smoothing", "Extra smoothing ticks", .05, Category.CORRECTION),
            number(CURVE_DURATION, "advanced_curve_duration", "Curve base duration ticks", .05, Category.CURVE),
            number(CURVE_REBUILD, "advanced_curve_rebuild", "Curve rebuild degrees", .1, Category.CURVE),
            number(CURVE_BEND, "advanced_curve_bend", "Curve bend", .05, Category.CURVE),
            number(CURVE_BRAKING, "advanced_curve_braking", "Curve braking", .05, Category.CURVE),
            number(CURVE_REACTION, "advanced_curve_reaction", "Curve rebuild reaction ticks", .05, Category.CURVE),
            number(CURVE_LOOKAHEAD, "advanced_curve_lookahead", "Curve angular lead ticks", .05, Category.CURVE)
        };
    }

    private static boolean visible(Category category) {
        return !SilentAuraConfig.fullLockMode()
                && trajectory() != Trajectory.PREDICT
                && ADVANCED.get() == category
                && (category != Category.CURVE || trajectory() == Trajectory.CURVE);
    }

    private static ModuleModel.Setting number(DoubleSetting setting, String id, String label, double step, Category category) {
        return setting.describe(id, label, step, (client, value) -> {
            double previous = setting.get();
            setting.set(value);
            if (previous != setting.get()) resetActiveStrategy();
            return 1;
        })
                .visibleWhen(() -> visible(category));
    }

    private static ModuleModel.Setting number(IntSetting setting, String id, String label, Category category) {
        return setting.describe(id, label, 1, (client, value) -> {
            int previous = setting.get();
            setting.set(value);
            if (previous != setting.get()) resetActiveStrategy();
            return 1;
        })
                .visibleWhen(() -> visible(category));
    }

    private static ModuleModel.Setting toggle(BooleanSetting setting, String id, String label, Category category) {
        return setting.describe(id, label, (client, value) -> {
            boolean changed = setting.get() != value;
            setting.set(value);
            if (changed) resetActiveStrategy();
            return 1;
        }).visibleWhen(() -> visible(category));
    }

    private static ModuleModel.Setting contribution(String id, String label, boolean height) {
        // Info is a string-only display descriptor. Imported snapshot text is
        // accepted but ignored; no Settings key or editable value is registered.
        return new ModuleModel.Setting(id, label, "info", () -> new JsonPrimitive(contributionText(height)),
                null, null, null, List.of(), (client, value) -> {})
                .withDefault("")
                .visibleWhen(() -> visible(Category.POINT))
                .enabledWhen(() -> false);
    }

    private static String contributionText(boolean height) {
        double anchor = height ? ANCHOR_PITCH.get() : ANCHOR_YAW.get();
        double center = height ? CENTER_PITCH.get() : CENTER_YAW.get();
        double nearest = height ? NEAREST_PITCH.get() : NEAREST_YAW.get();
        double ray = height ? RAY_PITCH.get() : RAY_YAW.get();
        double predicted = height ? PREDICTED_PITCH.get() : PREDICTED_YAW.get();
        double total = anchor + center + nearest + ray + predicted;
        if (total == 0.0D) return "Anchor 100% fallback (all configured weights are zero)";
        return String.format(Locale.ROOT,
                "Anchor %.1f%%; Center %.1f%%; Nearest %.1f%%; Ray %.1f%%; Predicted %.1f%%",
                anchor / total * 100.0D, center / total * 100.0D, nearest / total * 100.0D,
                ray / total * 100.0D, predicted / total * 100.0D);
    }

    private static void resetActiveStrategy() {
        if (trajectory() != Trajectory.PREDICT) SilentAuraRuntime.resetTargeting();
    }

    private static DoubleSetting decimal(String suffix, double value, double min, double max) {
        return new DoubleSetting.Builder().name("silentaura.advanced." + suffix).defaultValue(value).range(min, max).build();
    }

    private static IntSetting integer(String suffix, int value, int min, int max) {
        return new IntSetting.Builder().name("silentaura.advanced." + suffix).defaultValue(value).range(min, max).build();
    }

    private static BooleanSetting bool(String suffix, boolean value) {
        return new BooleanSetting.Builder().name("silentaura.advanced." + suffix).defaultValue(value).build();
    }

    record Parameters(Trajectory trajectory, Prediction prediction, Points points, Motion motion, Noise noise, Correction correction, Curve curve) {}
    record Prediction(double reactionMin, double reactionMax, int historyTicks, double lookaheadTicks, double errorThreshold, double errorFallback, double targetResponse, double selfResponse, boolean selfInput, double selfInputTicks, double selfInputWeight) {}
    record Points(double anchorYaw, double centerYaw, double nearestYaw, double rayYaw, double predictedYaw, double anchorPitch, double centerPitch, double nearestPitch, double rayPitch, double predictedPitch, boolean angularMix) {}
    record Motion(double yawSpeedScale, double pitchSpeedScale, double yawAcceleration, double pitchAcceleration, double largeAngle, double startBoost, double approachBraking, double axisCoordination, double reverseBrakingScale, int integrationSteps) {}
    record Noise(double sineBlend, double periodTicks, double responseTicks, double yawScale, double pitchScale, boolean balancePitch, double nearTargetFade, double nearTargetDegrees) {}
    record Correction(double overshoot, double overshootDegrees, double rate, double pauseChance, int pauseTicks, double smoothingTicks) {}
    record Curve(double durationTicks, double rebuildDegrees, double bend, double braking, double reactionTicks, double lookaheadTicks) {}
}
