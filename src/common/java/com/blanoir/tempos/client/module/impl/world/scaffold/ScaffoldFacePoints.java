package com.blanoir.tempos.client.module.impl.world.scaffold;

import com.blanoir.tempos.client.manager.placement.PlacementRayPolicy;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.BlockAim;
import com.blanoir.tempos.client.utils.rotation.aim.BlockTarget;
import com.blanoir.tempos.client.utils.rotation.aim.PlacementAngleSolver;
import com.blanoir.tempos.client.utils.rotation.quantize.MouseAngleQuantizer;
import com.blanoir.tempos.client.utils.world.placement.BlockPlacementUtils;
import com.blanoir.tempos.client.utils.world.placement.FaceGridScan;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Scaffold face-point policy. Selects the least-turn visible hit after the original
 * yaw/pitch quantization, with a small squared center bias by default. Optional preferences
 * compare only hits from the same grids; Adaptive retries Dense only after Center returns no hit.
 * FaceGridScan owns default traversal; PlacementAngleSolver owns angle solving. No module
 * state or settings reads.
 * Other block interactions may reuse this policy when these reach, quantization and ranking
 * rules match their needs. Switching another policy to G is a behavior change.
 */
public final class ScaffoldFacePoints {
    private ScaffoldFacePoints() {}

    private static final double[] PRIMARY_FACE_OFFSETS = {
        0.5D, 0.375D, 0.625D, 0.25D, 0.75D, 0.125D, 0.875D, 0.0625D, 0.9375D
    };
    private static final double[] STANDARD_FACE_OFFSETS = {
        0.03125D, 0.09375D, 0.15625D, 0.21875D,
        0.28125D, 0.34375D, 0.40625D, 0.46875D,
        0.53125D, 0.59375D, 0.65625D, 0.71875D,
        0.78125D, 0.84375D, 0.90625D, 0.96875D
    };
    private static final double[] DENSE_FACE_OFFSETS = {
        0.015625D, 0.03125D, 0.09375D, 0.15625D, 0.21875D, 0.28125D, 0.34375D, 0.40625D, 0.46875D,
        0.53125D, 0.59375D, 0.65625D, 0.71875D, 0.78125D, 0.84375D, 0.90625D, 0.96875D, 0.984375D
    };

    public enum Sampling {
        STANDARD,
        CENTER,
        DENSE,
        ADAPTIVE
    }

    public enum Selection {
        DEFAULT,
        NEAREST_PITCH,
        MID
    }

    /** Preferences are applied only to quantized rotations that hit the requested face. */
    public record Preference(
            Selection selection,
            double yawWeight,
            double pitchWeight,
            double maxYawCorrection,
            double maxPitchCorrection) {
        public static final Preference DEFAULT =
                new Preference(Selection.DEFAULT, 1, 1, 180, 180);

        public boolean accepts(Rotation rotation, Rotation base) {
            return Math.abs(Mth.wrapDegrees(rotation.yaw() - base.yaw()))
                            <= maxYawCorrection + .0001D
                    && Math.abs(rotation.pitch() - base.pitch())
                            <= maxPitchCorrection + .0001D;
        }

        public double angleScore(Rotation rotation, Rotation base) {
            if (yawWeight == 1 && pitchWeight == 1) {
                return PlacementAngleSolver.distance(rotation, base.yaw(), base.pitch());
            }
            return Math.abs(Mth.wrapDegrees(rotation.yaw() - base.yaw())) * yawWeight
                    + Math.abs(rotation.pitch() - base.pitch()) * pitchWeight;
        }
    }

    public static BlockAim resolve(
            PlacementRayPolicy rays,
            Sampling sampling,
            Minecraft client,
            BlockTarget target,
            Vec3 eye,
            Rotation base,
            MouseAngleQuantizer.Adapter quantizer) {
        return resolve(rays, sampling, client, target, eye, base, quantizer, Preference.DEFAULT);
    }

    public static BlockAim resolve(
            PlacementRayPolicy rays,
            Sampling sampling,
            Minecraft client,
            BlockTarget target,
            Vec3 eye,
            Rotation base,
            MouseAngleQuantizer.Adapter quantizer,
            Preference preference) {
        return switch (sampling) {
            case STANDARD ->
                    scan(rays, client, target, eye, base, STANDARD_FACE_OFFSETS, quantizer, preference);
            case CENTER ->
                    scan(rays, client, target, eye, base, PRIMARY_FACE_OFFSETS, quantizer, preference);
            case DENSE ->
                    scan(rays, client, target, eye, base, DENSE_FACE_OFFSETS, quantizer, preference);
            case ADAPTIVE -> {
                BlockAim primary =
                        scan(rays, client, target, eye, base, PRIMARY_FACE_OFFSETS, quantizer, preference);
                yield primary != null
                        ? primary
                        : scan(rays, client, target, eye, base, DENSE_FACE_OFFSETS, quantizer, preference);
            }
        };
    }

    public static BlockAim scan(
            PlacementRayPolicy rays,
            Minecraft client,
            BlockTarget target,
            Vec3 eye,
            Rotation base,
            double[] offsets,
            MouseAngleQuantizer.Adapter quantizer) {
        return scan(rays, client, target, eye, base, offsets, quantizer, Preference.DEFAULT);
    }

    public static BlockAim scan(
            PlacementRayPolicy rays,
            Minecraft client,
            BlockTarget target,
            Vec3 eye,
            Rotation base,
            double[] offsets,
            MouseAngleQuantizer.Adapter quantizer,
            Preference preference) {
        double range = client.player.blockInteractionRange();
        if (preference.selection() != Selection.DEFAULT) {
            return scanPreferred(rays, client, target, eye, base, offsets, quantizer, preference, range);
        }
        FaceGridScan.Result best =
                FaceGridScan.scanPrimitive(
                        offsets,
                        (u, v) ->
                                BlockPlacementUtils.facePoint(
                                        client, target.support(), target.face(), u, v),
                        point -> PlacementAngleSolver.solve(eye, point, base, quantizer),
                        rotation ->
                                !preference.accepts(rotation, base)
                                        ? null
                                        : rays.traceFace(
                                                client,
                                                eye,
                                                rotation.yaw(),
                                                rotation.pitch(),
                                                range,
                                                target.support(),
                                                target.face()),
                        sample -> score(sample, base, preference),
                        Double.MAX_VALUE);
        return best == null
                ? null
                : new BlockAim(target, best.sample().rotation(), best.sample().hit());
    }

    private static BlockAim scanPreferred(
            PlacementRayPolicy rays,
            Minecraft client,
            BlockTarget target,
            Vec3 eye,
            Rotation base,
            double[] offsets,
            MouseAngleQuantizer.Adapter quantizer,
            Preference preference,
            double range) {
        FaceGridScan.Sample best = null;
        double bestPreference = Double.MAX_VALUE;
        double bestAngle = Double.MAX_VALUE;
        // Keep the same grid traversal and strict first-wins ties as the default scan.
        for (double u : offsets) {
            for (double v : offsets) {
                Vec3 point =
                        BlockPlacementUtils.facePoint(client, target.support(), target.face(), u, v);
                Rotation rotation = PlacementAngleSolver.solve(eye, point, base, quantizer);
                if (rotation == null || !preference.accepts(rotation, base)) continue;
                var hit =
                        rays.traceFace(client, eye, rotation.yaw(), rotation.pitch(), range,
                                target.support(), target.face());
                if (hit == null) continue;
                FaceGridScan.Sample sample = new FaceGridScan.Sample(u, v, point, rotation, hit);
                double preferred =
                        switch (preference.selection()) {
                            case NEAREST_PITCH -> Math.abs(rotation.pitch() - base.pitch());
                            case MID -> {
                                double y = hit.getLocation().y;
                                yield Math.abs(y - Math.floor(y) - .5D);
                            }
                            case DEFAULT -> 0;
                        };
                double angle = score(sample, base, preference);
                if (preferred < bestPreference
                        || preferred == bestPreference && angle < bestAngle) {
                    best = sample;
                    bestPreference = preferred;
                    bestAngle = angle;
                }
            }
        }
        return best == null ? null : new BlockAim(target, best.rotation(), best.hit());
    }

    public static double score(FaceGridScan.Sample sample, Rotation base) {
        return score(sample, base, Preference.DEFAULT);
    }

    private static double score(FaceGridScan.Sample sample, Rotation base, Preference preference) {
        double angleScore = preference.angleScore(sample.rotation(), base);
        double centerScore =
                (sample.u() - 0.5D) * (sample.u() - 0.5D)
                        + (sample.v() - 0.5D) * (sample.v() - 0.5D);
        return angleScore + centerScore * 0.01D;
    }
}
