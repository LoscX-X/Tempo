package com.blanoir.tempos.client.module.impl.combat;

import static com.blanoir.tempos.client.module.framework.SettingFactory.number;

import com.blanoir.tempos.client.config.Settings;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.event.EventBus;
import com.blanoir.tempos.client.event.EventPriority;
import com.blanoir.tempos.client.event.movement.MovementInputUpdatedEvent;
import com.blanoir.tempos.client.event.network.PacketReceiveEvent;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.combat.velocity.JumpReset;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.Configuration;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.ExplosionBasis;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.JumpSchedule;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.Response;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.ResponseMode;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAdvancedSettings.Zero;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityAttackReduce;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityMotionResponse;
import com.blanoir.tempos.client.module.impl.combat.velocity.VelocityPacketListener;
import com.blanoir.tempos.client.utils.math.PercentAccumulator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/** Knockback scaling, jump reset, and damage-paired horizontal motion responses. */
@ModuleInfo(
        category = ModuleCategory.COMBAT,
        description = "Adjusts knockback with scaling, jump reset, reverse, redirect, or attack reduction.")
public final class Velocity extends ClientFeature {
    private static final String MODE_KEY = "velocity.mode";
    public static final Velocity INSTANCE = new Velocity();

    public enum Mode {
        NORMAL,
        JUMP_RESET,
        REVERSE,
        REDIRECT,
        REDUCE
    }

    private final ModeSetting<Mode> mode =
            new ModeSetting.Builder<Mode>()
                    .name(MODE_KEY)
                    .defaultValue(Mode.JUMP_RESET)
                    .option(Mode.NORMAL, "normal")
                    .option(Mode.JUMP_RESET, "jumpreset")
                    .option(Mode.REVERSE, "reverse")
                    .option(Mode.REDIRECT, "redirect")
                    .option(Mode.REDUCE, "reduce")
                    .build();
    private final DoubleSetting chance = percent("velocity.chance", 100.0D);
    private final DoubleSetting horizontal = ratio("velocity.horizontal", 0.0D);
    private final DoubleSetting vertical = ratio("velocity.vertical", 100.0D);
    private final DoubleSetting explosionHorizontal =
            ratio("velocity.explosionHorizontal", 100.0D);
    private final DoubleSetting explosionVertical = ratio("velocity.explosionVertical", 100.0D);
    private final BooleanSetting fakeCheck =
            new BooleanSetting.Builder().name("velocity.fakeCheck").defaultValue(true).build();
    private final BooleanSetting otherAttacks =
            new BooleanSetting.Builder().name("velocity.otherAttacks").defaultValue(false).build();
    private final JumpReset jumpReset = sub(new JumpReset(this));
    private final VelocityAdvancedSettings advanced = new VelocityAdvancedSettings();
    private final VelocityMotionResponse motionResponse = new VelocityMotionResponse();
    private final VelocityAttackReduce attackReduce = new VelocityAttackReduce();
    private volatile PlayerSnapshot playerSnapshot = PlayerSnapshot.EMPTY;
    private boolean initialized;
    private boolean allowNext = true;
    private boolean pendingDamageKnown;
    private boolean pendingDamageAllowed;
    private final PercentAccumulator chanceSampler = new PercentAccumulator();
    private PercentAccumulator explosionChanceSampler = new PercentAccumulator();
    private int entityEvents;
    private int explosionEvents;
    private long configurationRevision = Long.MIN_VALUE;
    private long configurationGeneration;
    private long responseGeneration = Long.MIN_VALUE;
    private RuntimeConfiguration configuration;

    private Velocity() {
        super("jumpreset", "Velocity");
    }

    public void registerJumpResetEvents() {
        jumpReset.registerEvents();
    }

    public void bindJumpResetAssist(BooleanSupplier active) {
        jumpReset.bindAssist(active);
    }

    public void registerJumpResetPacketListeners() {
        jumpReset.initPacketListeners();
    }

    public void initPacketListeners() {
        EventBus.PACKET_RECEIVE_BUNDLE.register(
                "Velocity.bundleExpansion",
                event -> {
                    if (isEnabled() && normalMode()) event.requestExpansion();
                });
        VelocityPacketListener.init();
    }

    @Override
    public synchronized void registerEvents() {
        if (this.initialized) return;
        this.initialized = true;
        String storedMode = Settings.getString(MODE_KEY, "jumpreset").trim();
        if (storedMode.equalsIgnoreCase("vanilla")) this.mode.set(Mode.NORMAL);
        else if (storedMode.equalsIgnoreCase("jump") || storedMode.equalsIgnoreCase("grim2371")) {
            this.mode.set(Mode.JUMP_RESET);
        }
        jumpReset.bindModeCheck(this::jumpResetMode);
        EventBus.TICK.register("Velocity.tick", event -> {
            Minecraft client = event.client();
            RuntimeConfiguration policy = snapshot(client);
            synchronizeResponse();
            if (policy.enabled() && policy.response().mode() != ResponseMode.NONE) {
                motionResponse.tick(client, policy.response(), policy.advanced().conditions());
            } else motionResponse.clearWindow();
            if (policy.enabled() && policy.mode() == Mode.REDUCE) {
                attackReduce.tick(client, policy.advanced().reduce());
            } else attackReduce.clearWindow();
        });
        EventBus.PACKET_RECEIVE_APPLY.register("Velocity.responsePair", this::applied);
        EventBus.MOVEMENT_INPUT_UPDATED.register(
                "Velocity.response", EventPriority.LOWEST, this::input);
        EventBus.CLIENT_CONTEXT_CHANGED.register("Velocity.context", event -> {
            synchronized (this) {
                playerSnapshot = PlayerSnapshot.EMPTY;
                resetNormalState();
            }
            motionResponse.reset();
            attackReduce.reset();
            jumpReset.invalidate(Minecraft.getInstance());
        });
    }

    @Override
    public synchronized boolean isEnabled() {
        return configuration().enabled();
    }

    @Override
    public int setEnabled(Minecraft client, boolean enabled) {
        jumpReset.setActive(client, enabled);
        configurationChanged(client);
        return 1;
    }

    @Override
    public String statusTag() {
        return switch (configuration().mode()) {
            case NORMAL -> "Normal";
            case JUMP_RESET -> "JumpReset";
            case REVERSE -> "Reverse";
            case REDIRECT -> "Redirect";
            case REDUCE -> "Reduce";
        };
    }

    public int setMode(Minecraft client, String value) {
        // Preserve configurations exported before the ordinary mode was named Normal.
        String stored = value == null ? "" : value.trim();
        this.mode.deserialize(stored.equalsIgnoreCase("vanilla") ? "normal"
                : stored.equalsIgnoreCase("jump") || stored.equalsIgnoreCase("grim2371")
                        ? "jumpreset" : value);
        configurationChanged(client);
        return 1;
    }

    public boolean normalMode() {
        return configuration().mode() == Mode.NORMAL;
    }

    public boolean jumpResetMode() {
        return configuration().mode() == Mode.JUMP_RESET;
    }

    private boolean reduceMode() {
        return configuration().mode() == Mode.REDUCE;
    }

    public int setChance(Minecraft ignoredClient, double value) {
        this.chance.set(value);
        configurationChanged(ignoredClient);
        return 1;
    }

    public int setHorizontal(Minecraft ignoredClient, double value) {
        this.horizontal.set(value);
        configurationChanged(ignoredClient);
        return 1;
    }

    public int setVertical(Minecraft ignoredClient, double value) {
        this.vertical.set(value);
        configurationChanged(ignoredClient);
        return 1;
    }

    public int setExplosionHorizontal(Minecraft ignoredClient, double value) {
        this.explosionHorizontal.set(value);
        configurationChanged(ignoredClient);
        return 1;
    }

    public int setExplosionVertical(Minecraft ignoredClient, double value) {
        this.explosionVertical.set(value);
        configurationChanged(ignoredClient);
        return 1;
    }

    public int setFakeCheck(Minecraft ignoredClient, boolean value) {
        this.fakeCheck.set(value);
        configurationChanged(ignoredClient);
        return 1;
    }

    public boolean fakeCheckEnabled() {
        return this.fakeCheck.get();
    }

    private boolean damageSourceFilterEnabled() {
        return fakeCheckEnabled() || responseMode() != ResponseMode.NONE || reduceMode();
    }

    private ResponseMode responseMode() {
        return configuration().response().mode();
    }

    public int setOtherAttacks(Minecraft ignoredClient, boolean value) {
        this.otherAttacks.set(value);
        configurationChanged(ignoredClient);
        return 1;
    }

    /** Records whether the damage source is a player before the following hurt/velocity packets. */
    public synchronized void handleDamageEvent(int entityId, int sourceCauseId) {
        RuntimeConfiguration policy = configuration();
        PlayerSnapshot snapshot = this.playerSnapshot;
        if (!policy.enabled() || policy.mode() != Mode.NORMAL || entityId != snapshot.entityId()) return;
        this.pendingDamageKnown = true;
        this.pendingDamageAllowed =
                policy.otherAttacks() || snapshot.playerEntityIds().contains(sourceCauseId);
    }

    /** Uses entity-status opcode 2 to gate fake-check. */
    public synchronized void handleEntityStatus(int entityId, byte eventId) {
        RuntimeConfiguration policy = configuration();
        if (policy.enabled()
                && policy.mode() == Mode.NORMAL
                && eventId == 2
                && entityId == this.playerSnapshot.entityId()) {
            // With fake-check enabled, only a matching accepted damage event arms
            // the next velocity. This makes player-only vs other attacks explicit.
            this.allowNext = !(this.pendingDamageKnown && this.pendingDamageAllowed);
            clearPendingDamage();
        }
    }

    /**
     * Returns a replacement set-motion vector, or {@code null} when vanilla should receive
     * the original packet. Chance is sampled through a deterministic accumulator.
     */
    public synchronized Vec3 transformEntityVelocity(int entityId, Vec3 incoming) {
        RuntimeConfiguration policy = configuration();
        PlayerSnapshot snapshot = this.playerSnapshot;
        if (!policy.enabled() || policy.mode() != Mode.NORMAL || entityId != snapshot.entityId()) return null;
        if (policy.fakeCheck() && this.allowNext) return null;

        // An allowed self event consumes this ticket even when a new context gate skips it.
        this.allowNext = true;
        if (!allows(snapshot, policy.advanced())) return null;
        int interval = policy.advanced().timing().entityInterval();
        entityEvents = (entityEvents + 1) % interval;
        if (entityEvents != 0 || !this.chanceSampler.test(policy.chance())) return null;

        Vec3 current = snapshot.movement();
        Configuration extra = policy.advanced();
        var environment = extra.environment();
        boolean air = extra.scaling().splitAir() && !snapshot.grounded();
        double horizontal = air ? extra.scaling().airHorizontal() : policy.horizontal();
        double vertical = air ? extra.scaling().airVertical() : policy.vertical();
        if (environment.climbing() && snapshot.climbing()) {
            horizontal = environment.climbingHorizontal();
            vertical = environment.climbingVertical();
        } else if (environment.water() && snapshot.water()) {
            horizontal = environment.waterHorizontal();
            vertical = environment.waterVertical();
        } else if (environment.overhead() && snapshot.overhead()) {
            horizontal = environment.overheadHorizontal();
            vertical = environment.overheadVertical();
        }
        Vec3 transformed =
                new Vec3(
                        setAxis(current.x, incoming.x, horizontal, extra.scaling().zeroHorizontal()),
                        setAxis(current.y, incoming.y, vertical, extra.scaling().zeroVertical()),
                        setAxis(current.z, incoming.z, horizontal, extra.scaling().zeroHorizontal()));
        return transformed.equals(incoming) ? null : transformed;
    }

    /**
     * Explosion motion is additive in modern vanilla. This scales the final velocity,
     * so convert that final value back into an additive packet vector for an equivalent result.
     */
    public synchronized Vec3 transformExplosionVelocity(Vec3 knockback) {
        RuntimeConfiguration policy = configuration();
        if (!policy.enabled() || policy.mode() != Mode.NORMAL) return null;
        if (knockback.equals(Vec3.ZERO) || policy.fakeCheck() && this.allowNext) return null;

        this.allowNext = true;
        Configuration extra = policy.advanced();
        if (!allows(this.playerSnapshot, extra)) return null;
        int interval = extra.timing().explosionInterval();
        explosionEvents = (explosionEvents + 1) % interval;
        if (explosionEvents != 0 || !explosionChanceSampler.test(extra.timing().explosionChance())) return null;
        Vec3 current = this.playerSnapshot.movement();
        boolean air = extra.scaling().splitAir() && !this.playerSnapshot.grounded();
        double horizontal = air ? extra.scaling().airExplosionHorizontal() : policy.explosionHorizontal();
        double vertical = air ? extra.scaling().airExplosionVertical() : policy.explosionVertical();
        Vec3 transformed = new Vec3(
                additiveAxis(current.x, knockback.x, horizontal, extra.scaling().zeroHorizontal(),
                        extra.scaling().explosionBasis()),
                additiveAxis(current.y, knockback.y, vertical, extra.scaling().zeroVertical(),
                        extra.scaling().explosionBasis()),
                additiveAxis(current.z, knockback.z, horizontal, extra.scaling().zeroHorizontal(),
                        extra.scaling().explosionBasis()));
        return transformed.equals(knockback) ? null : transformed;
    }

    private static double setAxis(double current, double incoming, double percent, Zero zero) {
        return percent != 0 ? incoming * percent / 100.0D : zero == Zero.RETAIN ? current : 0;
    }

    private static double additiveAxis(double current, double incoming, double percent,
            Zero zero, ExplosionBasis basis) {
        if (percent == 0) return zero == Zero.RETAIN ? 0 : -current;
        return basis == ExplosionBasis.IMPULSE ? incoming * percent / 100.0D
                : (current + incoming) * percent / 100.0D - current;
    }

    private static boolean allows(PlayerSnapshot snapshot, Configuration policy) {
        return policy.conditions().allows(snapshot.grounded(), snapshot.backward(),
                snapshot.burning(), snapshot.usingItem());
    }

    private synchronized RuntimeConfiguration snapshot(Minecraft client) {
        RuntimeConfiguration policy = configuration();
        ClientLevel currentLevel = client == null ? null : client.level;
        LocalPlayer player = client == null ? null : client.player;
        PlayerSnapshot previous = this.playerSnapshot;
        if (player == null || currentLevel == null) {
            if (previous != PlayerSnapshot.EMPTY) {
                resetNormalState();
            }
            this.playerSnapshot = PlayerSnapshot.EMPTY;
            return policy;
        }
        if (previous.player() != player || previous.level() != currentLevel || previous.entityId() != player.getId()
                || player.tickCount < previous.tick()) {
            resetNormalState();
        }
        int entityId = player.getId();
        Set<Integer> playerIds =
                currentLevel.players().stream().map(entity -> entity.getId())
                        .collect(Collectors.toUnmodifiableSet());
        Input input = player.input.keyPresses;
        boolean sampleOverhead = policy.mode() == Mode.NORMAL
                && policy.advanced().environment().overhead() && player.onGround();
        boolean sameOverheadSample = previous.player() == player && previous.level() == currentLevel
                && previous.tick() == player.tickCount && previous.overheadSampled();
        boolean overhead = sampleOverhead && (sameOverheadSample ? previous.overhead()
                : !currentLevel.noCollision(player, player.getBoundingBox().move(0, .1, 0)));
        this.playerSnapshot = new PlayerSnapshot(player, currentLevel, player.tickCount,
                entityId, player.getDeltaMovement(), playerIds, player.onGround(),
                input.backward() && !input.forward(), player.isOnFire(), player.isUsingItem(),
                player.isInWater(), player.onClimbable(), overhead, sampleOverhead);
        return policy;
    }

    /** Settings imports bypass setters, so compare the effective policy on revision changes too. */
    private synchronized RuntimeConfiguration configuration() {
        long revision = Settings.revision();
        if (configuration != null && revision == configurationRevision) return configuration;
        Mode selected = selectedMode();
        Configuration extra = advanced.configuration();
        ResponseMode effectiveResponse = switch (selected) {
            case NORMAL -> extra.response().mode();
            case JUMP_RESET, REDUCE -> ResponseMode.NONE;
            case REVERSE -> ResponseMode.REVERSE;
            case REDIRECT -> ResponseMode.REDIRECT;
        };
        RuntimeConfiguration next = new RuntimeConfiguration(
                selected, jumpReset.isActive(), chance.get(), horizontal.get(), vertical.get(),
                explosionHorizontal.get(), explosionVertical.get(), fakeCheck.get(), otherAttacks.get(),
                jumpReset.chanceValue(), extra, extra.response().withMode(effectiveResponse));
        configurationRevision = revision;
        if (!next.equals(configuration)) {
            configuration = next;
            resetNormalState();
            configurationGeneration++;
        }
        return configuration;
    }

    private Mode selectedMode() {
        String stored = Settings.getString(MODE_KEY, "jumpreset").trim();
        if (stored.equalsIgnoreCase("vanilla")) return Mode.NORMAL;
        if (stored.equalsIgnoreCase("jump") || stored.equalsIgnoreCase("grim2371")) return Mode.JUMP_RESET;
        return mode.get();
    }

    public void configurationChanged(Minecraft client) {
        synchronized (this) {
            configurationRevision = Long.MIN_VALUE;
            configuration();
        }
        jumpReset.invalidate(client);
        motionResponse.reset();
        attackReduce.clearWindow();
    }

    public synchronized long configurationGeneration() {
        configuration();
        return configurationGeneration;
    }

    public synchronized VelocityAdvancedSettings.JumpPolicy jumpPolicy() {
        return configuration().advanced().jump();
    }

    private synchronized RuntimeConfiguration clientConfiguration(Minecraft client) {
        PlayerSnapshot previous = playerSnapshot;
        if (client == null || previous.player() != client.player || previous.level() != client.level
                || client.player != null && client.player.tickCount < previous.tick()) {
            return snapshot(client);
        }
        return configuration();
    }

    private synchronized void synchronizeResponse() {
        if (responseGeneration != configurationGeneration) {
            motionResponse.reset();
            attackReduce.clearWindow();
            responseGeneration = configurationGeneration;
        }
    }

    private void applied(PacketReceiveEvent.Apply event) {
        Minecraft client = Minecraft.getInstance();
        RuntimeConfiguration policy = clientConfiguration(client);
        synchronizeResponse();
        if (event.packet() instanceof ClientboundPlayerPositionPacket) {
            motionResponse.clearWindow();
            attackReduce.clearWindow();
            return;
        }
        if (!policy.enabled()) {
            motionResponse.clearWindow();
            attackReduce.clearWindow();
            return;
        }
        if (event.packet() instanceof ClientboundDamageEventPacket damage) {
            if (policy.mode() == Mode.REDUCE) {
                attackReduce.damage(client, damage.entityId(), damage.sourceCauseId(), policy.otherAttacks());
            } else if (policy.response().mode() != ResponseMode.NONE) {
                motionResponse.damage(client, damage.entityId(), damage.sourceCauseId(),
                        policy.otherAttacks(), policy.response());
            }
        } else if (event.packet() instanceof ClientboundSetEntityMotionPacket motion) {
            if (policy.mode() == Mode.REDUCE) attackReduce.motion(client, motion.id());
            else if (policy.response().mode() != ResponseMode.NONE) {
                motionResponse.motion(client, motion.id(), policy.response());
            }
        }
    }

    private void input(MovementInputUpdatedEvent event) {
        Minecraft client = Minecraft.getInstance();
        RuntimeConfiguration policy = clientConfiguration(client);
        synchronizeResponse();
        if (policy.enabled() && policy.mode() == Mode.REDUCE) {
            attackReduce.input(client, policy.advanced().reduce());
        }
        if (!policy.enabled() || policy.response().mode() == ResponseMode.NONE) {
            motionResponse.clearWindow();
            return;
        }
        motionResponse.input(client, event, policy.response(), policy.advanced().conditions());
    }

    /** Called by the existing causeExtraKnockback HEAD hook, independently of KeepSprint's toggle. */
    public void beginAttackReduce(Object owner) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || !client.isSameThread() || client.player == null || owner != client.player) return;
        RuntimeConfiguration policy = clientConfiguration(client);
        synchronizeResponse();
        attackReduce.beginAttack(client, owner,
                policy.enabled() && policy.mode() == Mode.REDUCE, policy.advanced().reduce());
    }

    /** True only when this invocation actually retained vanilla's horizontal attack slowdown. */
    public boolean finishAttackReduce(Object owner) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || !client.isSameThread() || client.player == null || owner != client.player) return false;
        clientConfiguration(client);
        synchronizeResponse();
        return attackReduce.finishAttack(client, owner);
    }

    private void resetNormalState() {
        allowNext = true;
        clearPendingDamage();
        entityEvents = explosionEvents = 0;
        explosionChanceSampler = new PercentAccumulator();
    }

    private static DoubleSetting percent(String key, double fallback) {
        return new DoubleSetting.Builder()
                .name(key)
                .defaultValue(fallback)
                .range(0.0D, 100.0D)
                .build();
    }

    private static DoubleSetting ratio(String key, double fallback) {
        return new DoubleSetting.Builder().name(key).defaultValue(fallback).range(-100, 100).build();
    }

    private void clearPendingDamage() {
        this.pendingDamageKnown = false;
        this.pendingDamageAllowed = false;
    }

    private record RuntimeConfiguration(Mode mode, boolean enabled, double chance,
            double horizontal, double vertical, double explosionHorizontal, double explosionVertical,
            boolean fakeCheck, boolean otherAttacks, double jumpChance,
            Configuration advanced, Response response) {}

    private record PlayerSnapshot(LocalPlayer player, ClientLevel level, int tick,
            int entityId, Vec3 movement, Set<Integer> playerEntityIds, boolean grounded,
            boolean backward, boolean burning, boolean usingItem, boolean water,
            boolean climbing, boolean overhead, boolean overheadSampled) {
        private static final PlayerSnapshot EMPTY =
                new PlayerSnapshot(null, null, Integer.MIN_VALUE, Integer.MIN_VALUE,
                        Vec3.ZERO, Set.of(), false, false, false, false, false, false, false, false);
    }

    @Override
    protected Setting[] defineSettings() {
        return advanced.append(this::normalMode, this::jumpResetMode, this::reduceMode, this::responseMode,
            this::configurationChanged,
            mode.describeStored("mode", "Mode", this::setMode),
            chance.describeStored("chance", "Chance %", 1, this::setChance)
                    .visibleWhen(this::normalMode),
            horizontal
                    .describeStored("horizontal", "Horizontal %", 1, this::setHorizontal)
                    .visibleWhen(this::normalMode),
            vertical.describeStored("vertical", "Vertical %", 1, this::setVertical)
                    .visibleWhen(this::normalMode),
            explosionHorizontal
                    .describeStored(
                            "explosion_horizontal",
                            "Explosion horizontal %",
                            1,
                            this::setExplosionHorizontal)
                    .visibleWhen(this::normalMode),
            explosionVertical
                    .describeStored(
                            "explosion_vertical",
                            "Explosion vertical %",
                            1,
                            this::setExplosionVertical)
                    .visibleWhen(this::normalMode),
            fakeCheck
                    .describeStored("fake_check", "Fake check", this::setFakeCheck)
                    .visibleWhen(this::normalMode),
            otherAttacks
                    .describeStored("other_attacks", "Other attacks", this::setOtherAttacks)
                    .visibleWhen(() -> normalMode() || responseMode() != ResponseMode.NONE || reduceMode())
                    .enabledWhen(this::damageSourceFilterEnabled),
            number(
                            "jumpreset_chance",
                            "JumpReset chance",
                            "jumpreset.chance",
                            .5,
                            0,
                            1,
                            .01,
                            jumpReset::setChance)
                    .visibleWhen(() -> jumpResetMode() && jumpPolicy().schedule() != JumpSchedule.INTERVAL)
        );
    }
}
