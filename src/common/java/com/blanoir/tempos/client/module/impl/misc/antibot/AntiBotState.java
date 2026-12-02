package com.blanoir.tempos.client.module.impl.misc.antibot;

import com.blanoir.tempos.client.access.GameAccess;
import com.blanoir.tempos.client.access.PacketAccess;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Collects current player facts once per tick; target queries only read cached verdicts. */
final class AntiBotState {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private final Map<Integer, TrackedPlayer> trackedPlayers = new HashMap<>();
    private Object levelIdentity;
    private Object connectionIdentity;
    private Object localPlayerIdentity;
    private AntiBotSettings.Policy policy;
    private int sampledTick = Integer.MIN_VALUE;

    void tick(Minecraft client, AntiBotSettings.Policy currentPolicy) {
        synchronizeLevel(client);
        if (!AntiBot.INSTANCE.isEnabled() || client == null || client.player == null || client.level == null)
            return;
        var connection = client.getConnection();
        if (connection == null) {
            reset();
            return;
        }
        if (policy != null && !policy.equals(currentPolicy)) reset();
        policy = currentPolicy;
        int tick = client.player.tickCount;
        if (tick < sampledTick) {
            reset();
            policy = currentPolicy;
        }
        if (sampledTick == tick) return;
        sampledTick = tick;

        Map<String, Integer> profileNames = new HashMap<>();
        for (var info : connection.getOnlinePlayers()) {
            profileNames.merge(normalizeName(info.getProfile().name()), 1, Integer::sum);
        }
        Set<Integer> present = new HashSet<>();
        for (Player player : client.level.players()) {
            if (player == client.player) continue;
            present.add(player.getId());
            TrackedPlayer tracked = track(player);
            var info = connection.getPlayerInfo(player.getUUID());
            String name = normalizeName(player.getGameProfile().name());
            int ownEntry =
                    info != null && Objects.equals(normalizeName(info.getProfile().name()), name)
                            ? 1
                            : 0;
            // Let movement evidence expire even when a player stops sending moves.
            if (++tracked.evidenceTicks >= policy.groundDecayTicks()) {
                tracked.invalidGroundVl /= 2;
                tracked.evidenceTicks = 0;
            }
            tracked.detector.observe(
                    new AdvancedBotDetector.Facts(
                            player.tickCount,
                            player.getXRot(),
                            tracked.invalidGroundVl,
                            info == null,
                            !name.isEmpty() && profileNames.getOrDefault(name, 0) > ownEntry,
                            info != null && info.getLatency() == 0,
                            info != null && info.getTeam() == null,
                            !validProfileName(player.getGameProfile().name()),
                            player.onGround(),
                            GameAccess.isSwinging(player),
                            !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty(),
                            wearingArmor(player),
                            !policy.limitHistoryDistance()
                                    || client.player.distanceToSqr(player)
                                            <= policy.checkDistance() * policy.checkDistance()),
                    policy);
        }
        trackedPlayers.keySet().retainAll(present);
    }

    void handlePacket(Minecraft client, Packet<?> packet) {
        synchronizeLevel(client);
        if (!AntiBot.INSTANCE.isEnabled() || client == null || client.level == null || packet == null)
            return;
        if (packet instanceof ClientboundMoveEntityPacket movement) {
            if (!movement.hasPosition()
                    || !(movement.getEntity(client.level) instanceof Player player)
                    || player == client.player) return;
            TrackedPlayer tracked = track(player);
            if (movement.isOnGround() && PacketAccess.hasVerticalDelta(movement)) {
                tracked.invalidGroundVl = Math.min(50, tracked.invalidGroundVl + 1);
            } else if (!movement.isOnGround()) {
                tracked.invalidGroundVl /= 2;
            } else {
                tracked.invalidGroundVl = Math.max(0, tracked.invalidGroundVl - 1);
            }
        } else if (packet instanceof ClientboundRemoveEntitiesPacket remove) {
            PacketAccess.removedEntityIds(remove).forEach(trackedPlayers::remove);
        }
    }

    boolean isBot(Minecraft client, Player player) {
        if (client == null || client.player == null || client.getConnection() == null
                || client.level != levelIdentity || client.getConnection() != connectionIdentity
                || client.player != localPlayerIdentity
                || client.player.tickCount < sampledTick) return false;
        TrackedPlayer tracked = trackedPlayers.get(player.getId());
        return tracked != null && tracked.player == player && tracked.detector.isBot();
    }

    void reset() {
        trackedPlayers.clear();
        policy = null;
        sampledTick = Integer.MIN_VALUE;
    }

    private void synchronizeLevel(Minecraft client) {
        Object currentLevel = client == null ? null : client.level;
        Object currentConnection = client == null ? null : client.getConnection();
        Object currentPlayer = client == null ? null : client.player;
        if (currentLevel != levelIdentity
                || currentConnection != connectionIdentity
                || currentPlayer != localPlayerIdentity) {
            reset();
            levelIdentity = currentLevel;
            connectionIdentity = currentConnection;
            localPlayerIdentity = currentPlayer;
        }
    }

    private static String normalizeName(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

    private static boolean validProfileName(String name) {
        if (name == null || name.length() < 3 || name.length() > 16) return false;
        for (int index = 0; index < name.length(); index++) {
            char character = name.charAt(index);
            if (!(character >= 'a' && character <= 'z'
                    || character >= 'A' && character <= 'Z'
                    || character >= '0' && character <= '9'
                    || character == '_')) return false;
        }
        return true;
    }

    private static boolean wearingArmor(Player player) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (!player.getItemBySlot(slot).isEmpty()) return true;
        }
        return false;
    }

    private TrackedPlayer track(Player player) {
        TrackedPlayer tracked = trackedPlayers.get(player.getId());
        if (tracked == null || tracked.player != player) {
            tracked = new TrackedPlayer(player);
            trackedPlayers.put(player.getId(), tracked);
        }
        return tracked;
    }

    private static final class TrackedPlayer {
        private final Player player;
        private final AdvancedBotDetector detector = new AdvancedBotDetector();
        private int invalidGroundVl;
        private int evidenceTicks;

        private TrackedPlayer(Player player) {
            this.player = player;
        }
    }
}
