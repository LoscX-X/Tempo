package com.blanoir.tempos.client.module.impl.combat.velocity;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Optional Velocity-local policies. The category is presentation only. */
public final class VelocityAdvancedSettings {
    private enum Category { COLLAPSED, CONDITIONS, SCALING, ENVIRONMENT, TIMING, RESPONSE, JUMP, REDUCE }
    public enum State { ANY, GROUND, AIR }
    public enum Zero { RETAIN, STOP }
    public enum ExplosionBasis { FINAL, IMPULSE }
    public enum ResponseMode { NONE, REVERSE, REDIRECT, PUSH }
    public enum PushProfile { UNIFORM, STEPS }
    public enum JumpSchedule { CHANCE, INTERVAL, BOTH }

    public record Conditions(State state, boolean pauseBackward, boolean ignoreFire,
            boolean pauseUsingItem) {
        public boolean allows(boolean grounded, boolean backward, boolean burning, boolean usingItem) {
            return (state == State.ANY || grounded == (state == State.GROUND))
                    && !(pauseBackward && backward) && !(ignoreFire && burning)
                    && !(pauseUsingItem && usingItem);
        }
    }

    public record Scaling(boolean splitAir, double airHorizontal, double airVertical,
            double airExplosionHorizontal, double airExplosionVertical,
            Zero zeroHorizontal, Zero zeroVertical, ExplosionBasis explosionBasis) {}

    public record Timing(int entityInterval, int explosionInterval, double explosionChance) {}

    public record Environment(boolean water, double waterHorizontal, double waterVertical,
            boolean climbing, double climbingHorizontal, double climbingVertical,
            boolean overhead, double overheadHorizontal, double overheadVertical) {}

    public record Response(ResponseMode mode, int hurtMin, int hurtMax, double chance,
            double reverseStrength, double redirectGroundSpeed, double redirectAirSpeed,
            boolean redirectRequireInput, double pushAmount, PushProfile pushProfile,
            List<Double> pushSteps) {
        public Response withMode(ResponseMode selected) {
            return selected == mode ? this : new Response(selected, hurtMin, hurtMax, chance,
                    reverseStrength, redirectGroundSpeed, redirectAirSpeed, redirectRequireInput,
                    pushAmount, pushProfile, pushSteps);
        }

        public double pushAt(int hurtTime) {
            return pushProfile == PushProfile.STEPS && hurtTime >= 1 && hurtTime <= 10
                    ? pushSteps.get(hurtTime - 1) : pushAmount;
        }
    }

    public record JumpPolicy(JumpSchedule schedule, int hitInterval, int cooldownTicks,
            int hurtThreshold, int damageWindowTicks, boolean requireSprint,
            boolean ignoreSpeed, boolean ignoreJumpBoost, boolean fallCheck,
            double fallLimit, int fallHistory) {}

    public record ReducePolicy(boolean automaticAttack, int maxAttacks, int windowTicks) {}

    public record Configuration(Conditions conditions, Scaling scaling, Environment environment, Timing timing,
            Response response, JumpPolicy jump, ReducePolicy reduce) {}

    private final ModeSetting<Category> category = new ModeSetting.Builder<Category>()
            .name("velocity.advanced").defaultValue(Category.COLLAPSED)
            .option(Category.COLLAPSED, "collapsed").option(Category.CONDITIONS, "conditions")
            .option(Category.SCALING, "scaling").option(Category.TIMING, "timing")
            .option(Category.ENVIRONMENT, "environment")
            .option(Category.RESPONSE, "response").option(Category.JUMP, "jump")
            .option(Category.REDUCE, "reduce").build();
    private final ModeSetting<State> state = new ModeSetting.Builder<State>()
            .name("velocity.state").defaultValue(State.ANY).option(State.ANY, "any")
            .option(State.GROUND, "ground").option(State.AIR, "air").build();
    private final BooleanSetting pauseBackward = bool("velocity.pauseBackward", false);
    private final BooleanSetting ignoreFire = bool("velocity.ignoreFire", false);
    private final BooleanSetting pauseUsingItem = bool("velocity.pauseUsingItem", false);
    private final BooleanSetting splitAir = bool("velocity.splitAir", false);
    private final DoubleSetting airHorizontal = ratio("velocity.airHorizontal", 0);
    private final DoubleSetting airVertical = ratio("velocity.airVertical", 100);
    private final DoubleSetting airExplosionHorizontal = ratio("velocity.airExplosionHorizontal", 100);
    private final DoubleSetting airExplosionVertical = ratio("velocity.airExplosionVertical", 100);
    private final ModeSetting<Zero> zeroHorizontal = zero("velocity.zeroHorizontal");
    private final ModeSetting<Zero> zeroVertical = zero("velocity.zeroVertical");
    private final ModeSetting<ExplosionBasis> explosionBasis = new ModeSetting.Builder<ExplosionBasis>()
            .name("velocity.explosionBasis").defaultValue(ExplosionBasis.FINAL)
            .option(ExplosionBasis.FINAL, "final").option(ExplosionBasis.IMPULSE, "impulse").build();
    private final IntSetting entityInterval = integer("velocity.entityInterval", 1, 1, 10);
    private final IntSetting explosionInterval = integer("velocity.explosionInterval", 1, 1, 10);
    private final DoubleSetting explosionChance = decimal("velocity.explosionChance", 100, 0, 100);
    private final BooleanSetting water = bool("velocity.waterOverride", false);
    private final DoubleSetting waterHorizontal = ratio("velocity.waterHorizontal", 0);
    private final DoubleSetting waterVertical = ratio("velocity.waterVertical", 100);
    private final BooleanSetting climbing = bool("velocity.climbingOverride", false);
    private final DoubleSetting climbingHorizontal = ratio("velocity.climbingHorizontal", 0);
    private final DoubleSetting climbingVertical = ratio("velocity.climbingVertical", 100);
    private final BooleanSetting overhead = bool("velocity.overheadOverride", false);
    private final DoubleSetting overheadHorizontal = ratio("velocity.overheadHorizontal", 0);
    private final DoubleSetting overheadVertical = ratio("velocity.overheadVertical", 100);
    private final ModeSetting<ResponseMode> responseMode = new ModeSetting.Builder<ResponseMode>()
            .name("velocity.response").defaultValue(ResponseMode.NONE)
            .option(ResponseMode.NONE, "none").option(ResponseMode.REVERSE, "reverse")
            .option(ResponseMode.REDIRECT, "redirect").option(ResponseMode.PUSH, "push").build();
    private final IntSetting responseHurtMin = integer("velocity.responseHurtMin", 2, 1, 10);
    private final IntSetting responseHurtMax = integer("velocity.responseHurtMax", 9, 1, 10);
    private final DoubleSetting responseChance = decimal("velocity.responseChance", 100, 0, 100);
    private final DoubleSetting reverseStrength = decimal("velocity.reverseStrength", 100, 0, 100);
    private final DoubleSetting redirectGroundSpeed = decimal("velocity.redirectGroundSpeed", .2, 0, 1);
    private final DoubleSetting redirectAirSpeed = decimal("velocity.redirectAirSpeed", .2, 0, 1);
    private final BooleanSetting redirectRequireInput = bool("velocity.redirectRequireInput", true);
    private final DoubleSetting pushAmount = decimal("velocity.pushAmount", .011, 0, .2);
    private final ModeSetting<PushProfile> pushProfile = new ModeSetting.Builder<PushProfile>()
            .name("velocity.pushProfile").defaultValue(PushProfile.UNIFORM)
            .option(PushProfile.UNIFORM, "uniform").option(PushProfile.STEPS, "steps").build();
    private final List<DoubleSetting> pushSteps = new ArrayList<>();
    private final ModeSetting<JumpSchedule> jumpSchedule = new ModeSetting.Builder<JumpSchedule>()
            .name("velocity.jumpSchedule").defaultValue(JumpSchedule.CHANCE)
            .option(JumpSchedule.CHANCE, "chance").option(JumpSchedule.INTERVAL, "interval")
            .option(JumpSchedule.BOTH, "both").build();
    private final IntSetting jumpHitInterval = integer("velocity.jumpHitInterval", 1, 1, 10);
    private final IntSetting jumpCooldownTicks = integer("velocity.jumpCooldownTicks", 2, 0, 20);
    private final IntSetting jumpHurtThreshold = integer("velocity.jumpHurtThreshold", 8, 1, 10);
    private final IntSetting jumpDamageWindowTicks = integer("velocity.jumpDamageWindowTicks", 2, 1, 5);
    private final BooleanSetting jumpRequireSprint = bool("velocity.jumpRequireSprint", true);
    private final BooleanSetting jumpIgnoreSpeed = bool("velocity.jumpIgnoreSpeed", false);
    private final BooleanSetting jumpIgnoreJumpBoost = bool("velocity.jumpIgnoreJumpBoost", false);
    private final BooleanSetting jumpFallCheck = bool("velocity.jumpFallCheck", false);
    private final DoubleSetting jumpFallLimit = decimal("velocity.jumpFallLimit", 3, .5, 10);
    private final IntSetting jumpFallHistory = integer("velocity.jumpFallHistory", 2, 1, 5);
    private final BooleanSetting reduceAutoAttack = bool("velocity.reduceAutoAttack", true);
    private final IntSetting reduceMaxAttacks = integer("velocity.reduceMaxAttacks", 1, 1, 3);
    private final IntSetting reduceWindowTicks = integer("velocity.reduceWindowTicks", 10, 1, 20);

    public VelocityAdvancedSettings() {
        for (int hurt = 1; hurt <= 10; hurt++) {
            pushSteps.add(decimal("velocity.pushHurt" + hurt, .011, 0, .2));
        }
    }

    public Configuration configuration() {
        return new Configuration(
                new Conditions(state.get(), pauseBackward.get(), ignoreFire.get(), pauseUsingItem.get()),
                new Scaling(splitAir.get(), airHorizontal.get(), airVertical.get(),
                        airExplosionHorizontal.get(), airExplosionVertical.get(),
                        zeroHorizontal.get(), zeroVertical.get(), explosionBasis.get()),
                new Environment(water.get(), waterHorizontal.get(), waterVertical.get(),
                        climbing.get(), climbingHorizontal.get(), climbingVertical.get(),
                        overhead.get(), overheadHorizontal.get(), overheadVertical.get()),
                new Timing(entityInterval.get(), explosionInterval.get(), explosionChance.get()),
                new Response(responseMode.get(), Math.min(responseHurtMin.get(), responseHurtMax.get()),
                        Math.max(responseHurtMin.get(), responseHurtMax.get()), responseChance.get(),
                        reverseStrength.get(), redirectGroundSpeed.get(), redirectAirSpeed.get(),
                        redirectRequireInput.get(), pushAmount.get(), pushProfile.get(),
                        pushSteps.stream().map(DoubleSetting::get).toList()),
                new JumpPolicy(jumpSchedule.get(), jumpHitInterval.get(), jumpCooldownTicks.get(),
                        jumpHurtThreshold.get(), jumpDamageWindowTicks.get(), jumpRequireSprint.get(),
                        jumpIgnoreSpeed.get(), jumpIgnoreJumpBoost.get(), jumpFallCheck.get(),
                        jumpFallLimit.get(), jumpFallHistory.get()),
                new ReducePolicy(reduceAutoAttack.get(), reduceMaxAttacks.get(), reduceWindowTicks.get()));
    }

    public Setting[] append(BooleanSupplier normal, BooleanSupplier jump,
            BooleanSupplier reduce, Supplier<ResponseMode> effectiveResponse, Consumer<Minecraft> changed,
            Setting mode, Setting... existing) {
        BooleanSupplier conditions = () -> (normal.getAsBoolean() || effectiveResponse.get() != ResponseMode.NONE)
                && category.get() == Category.CONDITIONS;
        BooleanSupplier scaling = () -> normal.getAsBoolean() && category.get() == Category.SCALING;
        BooleanSupplier timing = () -> normal.getAsBoolean() && category.get() == Category.TIMING;
        BooleanSupplier environment = () -> normal.getAsBoolean() && category.get() == Category.ENVIRONMENT;
        BooleanSupplier response = () -> normal.getAsBoolean() && category.get() == Category.RESPONSE;
        BooleanSupplier activeResponse = () -> category.get() == Category.RESPONSE
                && effectiveResponse.get() != ResponseMode.NONE;
        BooleanSupplier primaryResponse = () -> (!normal.getAsBoolean() && effectiveResponse.get() != ResponseMode.NONE)
                || activeResponse.getAsBoolean();
        BooleanSupplier reverse = () -> primaryResponse.getAsBoolean()
                && effectiveResponse.get() == ResponseMode.REVERSE;
        BooleanSupplier redirect = () -> primaryResponse.getAsBoolean()
                && effectiveResponse.get() == ResponseMode.REDIRECT;
        BooleanSupplier push = () -> primaryResponse.getAsBoolean()
                && effectiveResponse.get() == ResponseMode.PUSH;
        BooleanSupplier jumpVisible = () -> jump.getAsBoolean() && category.get() == Category.JUMP;
        List<Setting> settings = new ArrayList<>();
        settings.add(mode);
        settings.add(number(reverseStrength, "reverse_strength", "Reverse strength %", 1, reverse, changed));
        settings.add(number(redirectGroundSpeed, "redirect_ground_speed", "Redirect ground speed (blocks/tick)", .01, redirect, changed));
        settings.add(number(redirectAirSpeed, "redirect_air_speed", "Redirect air speed (blocks/tick)", .01, redirect, changed));
        settings.add(toggle(redirectRequireInput, "redirect_require_input", "Redirect requires input", redirect, changed));
        settings.add(choice(pushProfile, "push_profile", "Push profile (step values in Advanced)", push, changed));
        settings.add(number(pushAmount, "push_amount", "Push velocity step (blocks/tick)", .001,
                () -> push.getAsBoolean() && pushProfile.get() == PushProfile.UNIFORM, changed));
        settings.add(toggle(reduceAutoAttack, "reduce_auto_attack", "Reduce automatic attack", reduce, changed));
        settings.add(integer(reduceMaxAttacks, "reduce_max_attacks", "Reduce max slowdowns per window", reduce, changed));
        settings.addAll(List.of(existing));
        settings.add(category.describeStored("advanced", "Advanced", (client, value) -> {
            category.deserialize(value);
            return 1;
        }));
        settings.add(choice(state, "state", "Apply on", conditions, changed));
        settings.add(toggle(pauseBackward, "pause_backward", "Pause while moving backward", conditions, changed));
        settings.add(toggle(ignoreFire, "ignore_fire", "Ignore while burning", conditions, changed));
        settings.add(toggle(pauseUsingItem, "pause_using_item", "Pause while using an item",
                () -> normal.getAsBoolean() && conditions.getAsBoolean(), changed));
        settings.add(toggle(splitAir, "split_air", "Separate air scaling", scaling, changed));
        BooleanSupplier air = () -> scaling.getAsBoolean() && splitAir.get();
        settings.add(number(airHorizontal, "air_horizontal", "Air horizontal %", 1, air, changed));
        settings.add(number(airVertical, "air_vertical", "Air vertical %", 1, air, changed));
        settings.add(number(airExplosionHorizontal, "air_explosion_horizontal", "Air explosion horizontal %", 1, air, changed));
        settings.add(number(airExplosionVertical, "air_explosion_vertical", "Air explosion vertical %", 1, air, changed));
        settings.add(choice(zeroHorizontal, "zero_horizontal", "Horizontal at zero", scaling, changed));
        settings.add(choice(zeroVertical, "zero_vertical", "Vertical at zero", scaling, changed));
        settings.add(choice(explosionBasis, "explosion_basis", "Explosion scaling basis", scaling, changed));
        settings.add(toggle(water, "water_override", "Water scaling", environment, changed));
        BooleanSupplier inWater = () -> environment.getAsBoolean() && water.get();
        settings.add(number(waterHorizontal, "water_horizontal", "Water horizontal %", 1, inWater, changed));
        settings.add(number(waterVertical, "water_vertical", "Water vertical %", 1, inWater, changed));
        settings.add(toggle(climbing, "climbing_override", "Climbing scaling", environment, changed));
        BooleanSupplier onClimbable = () -> environment.getAsBoolean() && climbing.get();
        settings.add(number(climbingHorizontal, "climbing_horizontal", "Climbing horizontal %", 1, onClimbable, changed));
        settings.add(number(climbingVertical, "climbing_vertical", "Climbing vertical %", 1, onClimbable, changed));
        settings.add(toggle(overhead, "overhead_override", "Overhead collision scaling", environment, changed));
        BooleanSupplier underCollision = () -> environment.getAsBoolean() && overhead.get();
        settings.add(number(overheadHorizontal, "overhead_horizontal", "Overhead horizontal %", 1, underCollision, changed));
        settings.add(number(overheadVertical, "overhead_vertical", "Overhead vertical %", 1, underCollision, changed));
        settings.add(integer(entityInterval, "entity_interval", "Motion event interval", timing, changed));
        settings.add(integer(explosionInterval, "explosion_interval", "Impulse event interval", timing, changed));
        settings.add(number(explosionChance, "explosion_chance", "Impulse chance %", 1, timing, changed));
        settings.add(choice(responseMode, "response", "Motion response", response, changed));
        settings.add(responseHurtMin.describeStoredRange("response_hurt", "Response hurt window",
                responseHurtMax, 1, (client, low, high) -> {
                    responseHurtMin.set(Math.min(low, high));
                    responseHurtMax.set(Math.max(low, high));
                    changed.accept(client);
                    return 1;
                }).visibleWhen(activeResponse));
        settings.add(number(responseChance, "response_chance", "Response chance % (independent)", 1, activeResponse, changed));
        for (int index = 0; index < pushSteps.size(); index++) {
            int hurt = index + 1;
            settings.add(number(pushSteps.get(index), "push_hurt_" + hurt,
                    "Push at hurt " + hurt + " (blocks/tick)", .001,
                    () -> activeResponse.getAsBoolean() && effectiveResponse.get() == ResponseMode.PUSH
                            && pushProfile.get() == PushProfile.STEPS, changed));
        }
        settings.add(choice(jumpSchedule, "jump_schedule", "Jump opportunity schedule", jumpVisible, changed));
        settings.add(integer(jumpHitInterval, "jump_hit_interval", "Jump hit interval",
                () -> jumpVisible.getAsBoolean() && jumpSchedule.get() != JumpSchedule.CHANCE, changed));
        settings.add(integer(jumpCooldownTicks, "jump_cooldown_ticks", "Jump cooldown (ticks)", jumpVisible, changed));
        settings.add(integer(jumpHurtThreshold, "jump_hurt_threshold", "Jump hurt threshold", jumpVisible, changed));
        settings.add(integer(jumpDamageWindowTicks, "jump_damage_window_ticks", "Damage window (ticks)", jumpVisible, changed));
        settings.add(toggle(jumpRequireSprint, "jump_require_sprint", "Jump requires sprint", jumpVisible, changed));
        settings.add(toggle(jumpIgnoreSpeed, "jump_ignore_speed", "Pause jump with Speed", jumpVisible, changed));
        settings.add(toggle(jumpIgnoreJumpBoost, "jump_ignore_jump_boost", "Pause jump with Jump Boost", jumpVisible, changed));
        settings.add(toggle(jumpFallCheck, "jump_fall_check", "Check recent fall distance", jumpVisible, changed));
        BooleanSupplier fall = () -> jumpVisible.getAsBoolean() && jumpFallCheck.get();
        settings.add(number(jumpFallLimit, "jump_fall_limit", "Fall distance limit (blocks)", .1, fall, changed));
        settings.add(integer(jumpFallHistory, "jump_fall_history", "Fall history (ticks)", fall, changed));
        settings.add(integer(reduceWindowTicks, "reduce_window_ticks", "Reduce window (ticks)",
                () -> reduce.getAsBoolean() && category.get() == Category.REDUCE, changed));
        return settings.toArray(Setting[]::new);
    }

    private static Setting toggle(BooleanSetting setting, String id, String label,
            BooleanSupplier visible, Consumer<Minecraft> changed) {
        return setting.describeStored(id, label, (client, value) -> {
            setting.set(value);
            changed.accept(client);
            return 1;
        }).visibleWhen(visible);
    }

    private static Setting number(DoubleSetting setting, String id, String label, double step,
            BooleanSupplier visible, Consumer<Minecraft> changed) {
        return setting.describeStored(id, label, step, (client, value) -> {
            setting.set(value);
            changed.accept(client);
            return 1;
        }).visibleWhen(visible);
    }

    private static Setting integer(IntSetting setting, String id, String label,
            BooleanSupplier visible, Consumer<Minecraft> changed) {
        return setting.describeStored(id, label, 1, (client, value) -> {
            setting.set(value);
            changed.accept(client);
            return 1;
        }).visibleWhen(visible);
    }

    private static <T> Setting choice(ModeSetting<T> setting, String id, String label,
            BooleanSupplier visible, Consumer<Minecraft> changed) {
        return setting.describeStored(id, label, (client, value) -> {
            setting.deserialize(value);
            changed.accept(client);
            return 1;
        }).visibleWhen(visible);
    }

    private static BooleanSetting bool(String key, boolean value) {
        return new BooleanSetting.Builder().name(key).defaultValue(value).build();
    }

    private static IntSetting integer(String key, int value, int min, int max) {
        return new IntSetting.Builder().name(key).defaultValue(value).range(min, max).build();
    }

    private static DoubleSetting decimal(String key, double value, double min, double max) {
        return new DoubleSetting.Builder().name(key).defaultValue(value).range(min, max).build();
    }

    private static DoubleSetting ratio(String key, double value) {
        return decimal(key, value, -100, 100);
    }

    private static ModeSetting<Zero> zero(String key) {
        return new ModeSetting.Builder<Zero>().name(key).defaultValue(Zero.RETAIN)
                .option(Zero.RETAIN, "retain").option(Zero.STOP, "stop").build();
    }
}
