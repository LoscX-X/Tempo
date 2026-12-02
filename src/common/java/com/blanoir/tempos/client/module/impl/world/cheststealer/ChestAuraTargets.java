package com.blanoir.tempos.client.module.impl.world.cheststealer;

import com.blanoir.tempos.client.utils.raytrace.EntityRaycast;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Map;
import java.util.Set;

/** Bounded loaded-block search and exact outline/entity rays. No interaction or rotation state. */
public final class ChestAuraTargets {
    public record Target(
            BlockPos pos, BlockPos partner, Block block, MenuType<?> menuType, Vec3 point) {}

    private static final Comparator<Target> COORDINATES =
            Comparator.comparingInt((Target target) -> target.pos().getX())
                    .thenComparingInt(target -> target.pos().getY())
                    .thenComparingInt(target -> target.pos().getZ());

    private ChestAuraTargets() {}

    public static Target nearest(
            Minecraft client, double range, boolean ghostHand,
            Set<BlockPos> visited, Map<BlockPos, Long> retryAt, long now) {
        Vec3 eye = client.player.getEyePosition();
        BlockPos origin = BlockPos.containing(eye);
        int radius = (int) Math.ceil(range);
        Target best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (BlockPos cursor : BlockPos.betweenClosed(
                origin.offset(-radius, -radius, -radius),
                origin.offset(radius, radius, radius))) {
            if (!client.level.hasChunkAt(cursor)) continue;
            Target target = storage(client, cursor);
            if (target == null || visited.contains(target.pos())
                    || target.partner() != null && visited.contains(target.partner())
                    || deferred(retryAt, target.pos(), now)
                    || target.partner() != null
                            && deferred(retryAt, target.partner(), now)) continue;
            target = visible(client, target, range, ghostHand);
            if (target == null) continue;
            double distance = eye.distanceToSqr(target.point());
            if (distance < bestDistance
                    || Double.compare(distance, bestDistance) == 0
                            && COORDINATES.compare(target, best) < 0) {
                best = target;
                bestDistance = distance;
            }
        }
        return best;
    }

    public static boolean unchanged(Minecraft client, Target target) {
        Target current = storage(client, target.pos());
        return current != null && current.block() == target.block()
                && current.menuType() == target.menuType()
                && java.util.Objects.equals(current.partner(), target.partner());
    }

    private static boolean deferred(Map<BlockPos, Long> retryAt, BlockPos pos, long now) {
        Long until = retryAt.get(pos);
        return until != null && now - until < 0L;
    }

    /** Center plus six inset face centers; the native outline ray chooses the real hit face. */
    public static Target visible(Minecraft client, Target target, double range, boolean ghostHand) {
        if (!unchanged(client, target)) return null;
        var shape = client.level.getBlockState(target.pos()).getShape(client.level, target.pos());
        if (shape.isEmpty()) return null;
        AABB bounds = shape.bounds();
        Vec3 center = bounds.getCenter();
        double inset = .001D;
        Vec3[] points = {
            center,
            new Vec3(bounds.minX + inset, center.y, center.z),
            new Vec3(bounds.maxX - inset, center.y, center.z),
            new Vec3(center.x, bounds.minY + inset, center.z),
            new Vec3(center.x, bounds.maxY - inset, center.z),
            new Vec3(center.x, center.y, bounds.minZ + inset),
            new Vec3(center.x, center.y, bounds.maxZ - inset)
        };
        Vec3 eye = client.player.getEyePosition();
        for (Vec3 local : points) {
            Vec3 point = local.add(target.pos().getX(), target.pos().getY(), target.pos().getZ());
            if (eye.distanceToSqr(point) > range * range) continue;
            if (trace(client, target, eye, point, range, ghostHand) != null)
                return new Target(
                        target.pos(), target.partner(), target.block(), target.menuType(), point);
        }
        return null;
    }

    public static BlockHitResult sentHit(
            Minecraft client, Target target, float yaw, float pitch, double range,
            boolean ghostHand) {
        if (!unchanged(client, target)) return null;
        Vec3 eye = client.player.getEyePosition();
        return trace(client, target, eye,
                eye.add(Vec3.directionFromRotation(pitch, yaw).scale(range)), range, ghostHand);
    }

    private static BlockHitResult trace(
            Minecraft client, Target target, Vec3 eye, Vec3 end, double range,
            boolean ghostHand) {
        BlockHitResult hit = client.level.clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(target.pos())
                || eye.distanceToSqr(hit.getLocation()) > range * range) return null;
        if (!ghostHand) {
            double distance = eye.distanceTo(hit.getLocation());
            var entity = EntityRaycast.findEntity(
                    client, eye, hit.getLocation(), distance, true,
                    candidate -> candidate.isPickable() && !candidate.isSpectator());
            if (entity != null && eye.distanceToSqr(entity.getLocation())
                    < eye.distanceToSqr(hit.getLocation()) - 1.0E-7D) return null;
        }
        return hit;
    }

    private static Target storage(Minecraft client, BlockPos position) {
        if (!client.level.hasChunkAt(position)) return null;
        var state = client.level.getBlockState(position);
        Block block = state.getBlock();
        MenuType<?> menuType;
        BlockPos partner = null;
        if (block instanceof ChestBlock) {
            menuType = MenuType.GENERIC_9x3;
            if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                partner = position.relative(ChestBlock.getConnectedDirection(state));
                if (!client.level.hasChunkAt(partner)) return null;
                var other = client.level.getBlockState(partner);
                if (other.getBlock() != block
                        || other.getValue(ChestBlock.TYPE) != state.getValue(ChestBlock.TYPE).getOpposite()
                        || other.getValue(ChestBlock.FACING) != state.getValue(ChestBlock.FACING)
                        || !partner.relative(ChestBlock.getConnectedDirection(other)).equals(position))
                    return null;
                menuType = MenuType.GENERIC_9x6;
            }
        } else if (block instanceof EnderChestBlock || block instanceof BarrelBlock) {
            menuType = MenuType.GENERIC_9x3;
        } else if (block instanceof ShulkerBoxBlock) {
            menuType = MenuType.SHULKER_BOX;
        } else {
            return null;
        }
        return new Target(position.immutable(), partner, block, menuType, null);
    }
}
