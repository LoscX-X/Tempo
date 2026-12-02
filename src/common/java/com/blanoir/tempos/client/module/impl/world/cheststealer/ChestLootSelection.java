package com.blanoir.tempos.client.module.impl.world.cheststealer;

import com.blanoir.tempos.client.module.impl.player.invmanager.InventoryArmor;
import com.blanoir.tempos.client.module.impl.player.invmanager.InventoryItems;
import com.blanoir.tempos.client.module.impl.player.invmanager.InventoryRole;
import com.blanoir.tempos.client.module.impl.player.invmanager.InventorySnapshot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** Storage-only selection and conservative equipment comparison. No clicks or module settings. */
public final class ChestLootSelection {
    public enum Order { INDEX, NEAREST, RANDOM, SERPENTINE }

    public record Scan(List<Integer> available, boolean wanted, boolean full) {}

    private static final List<InventoryRole> EQUIPMENT = List.of(
            InventoryRole.SWORD, InventoryRole.PICKAXE, InventoryRole.SILK_PICKAXE,
            InventoryRole.FORTUNE_PICKAXE, InventoryRole.AXE, InventoryRole.SHOVEL,
            InventoryRole.BOW, InventoryRole.CROSSBOW);
    private static final List<ResourceKey<Enchantment>> KNOWN_ENCHANTMENTS = List.of(
            Enchantments.SHARPNESS, Enchantments.FIRE_ASPECT, Enchantments.EFFICIENCY,
            Enchantments.SILK_TOUCH, Enchantments.FORTUNE, Enchantments.POWER,
            Enchantments.INFINITY, Enchantments.FLAME, Enchantments.QUICK_CHARGE,
            Enchantments.MULTISHOT, Enchantments.PIERCING, Enchantments.PROTECTION,
            Enchantments.FEATHER_FALLING, Enchantments.UNBREAKING, Enchantments.MENDING,
            Enchantments.RESPIRATION, Enchantments.DEPTH_STRIDER, Enchantments.FIRE_PROTECTION,
            Enchantments.BLAST_PROTECTION, Enchantments.PROJECTILE_PROTECTION);
    private int[] randomRanks = new int[0];
    private int lastTransfer = -1;

    public void begin(AbstractContainerMenu menu, Order order) {
        var indices = new ArrayList<Integer>();
        for (int index = 0; index < menu.slots.size(); index++) indices.add(index);
        if (order == Order.RANDOM) Collections.shuffle(indices, ThreadLocalRandom.current());
        randomRanks = new int[indices.size()];
        for (int rank = 0; rank < indices.size(); rank++) randomRanks[indices.get(rank)] = rank;
        lastTransfer = -1;
    }

    public void reset() {
        randomRanks = new int[0];
        lastTransfer = -1;
    }

    /** Only a verified local transfer advances the nearest-slot origin. */
    public void transferred(int source) {
        lastTransfer = source;
    }

    public List<Integer> ordered(AbstractContainerMenu menu, List<Integer> candidates, Order order) {
        var result = new ArrayList<>(candidates);
        if (order == Order.NEAREST) {
            var route = new ArrayList<Integer>();
            int origin = lastTransfer;
            while (!result.isEmpty()) {
                final int previous = origin;
                int next = result.stream().min(Comparator.<Integer>comparingLong(index -> {
                    if (previous < 0 || previous >= menu.slots.size()) return index;
                    Slot from = menu.slots.get(previous), to = menu.slots.get(index);
                    long x = to.x - from.x, y = to.y - from.y;
                    return x * x + y * y;
                }).thenComparingInt(Integer::intValue)).orElseThrow();
                route.add(next);
                result.remove(Integer.valueOf(next));
                origin = next;
            }
            // The proposed route does not update lastTransfer. A batch aborts at its
            // first failed pair, so every later origin corresponds to a verified move.
            return List.copyOf(route);
        }
        Comparator<Integer> comparator = Integer::compare;
        if (order == Order.RANDOM) {
            comparator = Comparator.comparingInt(index -> randomRanks[index]);
        } else if (order == Order.SERPENTINE) {
            List<Integer> rows = menu.slots.stream().map(slot -> slot.y).distinct().sorted().toList();
            comparator = Comparator.<Integer>comparingInt(index -> menu.slots.get(index).y)
                    .thenComparingInt(index -> {
                        Slot slot = menu.slots.get(index);
                        return (rows.indexOf(slot.y) & 1) == 0 ? slot.x : -slot.x;
                    });
        }
        result.sort(comparator.thenComparingInt(Integer::intValue));
        return List.copyOf(result);
    }

    public static Scan scan(
            Minecraft client, AbstractContainerMenu menu, boolean legit, boolean smart,
            Predicate<ItemStack> allowed) {
        Inventory inventory = client.player.getInventory();
        var basic = new ArrayList<Integer>();
        boolean blockedSource = false;
        for (int index = 0; index < menu.slots.size(); index++) {
            Slot slot = menu.slots.get(index);
            if (slot.container == inventory || !slot.hasItem() || !allowed.test(slot.getItem())) continue;
            if (!slot.isActive() || !slot.mayPickup(client.player)) blockedSource = true;
            else basic.add(index);
        }
        int[] playerSlots = playerSlots(menu, inventory);
        boolean mapped = Arrays.stream(playerSlots).allMatch(index -> index >= 0);
        var available = new ArrayList<Integer>();
        if (legit || mapped) for (int index : basic)
            if (canTransfer(client, menu, index, legit)) available.add(index);
        InventorySnapshot owned = smart
                ? InventorySnapshot.capture(client.player.inventoryMenu, inventory) : null;
        List<Integer> selected = smart ? useful(menu, available, owned) : available;
        if (!selected.isEmpty()) return new Scan(List.copyOf(selected), true, false);
        // Unmovable chest equipment never excludes a currently movable candidate above.
        List<Integer> wanted = smart ? useful(menu, basic, owned) : basic;
        boolean hasWanted = !wanted.isEmpty() || blockedSource;
        boolean full = mapped && !blockedSource && !wanted.isEmpty()
                && wanted.stream().noneMatch(index -> canTransfer(client, menu, index, legit));
        return new Scan(List.of(), hasWanted, full);
    }

    public static int[] playerSlots(AbstractContainerMenu menu, Inventory inventory) {
        int[] slots = new int[36];
        Arrays.fill(slots, -1);
        for (int index = 0; index < menu.slots.size(); index++) {
            Slot slot = menu.slots.get(index);
            int owned = slot.getContainerSlot();
            if (slot.container != inventory || owned < 0 || owned >= 36) continue;
            if (slots[owned] >= 0) {
                Arrays.fill(slots, -1);
                return slots;
            }
            slots[owned] = index;
        }
        return slots;
    }

    public static boolean canTransfer(
            Minecraft client, AbstractContainerMenu menu, int sourceIndex, boolean legit) {
        Slot source = menu.slots.get(sourceIndex);
        ItemStack stack = source.getItem();
        if (!source.isActive() || !source.hasItem() || !source.mayPickup(client.player)
                || source.container == client.player.getInventory()) return false;
        if (!legit) return ChestStealPlan.hasDestination(
                menu.slots.stream().map(Slot::getItem).toList(),
                playerSlots(menu, client.player.getInventory()), stack,
                (index, item) -> acceptsSwap(client, menu, index, item));
        for (Slot destination : menu.slots) {
            int index = destination.getContainerSlot();
            if (destination.container != client.player.getInventory() || index < 0 || index >= 36
                    || !destination.isActive() || !destination.mayPlace(stack)) continue;
            ItemStack current = destination.getItem();
            int maximum = Math.min(stack.getMaxStackSize(), destination.getMaxStackSize(stack));
            if (maximum > 0 && (current.isEmpty()
                    || ItemStack.isSameItemSameComponents(stack, current) && current.getCount() < maximum))
                return true;
        }
        return false;
    }

    public static boolean acceptsSwap(
            Minecraft client, AbstractContainerMenu menu, int index, ItemStack item) {
        Slot slot = menu.slots.get(index);
        return slot.isActive() && slot.mayPickup(client.player)
                && (item.isEmpty() || slot.mayPlace(item)
                        && slot.getMaxStackSize(item) >= item.getCount()
                        && item.getMaxStackSize() >= item.getCount());
    }

    private static List<Integer> useful(
            AbstractContainerMenu menu, List<Integer> candidates, InventorySnapshot owned) {
        var result = new ArrayList<Integer>();
        for (int index : candidates) {
            ItemStack item = menu.slots.get(index).getItem();
            boolean redundant = false;
            if (ordinary(item)) {
                for (int slot = 0; slot < 41 && !redundant; slot++)
                    if (owned.menuSlot(slot) >= 0)
                        redundant = dominates(owned, owned.item(slot), item, true);
                for (int other : candidates) {
                    if (redundant) break;
                    if (other != index) redundant = dominates(
                            owned, menu.slots.get(other).getItem(), item, other < index);
                }
            }
            if (!redundant) result.add(index);
        }
        return List.copyOf(result);
    }

    /** Allow only ordinary vanilla equipment; every other component difference stays valuable. */
    private static boolean ordinary(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() != 1 || InventoryItems.nearlyBroken(stack)
                || !InventoryItems.protection(stack).isEmpty()
                || InventoryItems.enchant(stack, Enchantments.BINDING_CURSE) > 0
                || InventoryItems.enchant(stack, Enchantments.VANISHING_CURSE) > 0) return false;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("minecraft")) return false;
        for (var enchantment : stack.getEnchantments().entrySet())
            if (KNOWN_ENCHANTMENTS.stream().noneMatch(enchantment.getKey()::is)) return false;
        int armor = InventoryArmor.slot(stack);
        if (role(stack) == null && (armor < 0 || !ordinaryArmor(id.getPath()))) return false;
        ItemStack normalized = stack.copy(), defaults = new ItemStack(stack.getItem());
        normalized.remove(DataComponents.DAMAGE);
        normalized.remove(DataComponents.ENCHANTMENTS);
        defaults.remove(DataComponents.DAMAGE);
        defaults.remove(DataComponents.ENCHANTMENTS);
        return ItemStack.isSameItemSameComponents(normalized, defaults);
    }

    private static boolean ordinaryArmor(String path) {
        for (String material : List.of("leather", "chainmail", "golden", "copper", "iron", "diamond", "netherite"))
            for (String part : List.of("boots", "leggings", "chestplate", "helmet"))
                if (path.equals(material + "_" + part)) return true;
        return false;
    }

    private static InventoryRole role(ItemStack stack) {
        for (InventoryRole role : EQUIPMENT) if (InventoryItems.matches(role, stack)) return role;
        return null;
    }

    private static boolean dominates(
            InventorySnapshot owned, ItemStack better, ItemStack item, boolean preferredOnTie) {
        if (!ordinary(better)) return false;
        InventoryRole role = role(item);
        int armor = InventoryArmor.slot(item);
        if (role != null ? role(better) != role : InventoryArmor.slot(better) != armor) return false;
        for (var enchantment : item.getEnchantments().entrySet())
            if (better.getEnchantments().getLevel(enchantment.getKey()) < enchantment.getIntValue())
                return false;
        // Silk/Fortune change drops for axes and shovels too; preserve those distinct uses.
        if ((InventoryItems.enchant(item, Enchantments.SILK_TOUCH) > 0)
                        != (InventoryItems.enchant(better, Enchantments.SILK_TOUCH) > 0)
                || (InventoryItems.enchant(item, Enchantments.FORTUNE) > 0)
                        != (InventoryItems.enchant(better, Enchantments.FORTUNE) > 0)) return false;
        double currentQuality = role == null ? -InventoryArmor.damage(owned, armor, item)
                : InventoryItems.quality(role, item);
        double betterQuality = role == null ? -InventoryArmor.damage(owned, armor, better)
                : InventoryItems.quality(role, better);
        if (!Double.isFinite(currentQuality) || !Double.isFinite(betterQuality)
                || betterQuality < currentQuality) return false;
        int durability = better.getMaxDamage() - better.getDamageValue();
        int currentDurability = item.getMaxDamage() - item.getDamageValue();
        return durability >= currentDurability
                && (betterQuality > currentQuality || durability > currentDurability || preferredOnTie);
    }
}
