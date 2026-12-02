package com.blanoir.tempos.client.module.impl.player.invmanager;

import net.minecraft.world.item.ItemStack;

import java.util.BitSet;
import java.util.List;

/** One complete-stack merge after sorting. Inventory indices, never menu indices. */
public final class InventoryMergePlan {
    public enum Destination { HOTBAR, STORAGE, BOTH }

    public record Merge(int source, int target, ItemStack beforeSource, ItemStack beforeTarget) {
        public String reason() {
            return "Merge stacks · " + InventoryPlan.label(source) + " to " + InventoryPlan.label(target);
        }

        /** Only the retry key is shared; this action is never dispatched as a SWAP. */
        public InventoryAction reservation() {
            return new InventoryAction(source, target, beforeSource, beforeTarget, reason());
        }
    }

    private InventoryMergePlan() {}

    public static Merge build(
            InventorySnapshot snapshot, List<InventoryRole> roles, List<InventoryRules.Rule> rules,
            BitSet blocked, int[] capacities, boolean protectSpecial, Destination destination) {
        for (int target = 0; target < 36; target++) {
            if (destination == Destination.HOTBAR && target >= 9
                    || destination == Destination.STORAGE && target < 9
                    || blocked.get(target) || snapshot.menuSlot(target) < 0
                    || InventoryPlan.role(roles, target) == InventoryRole.LOCKED) continue;
            ItemStack current = snapshot.item(target);
            if (current.isEmpty() || current.getMaxStackSize() <= 1) continue;
            if (target < 9) {
                var rule = rules.get(target);
                if (!rule.mayMove(current, protectSpecial)
                        || roles.get(target).managed() && !rule.matches(current)) continue;
            } else if (protectSpecial && !InventoryItems.protection(current).isEmpty()) continue;
            for (int source = 9; source < 36; source++) {
                ItemStack item = snapshot.item(source);
                if (source == target || blocked.get(source) || snapshot.menuSlot(source) < 0
                        || item.isEmpty() || item.getMaxStackSize() <= 1
                        || protectSpecial && !InventoryItems.protection(item).isEmpty()
                                && (target >= 9 || !rules.get(target).mayMove(item, true))
                        || !ItemStack.isSameItemSameComponents(item, current)
                        || item.getCount() > capacities[source]
                        || (long) item.getCount() + current.getCount()
                                > Math.min(item.getMaxStackSize(), capacities[target])) continue;
                return new Merge(source, target, item.copy(), current.copy());
            }
        }
        return null;
    }
}
