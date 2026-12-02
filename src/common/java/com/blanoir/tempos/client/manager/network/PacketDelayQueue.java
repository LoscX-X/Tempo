package com.blanoir.tempos.client.manager.network;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;

import java.util.ArrayDeque;

/**
 * Connection-bound outgoing Blink and timed lag. Each consumer owns an instance.
 * Call observe on sends and ticks, and discard on world changes/unload.
 * Replay uses normal sends so rotation and send-completion observers still run.
 */
public final class PacketDelayQueue {
    private final DelayedValueQueue<Packet<?>> packets;
    private final PacketSession<Connection, Object> session = new PacketSession<>();
    private static final PendingPrefix PENDING_SENDS = new PendingPrefix();

    public PacketDelayQueue(int capacity) {
        packets = new DelayedValueQueue<>(capacity);
    }

    public synchronized void observe(Connection connection) {
        observe(connection, null);
    }

    /** Tick-side observation also clears old-world packets when no send occurs. */
    public synchronized void observeClient(Minecraft client) {
        var listener = client == null ? null : client.getConnection();
        observe(
                listener == null ? null : listener.getConnection(),
                client == null ? null : client.level);
    }

    /** Identity changes discard stale packets; they must never reach another session. */
    public synchronized void observe(Connection connection, Object context) {
        if (!session.matches(connection, context)
                || connection == null
                || !connection.isConnected()) {
            packets.clear();
            session.invalidate();
        }
        session.bind(connection, context);
    }

    /** Manual Blink: only cancel the original event when this returns true. */
    public synchronized boolean offer(Packet<?> packet) {
        return canCapture() && packets.offer(packet);
    }

    /** Timed lag: call flushDue every tick, including ticks without outgoing packets. */
    public synchronized boolean offer(Packet<?> packet, long delayMillis) {
        return canCapture() && packets.offer(packet, delayMillis);
    }

    private boolean canCapture() {
        Connection connection = session.owner();
        return !DelayedValueQueue.isReplaying() && connection != null && connection.isConnected();
    }

    public synchronized boolean isFull() {
        return !packets.hasCapacity();
    }

    public synchronized boolean isEmpty() {
        return packets.isEmpty();
    }

    public synchronized int size() {
        return packets.size();
    }

    public synchronized long ageMillis() {
        return packets.age(DelayedValueQueue.nowMillis());
    }

    public boolean isReplaying() {
        return DelayedValueQueue.isReplaying();
    }

    public void flush() {
        flush(Integer.MAX_VALUE);
    }

    /** Revalidate the current world before flushing from settings/disable callbacks. */
    public void flushClient(Minecraft client) {
        synchronized (this) {
            if (packets.isEmpty()) return;
        }
        if (deferReplay(client, () -> flushClient(client))) return;
        observeClient(client);
        flush();
    }

    public void flush(int count) {
        if (count < 0) throw new IllegalArgumentException("count cannot be negative");
        replay(count, false);
    }

    public void flushDue() {
        replay(Integer.MAX_VALUE, true);
    }

    /**
     * A cancelled off-thread original is retried normally on the client. It is
     * not a delayed packet: disabling a mode must not drop this current-session
     * action. A main-thread original settles earlier originals before applying
     * lag policy, even when it did not arrive through the client executor.
     */
    public boolean deferSend(
            Minecraft client, Connection connection, Packet<?> packet, boolean active) {
        if (DelayedValueQueue.isReplaying()) return false;
        boolean managed;
        synchronized (this) {
            managed = active || !packets.isEmpty();
        }
        return PENDING_SENDS.beforeSend(client, connection, packet, managed);
    }

    public static void settlePendingSends(Minecraft client) {
        if (client != null && client.isSameThread()) PENDING_SENDS.settle(client);
    }

    /** Session loss/explicit discard only; ordinary mode completion must retain originals. */
    public static void discardSessionPrefix(Connection connection, Object context) {
        PENDING_SENDS.discard(connection, context);
    }

    /** Explicit cleanup of all four consumers (panic/unload), including a lost client context. */
    public static void discardSessionPrefix() {
        PENDING_SENDS.discardAll();
    }

    private boolean deferReplay(Minecraft client, Runnable replay) {
        if (client == null || client.isSameThread()) return false;
        long generation;
        Connection connection;
        Object context = client.level;
        synchronized (this) {
            generation = session.generation();
            connection = session.owner();
        }
        client.execute(
                () -> {
                    synchronized (this) {
                        if (session.generation() != generation) return;
                    }
                    var current = client.getConnection();
                    if (client.level != context
                            || current == null
                            || current.getConnection() != connection) return;
                    replay.run();
                });
        return true;
    }

    private void replay(int count, boolean dueOnly) {
        if (DelayedValueQueue.isReplaying()) return;
        Connection observed;
        long observedGeneration;
        synchronized (this) {
            observed = session.owner();
            observedGeneration = session.generation();
        }
        long now = DelayedValueQueue.nowMillis();
        DelayedValueQueue.replay(
                () -> {
                    for (int sent = 0; sent < count; sent++) {
                        Packet<?> packet;
                        synchronized (this) {
                            // A synchronous observer may invalidate the remaining prefix.
                            if (observedGeneration != session.generation()) return;
                            if (observed == null || !observed.isConnected()) {
                                discard();
                                return;
                            }
                            packet = dueOnly ? packets.pollDue(now) : packets.poll();
                            if (packet == null) return;
                        }
                        observed.send(packet);
                    }
                });
    }

    public synchronized void clear() {
        packets.clear();
        session.invalidate();
    }

    public synchronized void discard() {
        clear();
        session.bind(null, null);
    }

    /** Shared only by the four delay consumers, never by the global packet dispatcher. */
    private static final class PendingPrefix {
        private record Original(Connection connection, Object context, Packet<?> packet, long generation) {}

        private final ArrayDeque<Original> pending = new ArrayDeque<>();
        private Connection connection;
        private Object context;
        private long generation;
        private boolean settling;
        private Original current;

        boolean beforeSend(
                Minecraft client, Connection owner, Packet<?> packet, boolean managed) {
            boolean clientThread = client.isSameThread();
            boolean deferred = false;
            synchronized (this) {
                var listener = client.getConnection();
                if (listener == null || listener.getConnection() != owner) return false;
                Object world = client.level;
                if (settling && current != null && current.packet() == packet) {
                    return current.generation() != generation
                            || current.connection() != owner
                            || current.context() != world;
                }
                if (settling || !clientThread && (managed || !pending.isEmpty())) {
                    // Only the live client identity may bind a prefix. observe(oldConnection)
                    // on an individual delay queue never changes this shared owner.
                    if (connection != owner || context != world) {
                        pending.clear();
                        generation++;
                        connection = owner;
                        context = world;
                    }
                    pending.addLast(new Original(owner, world, packet, generation));
                    deferred = true;
                }
            }
            if (deferred) {
                // Main-thread reentrancy is drained by the enclosing settle loop.
                if (!clientThread) client.execute(() -> settle(client));
                return true;
            }
            if (clientThread) settle(client);
            return false;
        }

        void settle(Minecraft client) {
            synchronized (this) {
                if (settling || pending.isEmpty()) return;
                settling = true;
            }
            try {
                while (true) {
                    Original next;
                    synchronized (this) {
                        next = pending.pollFirst();
                        if (next == null) return;
                        var listener = client.getConnection();
                        if (next.generation() != generation
                                || client.level != next.context()
                                || listener == null
                                || listener.getConnection() != next.connection()
                                || !next.connection().isConnected()) continue;
                        current = next;
                    }
                    // No queue/mode lock and no replay guard: ordinary lag policy still runs.
                    // Once entered, this send is in flight and discard cannot retract it.
                    try {
                        next.connection().send(next.packet());
                    } finally {
                        synchronized (this) {
                            if (current == next) current = null;
                        }
                    }
                }
            } finally {
                synchronized (this) {
                    current = null;
                    settling = false;
                }
            }
        }

        synchronized void discard(Connection owner, Object world) {
            if (connection != owner || context != world) return;
            discardAll();
        }

        synchronized void discardAll() {
            pending.clear();
            generation++;
            connection = null;
            context = null;
        }
    }
}
