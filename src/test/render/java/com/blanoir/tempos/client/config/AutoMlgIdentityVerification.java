package com.blanoir.tempos.client.config;

import com.blanoir.tempos.client.manager.placement.PlacementRayPolicy;
import com.blanoir.tempos.client.module.framework.ModuleRegistry;
import com.blanoir.tempos.client.module.impl.player.AutoMLG;
import com.blanoir.tempos.client.module.impl.player.NoFall;
import com.google.gson.JsonObject;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import java.nio.file.Files;
import java.nio.file.Path;

/** Uses production descriptors, profile IO and toggles without starting a game. */
public final class AutoMlgIdentityVerification {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Path home = Path.of(System.getProperty("tempos.home"));
        Files.createDirectories(home);
        Path directory = Files.createTempDirectory(home, "identity-");
        Settings.configure(directory);
        JsonObject legacy = legacyProfile(2);
        ConfigStore.write(directory.resolve("profiles/default.json"), legacy, false);
        ModuleRegistry.installCatalog(
                () -> {
                    ModuleRegistry.add(AutoMLG.INSTANCE.toDescriptor());
                    ModuleRegistry.add(NoFall.INSTANCE.toDescriptor());
                });
        require(ModuleRegistry.modules().size() == 2, "Both features must be registered");
        require(
                ModuleRegistry.modules().stream()
                        .anyMatch(
                                module ->
                                        module.id().equals("automlg")
                                                && module.name().equals("AutoMLG")),
                "AutoMLG must own automlg");
        require(
                ModuleRegistry.modules().stream()
                        .anyMatch(
                                module ->
                                        module.id().equals("nofall")
                                                && module.name().equals("NoFall")),
                "NoFall must own nofall");
        ConfigProfiles.initialize();
        requireLegacyRestored();
        require(
                Settings.getString("keybind.automlg", "").equals("key.keyboard.r")
                        && Settings.getString("keybind.mode.automlg", "").equals("hold")
                        && Settings.getString("keybind.nofall", "").isEmpty(),
                "Legacy binding must follow AutoMLG");
        require(
                Settings.getBoolean("clickgui.hidden.automlg", false)
                        && !Settings.getBoolean("clickgui.hidden.nofall", false),
                "Legacy hidden entry must follow AutoMLG");
        require(
                !new PlacementRayPolicy("automlg").throughEntity()
                        && new PlacementRayPolicy("automlg").throughBlocks(),
                "Placement options must follow AutoMLG");
        require(
                ModuleRegistry.setEnabled("automlg", false).get("ok").getAsBoolean(),
                "Disable AutoMLG");
        require(
                ModuleRegistry.setEnabled("nofall", true).get("ok").getAsBoolean(),
                "Enable NoFall");
        require(
                !AutoMLG.INSTANCE.isEnabled() && NoFall.INSTANCE.isEnabled(),
                "Toggles must be independent");
        JsonObject current = ConfigProfiles.capture();
        Path modern = directory.resolve("modern.json");
        ConfigStore.write(modern, current, false);
        require(
                ConfigStore.read(modern).equals(current),
                "Canonical profile must not be migrated again");
        ConfigProfiles.loadDocument(modern, Settings.file());
        require(
                !AutoMLG.INSTANCE.isEnabled() && NoFall.INSTANCE.isEnabled(),
                "Canonical load must preserve both states");

        Path formatOne = directory.resolve("legacy-format-one.json");
        ConfigStore.write(formatOne, legacyProfile(1), false);
        ConfigProfiles.loadDocument(formatOne, Settings.file());
        requireLegacyRestored();
        JsonObject properties = new JsonObject();
        properties.addProperty("nofall.enabled", "true");
        properties.addProperty("nofall.threshold", "6.5");
        properties.addProperty("keybind.nofall", "key.keyboard.r");
        JsonObject valuesOnly = new JsonObject();
        valuesOnly.addProperty("format", 2);
        valuesOnly.add("values", properties);
        Path rawLegacy = directory.resolve("legacy-values.json");
        ConfigStore.write(rawLegacy, valuesOnly, false);
        properties = ConfigStore.values(ConfigStore.read(rawLegacy));
        require(
                properties.get("automlg.enabled").getAsString().equals("true")
                        && properties.get("automlg.threshold").getAsString().equals("6.5")
                        && !properties.has("nofall.enabled"),
                "Legacy properties must use AutoMLG storage");
        JsonObject canonicalValues = new JsonObject();
        canonicalValues.addProperty("automlg.enabled", false);
        canonicalValues.addProperty("nofall.enabled", true);
        valuesOnly.add("values", canonicalValues);
        ConfigStore.write(rawLegacy, valuesOnly, true);
        require(
                ConfigStore.read(rawLegacy).equals(valuesOnly),
                "Canonical raw flags must stay independent");
        JsonObject packetOnly = legacyProfile(2);
        JsonObject packetValues = new JsonObject();
        packetValues.addProperty("nofall.enabled", true);
        packetValues.addProperty("nofall.fallDistance", 5);
        packetOnly.add("values", packetValues);
        JsonObject packetSettings = new JsonObject();
        packetSettings.addProperty("fall_distance", 5);
        packetOnly
                .getAsJsonObject("modules")
                .getAsJsonObject("nofall")
                .add("settings", packetSettings);
        ConfigStore.write(rawLegacy, packetOnly, true);
        require(
                ConfigStore.read(rawLegacy).equals(packetOnly),
                "Packet NoFall must not become AutoMLG");
        packetOnly.add("values", new JsonObject());
        ConfigStore.write(rawLegacy, packetOnly, true);
        require(
                ConfigStore.read(rawLegacy).equals(packetOnly),
                "Packet NoFall metadata must retain its identity");
        System.out.println(
                "TEMPOS_AUTO_MLG_IDENTITY_VERIFIED distinct-descriptors independent-toggles legacy-json legacy-bindings legacy-values canonical-reload placement-options packet-only");
    }

    private static void requireLegacyRestored() {
        require(
                AutoMLG.INSTANCE.isEnabled() && !NoFall.INSTANCE.isEnabled(),
                "Legacy AutoMLG must not activate NoFall");
        JsonObject captured = ConfigProfiles.capture();
        JsonObject settings =
                captured.getAsJsonObject("modules")
                        .getAsJsonObject("automlg")
                        .getAsJsonObject("settings");
        require(
                settings.get("threshold").getAsDouble() == 6.5
                        && settings.get("predict_ticks").getAsInt() == 4
                        && !settings.get("hide").getAsBoolean(),
                "Legacy AutoMLG parameters and HUD visibility must survive");
    }

    private static JsonObject legacyProfile(int format) {
        JsonObject root = new JsonObject();
        root.addProperty("format", format);
        JsonObject values = new JsonObject();
        values.addProperty("keybind.nofall", "key.keyboard.r");
        values.addProperty("keybind.mode.nofall", "hold");
        if (format == 2) {
            values.addProperty("nofall.enabled", true);
            values.addProperty("nofall.threshold", 6.5);
            values.addProperty("nofall.predictTicks", 4);
            values.addProperty("nofall.throughblocks", true);
            values.addProperty("module.nofall.hide", false);
            values.addProperty("clickgui.hidden.nofall", true);
        }
        root.add(format == 2 ? "values" : "bindings", values);
        JsonObject modules = new JsonObject();
        JsonObject module = new JsonObject();
        module.addProperty("enabled", true);
        JsonObject settings = new JsonObject();
        settings.addProperty("threshold", 6.5);
        settings.addProperty("predict_ticks", 4);
        settings.addProperty("hide", false);
        settings.addProperty("throughblocks", true);
        module.add("settings", settings);
        modules.add("nofall", module);
        root.add("modules", modules);
        return root;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
