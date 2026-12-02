package com.blanoir.tempos.client.module.impl.misc.antibot;

import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Evidence settings are independent of the category used to display them. */
final class AntiBotSettings {
    private enum Category {
        COLLAPSED,
        EVIDENCE,
        SINGLE,
        HISTORY
    }

    private final ModeSetting<Category> category = new ModeSetting.Builder<Category>()
            .name("antibot.advanced").defaultValue(Category.COLLAPSED)
            .option(Category.COLLAPSED, "collapsed")
            .option(Category.EVIDENCE, "evidence")
            .option(Category.SINGLE, "single")
            .option(Category.HISTORY, "history").build();
    private final IntSetting observationTicks = integer("observationTicks", 20, 1, 200);
    private final IntSetting confirmationTicks = integer("confirmationTicks", 3, 1, 20);
    private final IntSetting missingProfileTicks = integer("missingProfileTicks", 40, 1, 400);
    private final IntSetting groundViolationThreshold = integer("groundViolationThreshold", 10, 1, 50);
    private final IntSetting groundDecayTicks = integer("groundDecayTicks", 20, 1, 200);
    private final DoubleSetting pitchTolerance = decimal("pitchTolerance", 360.0F / 256.0F, 0, 10);
    private final BooleanSetting nonFinitePitch = bool("checkNonFinitePitch", true);
    private final BooleanSetting conflictingIdentity = bool("checkConflictingIdentity", true);
    private final BooleanSetting corroboratedPitch = bool("checkCorroboratedPitch", true);

    private final BooleanSetting missingTab = bool("checkMissingTab", false);
    private final BooleanSetting zeroPing = bool("checkZeroPing", false);
    private final BooleanSetting noTeam = bool("checkNoTeam", false);
    private final BooleanSetting invalidName = bool("checkInvalidProfileName", false);

    private final BooleanSetting neverGrounded = bool("checkNeverGrounded", false);
    private final BooleanSetting neverSwung = bool("checkNeverSwung", false);
    private final BooleanSetting neverHeldItem = bool("checkNeverHeldItem", false);
    private final BooleanSetting neverWoreArmor = bool("checkNeverWoreArmor", false);
    private final IntSetting historyObservationTicks = integer("historyObservationTicks", 100, 20, 400);
    private final DoubleSetting checkDistance = decimal("checkDistance", 10, 1, 64);
    private final BooleanSetting limitHistoryDistance = bool("limitHistoryDistance", true);
    private final Runnable invalidate;

    AntiBotSettings(Runnable invalidate) {
        this.invalidate = invalidate;
    }

    record Policy(
            int observationTicks,
            int confirmationTicks,
            int missingProfileTicks,
            int groundViolationThreshold,
            int groundDecayTicks,
            double pitchTolerance,
            boolean nonFinitePitch,
            boolean conflictingIdentity,
            boolean corroboratedPitch,
            boolean missingTab,
            boolean zeroPing,
            boolean noTeam,
            boolean invalidName,
            boolean neverGrounded,
            boolean neverSwung,
            boolean neverHeldItem,
            boolean neverWoreArmor,
            int historyObservationTicks,
            double checkDistance,
            boolean limitHistoryDistance) {}

    Policy policy() {
        return new Policy(
                observationTicks.get(), confirmationTicks.get(), missingProfileTicks.get(),
                groundViolationThreshold.get(), groundDecayTicks.get(), pitchTolerance.get(),
                nonFinitePitch.get(), conflictingIdentity.get(), corroboratedPitch.get(),
                missingTab.get(), zeroPing.get(), noTeam.get(), invalidName.get(),
                neverGrounded.get(), neverSwung.get(), neverHeldItem.get(), neverWoreArmor.get(),
                historyObservationTicks.get(), checkDistance.get(), limitHistoryDistance.get());
    }

    Setting[] append(Setting... base) {
        List<Setting> settings = new ArrayList<>(List.of(base));
        settings.add(category.describe("advanced", "Advanced", (client, value) -> {
            category.deserialize(value);
            return 1;
        }));
        BooleanSupplier evidence = () -> category.get() == Category.EVIDENCE;
        BooleanSupplier single = () -> category.get() == Category.SINGLE;
        BooleanSupplier history = () -> category.get() == Category.HISTORY;

        settings.add(number(observationTicks, "observation_ticks", "Observation grace (ticks)", evidence));
        settings.add(number(confirmationTicks, "confirmation_ticks", "Consecutive evidence (ticks)", evidence));
        settings.add(number(missingProfileTicks, "missing_profile_ticks", "Missing profile (ticks)", evidence));
        settings.add(number(groundViolationThreshold, "ground_violation_threshold",
                "Ground evidence threshold", evidence));
        settings.add(number(groundDecayTicks, "ground_decay_ticks", "Ground evidence decay (ticks)", evidence));
        settings.add(number(pitchTolerance, "pitch_tolerance", "Pitch tolerance (deg)", .01, evidence));
        settings.add(toggle(nonFinitePitch, "check_non_finite_pitch", "Non-finite pitch", evidence));
        settings.add(toggle(conflictingIdentity, "check_conflicting_identity",
                "Missing profile with duplicate name", evidence));
        settings.add(toggle(corroboratedPitch, "check_corroborated_pitch", "Corroborated illegal pitch", evidence));

        settings.add(toggle(missingTab, "check_missing_tab", "Missing tab (can match NPCs)", single));
        settings.add(toggle(zeroPing, "check_zero_ping", "Zero ping (can match LAN players)", single));
        settings.add(toggle(noTeam, "check_no_team", "No team (can match solo players)", single));
        settings.add(toggle(invalidName, "check_invalid_profile_name",
                "Non-standard profile name (can match nicknames)", single));

        settings.add(toggle(neverGrounded, "check_never_grounded",
                "Never grounded (can match airborne players)", history));
        settings.add(toggle(neverSwung, "check_never_swung", "Never swung (can match idle players)", history));
        settings.add(toggle(neverHeldItem, "check_never_held_item",
                "Never held item (can match empty hands)", history));
        settings.add(toggle(neverWoreArmor, "check_never_wore_armor",
                "Never wore armor (can match unarmored players)", history));
        settings.add(number(historyObservationTicks, "history_observation_ticks",
                "Qualified history (ticks)", history));
        settings.add(toggle(limitHistoryDistance, "limit_history_distance",
                "Limit history observation distance", history));
        settings.add(number(checkDistance, "check_distance", "History distance (blocks)", .5, history));
        return settings.toArray(Setting[]::new);
    }

    private Setting toggle(BooleanSetting setting, String id, String label, BooleanSupplier visible) {
        return setting.describe(id, label, (client, value) -> {
            boolean previous = setting.get();
            setting.set(value);
            if (previous != setting.get()) invalidate.run();
            return 1;
        }).visibleWhen(visible);
    }

    private Setting number(IntSetting setting, String id, String label, BooleanSupplier visible) {
        return setting.describe(id, label, 1, (client, value) -> {
            int previous = setting.get();
            setting.set(value);
            if (previous != setting.get()) invalidate.run();
            return 1;
        }).visibleWhen(visible);
    }

    private Setting number(DoubleSetting setting, String id, String label, double step,
            BooleanSupplier visible) {
        return setting.describe(id, label, step, (client, value) -> {
            double previous = setting.get();
            setting.set(value);
            if (Double.compare(previous, setting.get()) != 0) invalidate.run();
            return 1;
        }).visibleWhen(visible);
    }

    private static BooleanSetting bool(String name, boolean fallback) {
        return new BooleanSetting.Builder().name("antibot." + name).defaultValue(fallback).build();
    }

    private static IntSetting integer(String name, int fallback, int min, int max) {
        return new IntSetting.Builder().name("antibot." + name).defaultValue(fallback)
                .range(min, max).build();
    }

    private static DoubleSetting decimal(String name, double fallback, double min, double max) {
        return new DoubleSetting.Builder().name("antibot." + name).defaultValue(fallback)
                .range(min, max).build();
    }
}
