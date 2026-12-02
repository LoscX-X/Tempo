package com.blanoir.tempos.client.manager.lease;

import com.blanoir.tempos.client.event.EventBus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/** Arbitrates temporary hotbar ownership and restores the user's latest slot. */
public final class HotbarLease {
    public static final int PRIORITY_TOOL = 10;
    public static final int PRIORITY_PLACEMENT = 20;
    private static HotbarLease holder;
    private static boolean initialized;
    private LocalPlayer player;

    private final String owner;
    private final int priority;
    private int restoreSlot = -1;
    private int leasedSlot = -1;
    private HotbarLease previous;
    private HotbarLease restoreParent;
    private boolean cancelled;

    public HotbarLease(String owner, int priority) {
        this.owner = owner;
        this.priority = priority;
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        EventBus.CLIENT_CONTEXT_CHANGED.register("HotbarLease.context", event -> resetAll(null));
    }

    /** Restore on unload; a lost context passes null and only abandons its old chain. */
    public static void resetAll(Minecraft client) {
        while (holder != null) holder.release(client);
    }

    public synchronized boolean acquire(Minecraft client, int slot) {
        var currentPlayer = client == null ? null : client.player;
        if (client == null || currentPlayer == null || slot < 0 || slot > 8) return false;
        synchronized (HotbarLease.class) {
            if (holder != null && holder != this && holder.priority >= priority) return false;
            if (holder != this) previous = holder;
            holder = this;
            cancelled = false;
            player = currentPlayer;
            if (restoreSlot < 0) {
                restoreSlot = currentPlayer.getInventory().getSelectedSlot();
                restoreParent = previous != null && previous.player == currentPlayer
                                && previous.leasedSlot == restoreSlot
                        ? previous : null;
            }
            leasedSlot = slot;
        }
        select(client, slot);
        return true;
    }

    /** Called by input hooks when the user selects a slot while a lease is active. */
    public synchronized void userSelected(int slot) {
        synchronized (HotbarLease.class) {
            if (slot >= 0 && slot <= 8) {
                restoreSlot = slot;
                restoreParent = null;
            }
        }
    }

    public synchronized void userScrolled(int offset) {
        synchronized (HotbarLease.class) {
            if (restoreSlot >= 0 && offset != 0) {
                restoreSlot = Math.floorMod(restoreSlot - offset, 9);
                restoreParent = null;
            }
        }
    }

    public synchronized ItemStack userStack(Minecraft client, ItemStack fallback) {
        var currentPlayer = client == null ? null : client.player;
        synchronized (HotbarLease.class) {
            return client != null && currentPlayer != null && restoreSlot >= 0 && restoreSlot <= 8
                    ? currentPlayer.getInventory().getItem(restoreSlot)
                    : fallback;
        }
    }

    /** Read the current owner's user slot without selecting an item or changing the lease. */
    public synchronized int userSlot(Minecraft client, int fallback) {
        var currentPlayer = client == null ? null : client.player;
        synchronized (HotbarLease.class) {
            return holder == this && currentPlayer != null && currentPlayer == player
                            && restoreSlot >= 0 && restoreSlot <= 8
                    ? restoreSlot
                    : fallback;
        }
    }

    public synchronized boolean active() {
        synchronized (HotbarLease.class) {
            return holder == this;
        }
    }

    public static synchronized boolean isHeld() {
        return holder != null;
    }

    public synchronized int leasedSlot() {
        return leasedSlot;
    }

    public synchronized String owner() {
        return owner;
    }

    public synchronized void release(Minecraft client) {
        var currentPlayer = client == null ? null : client.player;
        synchronized (HotbarLease.class) {
            if (holder == this
                    && currentPlayer != null
                    && currentPlayer == player
                    && restoreSlot >= 0) {
                int current = currentPlayer.getInventory().getSelectedSlot();
                if (current == leasedSlot) select(client, restoreSlot);
            }
        }
        finish();
    }

    public synchronized void abandon() {
        finish();
    }

    private void finish() {
        boolean owned;
        synchronized (HotbarLease.class) {
            owned = holder == this;
            // A cancelled parent must not leave its temporary tool as another owner's user slot.
            for (HotbarLease lease = holder; lease != null; lease = lease.previous) {
                if (lease.restoreParent == this && lease.player == player) {
                    lease.restoreSlot = restoreSlot;
                    lease.restoreParent = restoreParent;
                }
            }
            if (owned) {
                HotbarLease next = previous;
                while (next != null && next.cancelled) next = next.previous;
                holder = next;
            } else {
                cancelled = true;
            }
            if (owned) previous = null;
            restoreSlot = -1;
            restoreParent = null;
            leasedSlot = -1;
            player = null;
        }
    }

    private static void select(Minecraft client, int slot) {
        if (client.player.getInventory().getSelectedSlot() == slot) return;
        client.player.getInventory().setSelectedSlot(slot);
    }
}
