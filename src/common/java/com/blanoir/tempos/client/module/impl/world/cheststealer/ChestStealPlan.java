package com.blanoir.tempos.client.module.impl.world.cheststealer;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** Cursor-free storage batch. Hotbar shuttles always land in an empty player-owned slot. */
public final class ChestStealPlan {
    public record Swap(
            int slot,
            int hotbarSlot,
            int button,
            ItemStack beforeSlot,
            ItemStack beforeHotbar,
            boolean fromContainer) {}

    private ChestStealPlan() {}

    public static List<Swap> build(
            List<ItemStack> stacks, int[] inventorySlots, List<Integer> sources) {
        return build(stacks, inventorySlots, sources, (slot, item) -> true);
    }

    /** The live adapter supplies slot permissions and whole-stack limits; the protocol is unchanged. */
    public static List<Swap> build(
            List<ItemStack> stacks, int[] inventorySlots, List<Integer> sources,
            BiPredicate<Integer, ItemStack> accepts) {
        if (inventorySlots.length != 36) return List.of();
        var unique = new java.util.HashSet<Integer>();
        for (int index : inventorySlots)
            if (index < 0 || index >= stacks.size() || !unique.add(index)) return List.of();
        var working = new ArrayList<>(stacks);
        var result = new ArrayList<Swap>();
        int transferred = 0;
        for (int source : sources) {
            if (transferred >= 36) break;
            if (source < 0
                    || source >= stacks.size()
                    || unique.contains(source)
                    || working.get(source).isEmpty()) continue;
            Destination destination = destination(working, inventorySlots, working.get(source), accepts);
            if (destination == null) continue;
            int button = destination.button();
            if (destination.storage() >= 0) {
                append(
                        result,
                        working,
                        inventorySlots[destination.storage()],
                        inventorySlots[button],
                        button,
                        false);
            }
            append(result, working, source, inventorySlots[button], button, true);
            transferred++;
        }
        return List.copyOf(result);
    }

    public static boolean hasDestination(
            List<ItemStack> stacks, int[] slots, ItemStack item,
            BiPredicate<Integer, ItemStack> accepts) {
        if (slots.length != 36) return false;
        var seen = new java.util.HashSet<Integer>();
        for (int slot : slots)
            if (slot < 0 || slot >= stacks.size() || !seen.add(slot)) return false;
        return destination(stacks, slots, item, accepts) != null;
    }

    private static Destination destination(
            List<ItemStack> stacks, int[] slots, ItemStack item,
            BiPredicate<Integer, ItemStack> accepts) {
        for (int button = 0; button < 9; button++)
            if (stacks.get(slots[button]).isEmpty() && accepts.test(slots[button], item))
                return new Destination(button, -1);
        for (int storage = 9; storage < 36; storage++) {
            if (!stacks.get(slots[storage]).isEmpty()) continue;
            for (int button = 0; button < 9; button++) {
                ItemStack shuttle = stacks.get(slots[button]);
                if (accepts.test(slots[button], item) && accepts.test(slots[storage], shuttle))
                    return new Destination(button, storage);
            }
        }
        return null;
    }

    private record Destination(int button, int storage) {}

    private static void append(
            List<Swap> actions,
            List<ItemStack> working,
            int slot,
            int hotbar,
            int button,
            boolean fromContainer) {
        ItemStack source = working.get(slot), target = working.get(hotbar);
        actions.add(new Swap(slot, hotbar, button, source.copy(), target.copy(), fromContainer));
        working.set(slot, target);
        working.set(hotbar, source);
    }
}
