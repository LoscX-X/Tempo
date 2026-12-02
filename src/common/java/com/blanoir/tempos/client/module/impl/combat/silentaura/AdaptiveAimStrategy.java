package com.blanoir.tempos.client.module.impl.combat.silentaura;

import com.blanoir.tempos.client.input.PhysicalInput;
import com.blanoir.tempos.client.manager.combat.CombatGeometry;
import com.blanoir.tempos.client.manager.rotation.MoveFix;
import com.blanoir.tempos.client.utils.combat.CombatReach;
import com.blanoir.tempos.client.utils.math.AngleMath;
import com.blanoir.tempos.client.utils.math.BoxGeometry;
import com.blanoir.tempos.client.utils.math.SeededNoise;
import com.blanoir.tempos.client.utils.math.Smoothing;
import com.blanoir.tempos.client.utils.prediction.AimPrediction;
import com.blanoir.tempos.client.utils.prediction.MotionPrediction;
import com.blanoir.tempos.client.utils.prediction.TrajectoryPrediction;
import com.blanoir.tempos.client.utils.raytrace.EntityRaycast;
import com.blanoir.tempos.client.utils.raytrace.LineOfSight;
import com.blanoir.tempos.client.utils.rotation.Rotation;
import com.blanoir.tempos.client.utils.rotation.aim.AimAngles;
import com.blanoir.tempos.client.utils.rotation.aim.AimParameters;
import com.blanoir.tempos.client.utils.rotation.aim.AimProfile;
import com.blanoir.tempos.client.utils.rotation.aim.AimState;
import com.blanoir.tempos.client.utils.rotation.aim.CenterAimPoints;
import com.blanoir.tempos.client.utils.rotation.aim.RayNearestPoint;
import com.blanoir.tempos.client.utils.rotation.aim.SeededMotionNoise;
import com.blanoir.tempos.client.utils.rotation.smooth.CubicRotationPath;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Optional local policies inside PredictiveAimSolver's existing geometry pipeline.
 * One controller owns one instance. Observations, schedules and noise advance at
 * most once per logical tick; frame integration never samples another random value.
 * No rotation leases, packets, attacks, model loading or remote input replay.
 */
final class AdaptiveAimStrategy {
    private final double[] errors = new double[20];
    private Object world;
    private LivingEntity trackedTarget;
    private int tick = Integer.MIN_VALUE;
    private int finishedTick = Integer.MIN_VALUE;
    private int scheduledTick = Integer.MIN_VALUE;
    private int nextScheduleTick = Integer.MIN_VALUE;
    private int correctionTick = Integer.MIN_VALUE;
    private int pauseUntilTick = Integer.MIN_VALUE;
    private int errorCursor;
    private int errorCount;
    private Vec3 expectedTarget;
    private Vec3 previousTarget;
    private Vec3 previousSelf;
    private Vec3 inputTravel = Vec3.ZERO;
    private boolean inputAvailable;
    private MotionPrediction selfPrediction = new MotionPrediction();
    private AdvancedAimSettings.Parameters settings;
    private double leadRetention = 1.0D;
    private double targetHorizon;
    private double selfHorizon;
    private double noiseTicks;
    private double noiseYaw;
    private double noisePitch;
    private double overshootYaw;
    private double overshootPitch;
    private Rotation smoothedGoal;
    private double trajectorySeconds;
    private double frameFractionSeconds;
    private Rotation curveStart;
    private Rotation curveEnd;
    private double curveStartedSeconds;
    private double curveDurationSeconds;
    private double curveYawTangent;
    private double curvePitchTangent;
    private double curveRebuildAfterTick;
    private int curvePlannedTick = Integer.MIN_VALUE;
    private int goalTick = Integer.MIN_VALUE;
    private Rotation previousGoal;
    private double goalYawPerTick;
    private double goalPitchPerTick;
    private int confirmedTick = Integer.MIN_VALUE;
    private float confirmedYaw;
    private float confirmedPitch;
    private int confirmedBaseTick = Integer.MIN_VALUE;
    private float confirmedBaseYaw;
    private float confirmedBasePitch;
    private double confirmedYawVelocity;
    private double confirmedPitchVelocity;

    void prepareTick(AimState state, AimParameters base, Minecraft client, LivingEntity target) {
        int currentTick = client.player.tickCount;
        if (world != client.level || trackedTarget != target || currentTick < tick
                || (tick != Integer.MIN_VALUE
                        && (long) currentTick - tick > base.motionPredictionParameters().maxObservationGapTicks())) {
            reset();
            state.prediction.reset();
            world = client.level;
            trackedTarget = target;
        }
        if (currentTick == tick) return;
        int elapsed = tick == Integer.MIN_VALUE ? 1 : (int) ((long) currentTick - tick);
        frameFractionSeconds = 0.0D;
        trajectorySeconds = currentTick / 20.0D;
        settings = AdvancedAimSettings.parameters();
        AdvancedAimSettings.Prediction prediction = settings.prediction();
        if (elapsed == 1 && expectedTarget != null) {
            errors[errorCursor] = target.position().distanceTo(expectedTarget);
            errorCursor = (errorCursor + 1) % errors.length;
            errorCount = Math.min(errors.length, errorCount + 1);
        } else {
            errorCursor = errorCount = 0;
        }
        double error = 0.0D;
        int samples = Math.min(errorCount, prediction.historyTicks());
        for (int sample = 0; sample < samples; sample++) {
            error += errors[(errorCursor - sample - 1 + errors.length) % errors.length];
        }
        double uncertainty = samples == 0 ? 0.0D : Math.clamp(error / samples / prediction.errorThreshold(), 0.0D, 1.0D);
        leadRetention = 1.0D - uncertainty * (1.0D - prediction.errorFallback());
        if (previousTarget != null
                && previousTarget.distanceTo(target.position()) > base.motionPredictionParameters().maxSpeed() * elapsed) {
            // The common MotionPrediction will discard the same discontinuity.
            // Do not retain an old curve, pause or error window across it.
            clearMotion();
            errorCursor = errorCount = 0;
            leadRetention = 0.0D;
            nextScheduleTick = Integer.MIN_VALUE;
        }
        previousTarget = target.position();
        MotionPrediction.Parameters selfParameters = responseParameters(base.motionPredictionParameters(), prediction.selfResponse());
        boolean selfHistoryValid = elapsed == 1 && previousSelf != null
                && previousSelf.distanceTo(client.player.position()) <= selfParameters.maxSpeed();
        if (!selfPrediction.parameters().equals(selfParameters)) {
            selfPrediction = new MotionPrediction(selfParameters);
            selfHistoryValid = false;
        }
        selfPrediction.observe(currentTick, client.player.position(), client.player.getDeltaMovement());
        previousSelf = client.player.position();

        inputTravel = Vec3.ZERO;
        inputAvailable = prediction.selfInput() && prediction.selfInputTicks() > 0.0D
                && selfHistoryValid && client.isWindowActive() && MoveFix.enabled()
                && client.player.onGround() && !client.player.isPassenger()
                && !client.player.isFallFlying() && !client.player.isInWater() && !client.player.isInLava()
                && !client.player.isUsingItem()
                && Math.hypot(client.player.getDeltaMovement().x, client.player.getDeltaMovement().z) <= 0.4D;
        if (inputAvailable) {
            // Physical keys are a known local snapshot in camera space. They are
            // not read from another entity or replayed through event handlers.
            Input input = new Input(
                    PhysicalInput.isGameplayKeyDown(client, client.options.keyUp),
                    PhysicalInput.isGameplayKeyDown(client, client.options.keyDown),
                    PhysicalInput.isGameplayKeyDown(client, client.options.keyLeft),
                    PhysicalInput.isGameplayKeyDown(client, client.options.keyRight),
                    PhysicalInput.isGameplayKeyDown(client, client.options.keyJump),
                    PhysicalInput.isGameplayKeyDown(client, client.options.keyShift),
                    PhysicalInput.isGameplayKeyDown(client, client.options.keySprint));
            inputAvailable = !input.jump();
            if (inputAvailable) {
                inputTravel = TrajectoryPrediction.knownInputHorizontalPosition(
                                client, client.player, input, client.player.getYRot(),
                                selfPrediction.velocity(), prediction.selfInputTicks())
                        .subtract(client.player.position());
            }
        }

        AdvancedAimSettings.Noise noise = settings.noise();
        noiseTicks += elapsed * Math.clamp(base.jitterSpeed(), .1D, 3.0D);
        double phase = noiseTicks / noise.periodTicks();
        double coherentBlend = 1.0D - noise.sineBlend();
        double seedPhase = SeededNoise.seededSigned(0L, state.motionSeed) * Math.PI;
        double yawSample = SeededMotionNoise.sample(phase, state.motionSeed) * coherentBlend
                + Math.sin(phase * Math.PI * 2.0D + seedPhase) * noise.sineBlend();
        double pitchSample = SeededMotionNoise.sample(phase * .83D, state.motionSeed ^ 0x94D049BB133111EBL) * coherentBlend
                + Math.sin(phase * Math.PI * 2.0D * .73D - seedPhase) * noise.sineBlend();
        double noiseBlend = 1.0D - Math.exp(-elapsed / noise.responseTicks());
        noiseYaw += (yawSample - noiseYaw) * noiseBlend;
        noisePitch += (pitchSample - noisePitch) * noiseBlend;
        AdvancedAimSettings.Correction correction = settings.correction();
        if (currentTick >= pauseUntilTick && correction.pauseTicks() > 0
                && correction.pauseChance() > 0.0D
                && unitSample(currentTick, state.motionSeed ^ 0xBF58476D1CE4E5B9L) < correction.pauseChance()) {
            pauseUntilTick = currentTick + correction.pauseTicks();
        }
        tick = currentTick;
    }

    MotionPrediction.Parameters targetParameters(MotionPrediction.Parameters base) {
        return responseParameters(base, settings.prediction().targetResponse());
    }

    void finishObservation(AimState state, LivingEntity target) {
        if (finishedTick == tick) return;
        Vec3 forecast = state.prediction.displacement(1.0D);
        double verticalScale = state.prediction.parameters().verticalScale();
        double vertical = verticalScale > 1.0E-6D ? forecast.y / verticalScale : state.prediction.velocity().y;
        expectedTarget = target.position().add(forecast.x, vertical, forecast.z);
        finishedTick = tick;
    }

    /** Called only by the Runtime's observed outgoing movement-packet path. */
    void confirmSent(int currentTick, float yaw, float pitch) {
        if (settings == null) return;
        if (currentTick != confirmedTick) {
            // Keep the preceding sending tick's LAST actual angle as a fixed
            // baseline. Further sends in this tick replace the current endpoint;
            // they neither disappear nor create a zero-duration velocity sample.
            confirmedBaseTick = confirmedTick;
            confirmedBaseYaw = confirmedYaw;
            confirmedBasePitch = confirmedPitch;
        }
        long elapsed = (long) currentTick - confirmedBaseTick;
        if (confirmedBaseTick == Integer.MIN_VALUE || elapsed <= 0L || elapsed > 5L) {
            confirmedYawVelocity = confirmedPitchVelocity = 0.0D;
        } else {
            confirmedYawVelocity = AngleMath.wrappedAngleDifference(confirmedBaseYaw, yaw) * 20.0D / elapsed;
            confirmedPitchVelocity = (pitch - confirmedBasePitch) * 20.0D / elapsed;
        }
        confirmedTick = currentTick;
        confirmedYaw = yaw;
        confirmedPitch = pitch;
    }

    Vec3 localVelocity() {
        return selfPrediction.velocity();
    }

    Vec3 selectPoint(
            AimState state, AimProfile profile, AimParameters base, Minecraft client,
            LivingEntity target, Vec3 anchor, boolean lowerBodyFallback) {
        if (lowerBodyFallback) return anchor;
        Vec3 eye = client.player.getEyePosition();
        AABB box = target.getBoundingBox();
        SilentAuraRuntime.SentRotation sent = SilentAuraRuntime.sentRotation();
        Vec3 referenceLook = sent.valid() && sent.targetId() == target.getId()
                ? sent.look() : Vec3.directionFromRotation(state.pitch, state.yaw);
        if (profile.lock() && sent.valid() && sent.targetId() == target.getId()) {
            double range = CombatReach.entityInteractionRange(client, SilentAuraConfig.aimRange());
            if (range > 0.0D && CombatGeometry.traceEntity(client, eye, referenceLook, range, target, base.throughBlocks())
                    == EntityRaycast.EntityRayState.HIT) {
                // Upstream selected the retained packet-domain ray. Weights and
                // positional lead must not replace that currently valid anchor.
                return anchor;
            }
        }
        Vec3 predicted = predictedPoint(state, profile, base, client, target, anchor);
        AdvancedAimSettings.Points weights = settings.points();
        Vec3 center = CenterAimPoints.centerTrackingPoint(eye, box);
        Vec3 nearest = BoxGeometry.closestPoint(eye, box);
        Vec3 ray = weights.rayYaw() > 0.0D || weights.rayPitch() > 0.0D
                ? RayNearestPoint.closest(box, eye, referenceLook, eye.distanceTo(box.getCenter()) + 2.0D) : anchor;
        double horizontalWeight = weights.anchorYaw() + weights.centerYaw() + weights.nearestYaw() + weights.rayYaw() + weights.predictedYaw();
        double verticalWeight = weights.anchorPitch() + weights.centerPitch() + weights.nearestPitch() + weights.rayPitch() + weights.predictedPitch();
        if (weights.angularMix()) {
            return angularPoint(eye, box, anchor, center, nearest, ray, predicted, weights,
                    horizontalWeight, verticalWeight);
        }
        Vec3 horizontal = horizontalWeight == 0.0D ? anchor
                : anchor.scale(weights.anchorYaw()).add(center.scale(weights.centerYaw()))
                        .add(nearest.scale(weights.nearestYaw())).add(ray.scale(weights.rayYaw()))
                        .add(predicted.scale(weights.predictedYaw())).scale(1.0D / horizontalWeight);
        double vertical = verticalWeight == 0.0D ? anchor.y
                : (anchor.y * weights.anchorPitch() + center.y * weights.centerPitch()
                        + nearest.y * weights.nearestPitch() + ray.y * weights.rayPitch()
                        + predicted.y * weights.predictedPitch()) / verticalWeight;
        // The caller clamps this mixed candidate and rechecks its live visibility.
        return new Vec3(horizontal.x, vertical, horizontal.z);
    }

    private static Vec3 angularPoint(
            Vec3 eye, AABB box, Vec3 anchor, Vec3 center, Vec3 nearest, Vec3 ray, Vec3 predicted,
            AdvancedAimSettings.Points weights, double horizontalWeight, double verticalWeight) {
        if (box.contains(eye)) return anchor;
        Rotation anchorAngle = AimAngles.rotationTo(eye, anchor);
        Rotation centerAngle = AimAngles.rotationTo(eye, center);
        Rotation nearestAngle = AimAngles.rotationTo(eye, nearest);
        Rotation rayAngle = AimAngles.rotationTo(eye, ray);
        Rotation predictedAngle = AimAngles.rotationTo(eye, predicted);
        double yaw = anchorAngle.yaw();
        if (horizontalWeight > 0.0D) {
            yaw += (AngleMath.wrappedAngleDifference(anchorAngle.yaw(), centerAngle.yaw()) * weights.centerYaw()
                    + AngleMath.wrappedAngleDifference(anchorAngle.yaw(), nearestAngle.yaw()) * weights.nearestYaw()
                    + AngleMath.wrappedAngleDifference(anchorAngle.yaw(), rayAngle.yaw()) * weights.rayYaw()
                    + AngleMath.wrappedAngleDifference(anchorAngle.yaw(), predictedAngle.yaw()) * weights.predictedYaw())
                    / horizontalWeight;
        }
        double pitch = verticalWeight == 0.0D ? anchorAngle.pitch()
                : (anchorAngle.pitch() * weights.anchorPitch() + centerAngle.pitch() * weights.centerPitch()
                        + nearestAngle.pitch() * weights.nearestPitch() + rayAngle.pitch() * weights.rayPitch()
                        + predictedAngle.pitch() * weights.predictedPitch()) / verticalWeight;
        if (!Double.isFinite(yaw) || !Double.isFinite(pitch)) return anchor;
        double length = eye.distanceTo(box.getCenter()) + box.getXsize() + box.getYsize() + box.getZsize() + 1.0D;
        if (!Double.isFinite(length)) return anchor;
        Vec3 end = eye.add(Vec3.directionFromRotation((float) pitch, (float) yaw).scale(length));
        var hit = box.clip(eye, end);
        if (hit.isEmpty()) return anchor;
        Vec3 point = hit.get();
        // Return real current-box geometry, never a distant virtual aim point.
        // The caller still owns its existing body clamp and live visibility test.
        return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z) ? point : anchor;
    }

    private Vec3 predictedPoint(
            AimState state, AimProfile profile, AimParameters base, Minecraft client,
            LivingEntity target, Vec3 anchor) {
        double baseLead = base.predictionLead() * base.prediction() * (profile.lock() ? 1.15D : .85D);
        if (baseLead <= 0.0D) return anchor;
        if (scheduledTick != tick && tick >= nextScheduleTick) {
            Rotation bearing = AimAngles.rotationTo(client.player.getEyePosition(), anchor);
            double horizon = AimPrediction.turnLookaheadTicks(
                    baseLead, AngleMath.wrappedAngleDifference(state.yaw, bearing.yaw()),
                    profile.maxYawSpeed() / 20.0D, profile.response(base.smooth()) / 20.0D,
                    state.prediction.parameters().maxHorizonTicks());
            targetHorizon = Math.clamp(horizon + settings.prediction().lookaheadTicks(), 0.0D, state.prediction.parameters().maxHorizonTicks());
            selfHorizon = horizon;
            double interval = settings.prediction().reactionMin()
                    + (settings.prediction().reactionMax() - settings.prediction().reactionMin())
                            * unitSample(tick, state.motionSeed ^ 0xD1B54A32D192ED03L);
            nextScheduleTick = tick + Math.max(1, (int) Math.ceil(interval));
            scheduledTick = tick;
        }
        Vec3 selfTravel = selfPrediction.displacement(selfHorizon);
        if (inputAvailable && selfHorizon > 0.0D) {
            double window = Math.min(selfHorizon, settings.prediction().selfInputTicks());
            Vec3 observedWindow = selfPrediction.displacement(window);
            Vec3 knownWindow = inputTravel.scale(window / settings.prediction().selfInputTicks());
            selfTravel = selfTravel.add(
                    (knownWindow.x - observedWindow.x) * settings.prediction().selfInputWeight(), 0.0D,
                    (knownWindow.z - observedWindow.z) * settings.prediction().selfInputWeight());
        }
        Vec3 targetTravel = state.prediction.displacement(targetHorizon);
        Vec3 relative = targetTravel.subtract(selfTravel.x, 0.0D, selfTravel.z).scale(leadRetention);
        return AimPrediction.clampedLead(anchor, relative, target.getBoundingBox());
    }

    void step(
            AimState state, AimProfile profile, AimParameters base, Minecraft client,
            LivingEntity target, Rotation desired, double rawDelta, double response,
            double yawAccelerationScale, double pitchAccelerationScale, boolean lowerBodyFallback) {
        double delta = Math.clamp(rawDelta, 0.0D, .05D);
        if (delta <= 0.0D) return;
        // Tick time owns curve phase. Render time only interpolates within the
        // current tick, so a multi-tick frame cannot stretch a duration in ticks
        // into several seconds of capped integration steps.
        frameFractionSeconds = Math.min(.05D, frameFractionSeconds + delta);
        trajectorySeconds = tick / 20.0D + frameFractionSeconds;
        Vec3 eye = client.player.getEyePosition();
        AABB box = target.getBoundingBox();
        AdvancedAimSettings.Correction correction = settings.correction();
        Rotation current = new Rotation(state.yaw, state.pitch);
        if (tick < pauseUntilTick) {
            // A pause is allowed only while this exact current ray still reaches
            // the live target. Leaving the box or losing visibility cancels it now.
            if (!lowerBodyFallback && validRotation(client, eye, box, current, base.throughBlocks())) {
                state.yawVelocity = state.pitchVelocity = 0.0F;
                curveStart = curveEnd = null;
                return;
            }
            pauseUntilTick = Integer.MIN_VALUE;
        }
        double remaining = AngleMath.angularDistance(state.yaw, state.pitch, desired);
        if (correctionTick != tick) {
            double overshootBlend = 1.0D - Math.exp(-correction.rate());
            double nearGoal = Math.clamp(1.0D - remaining / 8.0D, 0.0D, 1.0D);
            double yawMiss = recentConfirmation() ? Math.clamp(confirmedYawVelocity * .025D * correction.overshoot() * nearGoal, -correction.overshootDegrees(), correction.overshootDegrees()) : 0.0D;
            double pitchMiss = recentConfirmation() ? Math.clamp(confirmedPitchVelocity * .025D * correction.overshoot() * nearGoal, -correction.overshootDegrees(), correction.overshootDegrees()) : 0.0D;
            overshootYaw += (yawMiss - overshootYaw) * overshootBlend;
            overshootPitch += (pitchMiss - overshootPitch) * overshootBlend;
            correctionTick = tick;
        }
        // Smooth and observe only the geometric goal. Output jitter/overshoot
        // below must never become a measured target angular trend on the next tick.
        if (smoothedGoal == null || correction.smoothingTicks() == 0.0D || lowerBodyFallback
                || !validRotation(client, eye, box, smoothedGoal, base.throughBlocks())) {
            smoothedGoal = desired;
        } else {
            double blend = Smoothing.exponentialResponse(20.0D * correction.rate() / correction.smoothingTicks(), delta);
            smoothedGoal = new Rotation(
                    (float) (smoothedGoal.yaw() + AngleMath.wrappedAngleDifference(smoothedGoal.yaw(), desired.yaw()) * blend),
                    (float) (smoothedGoal.pitch() + (desired.pitch() - smoothedGoal.pitch()) * blend));
            if (!validRotation(client, eye, box, smoothedGoal, base.throughBlocks())) smoothedGoal = desired;
        }
        boolean curve = settings.trajectory() == AdvancedAimSettings.Trajectory.CURVE && !lowerBodyFallback;
        Rotation goal = curve ? curveRotation(state, profile, base, client, target, smoothedGoal, response) : smoothedGoal;
        if (!lowerBodyFallback) {
            double settle = Math.clamp(1.0D - remaining / 2.2D, 0.0D, 1.0D);
            double settledScale = profile.lock() ? .28D : .28D + settle * base.settledJitter();
            double jitter = base.jitter() == 0.0D ? 0.0D : state.noiseStrength;
            double amplitude = 2.0D * jitter * profile.jitterScale()
                    * Math.max(settledScale, state.pathJitterBlend);
            AdvancedAimSettings.Noise noise = settings.noise();
            double yawNoise = noiseYaw * amplitude;
            double pitchNoise = profile.lock() || noise.balancePitch() ? noisePitch * amplitude * .65D : 0.0D;
            if (noise.yawScale() != 1.0D) yawNoise *= noise.yawScale();
            if (noise.pitchScale() != 1.0D) pitchNoise *= noise.pitchScale();
            if (noise.nearTargetFade() > 0.0D) {
                double near = 1.0D - Math.clamp(remaining / noise.nearTargetDegrees(), 0.0D, 1.0D);
                double retained = 1.0D - noise.nearTargetFade() * near;
                yawNoise *= retained;
                pitchNoise *= retained;
            }
            Rotation noisy = new Rotation(
                    (float) (goal.yaw() + yawNoise + overshootYaw),
                    (float) Math.clamp(goal.pitch() + pitchNoise + overshootPitch, -90.0D, 90.0D));
            if (amplitude > 0.0D || Math.abs(overshootYaw) + Math.abs(overshootPitch) > 1.0E-6D) {
                goal = validRotation(client, eye, box, noisy, base.throughBlocks()) ? noisy : goal;
            }
        }
        AdvancedAimSettings.Motion motion = settings.motion();
        double yawError = AngleMath.wrappedAngleDifference(state.yaw, goal.yaw());
        double pitchError = goal.pitch() - state.pitch;
        double yawSpeed = profile.maxYawSpeed() * motion.yawSpeedScale();
        double pitchSpeed = profile.maxPitchSpeed() * motion.pitchSpeedScale();
        boolean starting = Math.hypot(state.yawVelocity, state.pitchVelocity) < Math.hypot(yawSpeed, pitchSpeed) * .25D;
        double start = remaining >= motion.largeAngle() && starting ? motion.startBoost() : 1.0D;
        double yawAcceleration = motion.yawAcceleration() * yawAccelerationScale * start;
        double pitchAcceleration = motion.pitchAcceleration() * pitchAccelerationScale * start;
        if (motion.integrationSteps() != 1 || motion.axisCoordination() != 0.0D
                || motion.reverseBrakingScale() != 1.0D) {
            integrateSteps(state, goal, curve, delta, response * correction.rate(),
                    state.yawFeedForward * leadRetention, yawSpeed, pitchSpeed,
                    yawAcceleration, pitchAcceleration, motion);
            return;
        }
        // Compatibility branch: preserve the first-pass formula and operation
        // order when all three optional integration controls have their defaults.
        double yawRate = curve ? yawError / delta : yawError * response * correction.rate() + state.yawFeedForward * leadRetention;
        double pitchRate = curve ? pitchError / delta : pitchError * response * correction.rate();
        double nextYawVelocity = nextVelocity(state.yawVelocity, yawRate, yawError, yawSpeed, yawAcceleration, motion.approachBraking(), delta);
        double nextPitchVelocity = nextVelocity(state.pitchVelocity, pitchRate, pitchError, pitchSpeed, pitchAcceleration, motion.approachBraking(), delta);
        double yawStep = (state.yawVelocity + nextYawVelocity) * .5D * delta;
        double pitchStep = (state.pitchVelocity + nextPitchVelocity) * .5D * delta;
        if (yawStep * yawError > 0.0D && Math.abs(yawStep) > Math.abs(yawError)) yawStep = yawError;
        if (pitchStep * pitchError > 0.0D && Math.abs(pitchStep) > Math.abs(pitchError)) pitchStep = pitchError;
        state.yaw += (float) yawStep;
        state.pitch = (float) Math.clamp(state.pitch + pitchStep, -90.0D, 90.0D);
        state.yawVelocity = (float) nextYawVelocity;
        state.pitchVelocity = (float) nextPitchVelocity;
    }

    /** Integrates one already-sampled frame goal; no clocks, curves or random draws here. */
    private static void integrateSteps(
            AimState state, Rotation goal, boolean curve, double delta, double response,
            double feedForward, double yawSpeed, double pitchSpeed,
            double yawAcceleration, double pitchAcceleration, AdvancedAimSettings.Motion motion) {
        int steps = motion.integrationSteps();
        double subDelta = delta / steps;
        boolean yawArrived = false;
        boolean pitchArrived = false;
        for (int step = 0; step < steps; step++) {
            double yawError = AngleMath.wrappedAngleDifference(state.yaw, goal.yaw());
            double pitchError = goal.pitch() - state.pitch;
            // Hold an axis for the rest of this sampled frame once it arrives.
            // One float ULP also covers residue from adding a clamped angle step;
            // feed-forward must not restart that axis on a later substep.
            yawArrived |= atSampledGoal(state.yaw, goal.yaw(), yawError);
            pitchArrived |= atSampledGoal(state.pitch, goal.pitch(), pitchError);
            double remainingSeconds = delta - step * subDelta;
            double yawRate = yawArrived ? 0.0D
                    : curve ? yawError / remainingSeconds : yawError * response + feedForward;
            double pitchRate = pitchArrived ? 0.0D
                    : curve ? pitchError / remainingSeconds : pitchError * response;
            yawRate = limitedRate(yawRate, yawError, yawSpeed, yawAcceleration, motion.approachBraking());
            pitchRate = limitedRate(pitchRate, pitchError, pitchSpeed, pitchAcceleration, motion.approachBraking());
            if (motion.axisCoordination() > 0.0D
                    && coordinatingAxis(yawError, yawRate, state.yawVelocity)
                    && coordinatingAxis(pitchError, pitchRate, state.pitchVelocity)) {
                double commonTime = Math.max(Math.abs(yawError / yawRate), Math.abs(pitchError / pitchRate));
                double coordinatedYaw = Math.copySign(Math.min(Math.abs(yawRate), Math.abs(yawError) / commonTime), yawError);
                double coordinatedPitch = Math.copySign(Math.min(Math.abs(pitchRate), Math.abs(pitchError) / commonTime), pitchError);
                // Only shrink the faster axis's already-bounded requested rate.
                yawRate += (coordinatedYaw - yawRate) * motion.axisCoordination();
                pitchRate += (coordinatedPitch - pitchRate) * motion.axisCoordination();
            }
            AxisMotion yaw = yawArrived ? new AxisMotion(0.0D, 0.0D) : stopAtGoal(
                    integrateAxis(state.yawVelocity, yawRate, yawAcceleration, motion.reverseBrakingScale(), subDelta),
                    yawError, yawRate);
            AxisMotion pitch = pitchArrived ? new AxisMotion(0.0D, 0.0D) : stopAtGoal(
                    integrateAxis(state.pitchVelocity, pitchRate, pitchAcceleration, motion.reverseBrakingScale(), subDelta),
                    pitchError, pitchRate);
            yawArrived |= yaw.step() == yawError;
            pitchArrived |= pitch.step() == pitchError;
            state.yaw += (float) yaw.step();
            double nextPitch = state.pitch + pitch.step();
            double boundedPitch = Math.clamp(nextPitch, -90.0D, 90.0D);
            state.pitch = (float) boundedPitch;
            state.yawVelocity = yawArrived ? 0.0F : (float) yaw.velocity();
            state.pitchVelocity = pitchArrived || nextPitch != boundedPitch ? 0.0F : (float) pitch.velocity();
        }
    }

    private static boolean atSampledGoal(float current, float goal, double error) {
        return Math.abs(error) <= Math.max(Math.ulp(current), Math.ulp(goal));
    }

    private static boolean coordinatingAxis(double error, double rate, double velocity) {
        return Math.abs(error) > 0.075D && Math.abs(rate) > 1.0E-6D
                && error * rate > 0.0D && error * velocity >= 0.0D;
    }

    private static double limitedRate(double wanted, double error, double speed, double acceleration, double braking) {
        double stopSpeed = Math.sqrt(2.0D * acceleration * Math.abs(error));
        double cap = speed * (1.0D - braking) + Math.min(speed, stopSpeed) * braking;
        return Math.clamp(wanted, -cap, cap);
    }

    private static AxisMotion integrateAxis(double current, double wanted, double acceleration, double reverseScale, double delta) {
        if (current * wanted < 0.0D && reverseScale != 1.0D) {
            double brakingAcceleration = acceleration * reverseScale;
            double stopSeconds = Math.abs(current) / brakingAcceleration;
            double brakingSeconds = Math.min(delta, stopSeconds);
            double stopped = delta >= stopSeconds ? 0.0D
                    : Math.copySign(Math.max(0.0D, Math.abs(current) - brakingAcceleration * brakingSeconds), current);
            double brakingStep = (current + stopped) * .5D * brakingSeconds;
            if (delta <= stopSeconds) return new AxisMotion(stopped, brakingStep);
            // The reverse multiplier ends at zero. Only the original base
            // acceleration may create velocity in the new direction.
            AxisMotion accelerated = accelerate(0.0D, wanted, acceleration, delta - stopSeconds);
            return new AxisMotion(accelerated.velocity(), brakingStep + accelerated.step());
        }
        return accelerate(current, wanted, acceleration, delta);
    }

    private static AxisMotion accelerate(double current, double wanted, double acceleration, double delta) {
        double difference = wanted - current;
        double secondsToRate = Math.abs(difference) / acceleration;
        double rampSeconds = Math.min(delta, secondsToRate);
        double next = current + Math.copySign(acceleration * rampSeconds, difference);
        if (secondsToRate <= delta) next = wanted;
        double step = (current + next) * .5D * rampSeconds + next * (delta - rampSeconds);
        return new AxisMotion(next, step);
    }

    private static AxisMotion stopAtGoal(AxisMotion motion, double error, double rate) {
        if (Math.abs(error) <= 1.0E-9D && Math.abs(rate) <= 1.0E-9D) return new AxisMotion(0.0D, 0.0D);
        if (motion.step() * error > 0.0D && Math.abs(motion.step()) >= Math.abs(error)) {
            // A clamped position must not carry forward velocity into the next
            // substep/frame. Actual packet braking remains in its own planner.
            return new AxisMotion(0.0D, error);
        }
        return motion;
    }

    private record AxisMotion(double velocity, double step) {}

    private Rotation curveRotation(
            AimState state, AimProfile profile, AimParameters base, Minecraft client,
            LivingEntity target, Rotation desired, double response) {
        AdvancedAimSettings.Curve curve = settings.curve();
        if (goalTick != tick) {
            if (previousGoal != null && goalTick != Integer.MIN_VALUE) {
                double elapsed = (long) tick - goalTick;
                goalYawPerTick = Math.clamp(AngleMath.wrappedAngleDifference(previousGoal.yaw(), desired.yaw()) / elapsed, -profile.maxYawSpeed() / 20.0D, profile.maxYawSpeed() / 20.0D);
                goalPitchPerTick = Math.clamp((desired.pitch() - previousGoal.pitch()) / elapsed, -profile.maxPitchSpeed() / 20.0D, profile.maxPitchSpeed() / 20.0D);
            }
            previousGoal = desired;
            goalTick = tick;
        }
        Rotation endpoint = new Rotation(
                (float) (state.yaw + AngleMath.wrappedAngleDifference(state.yaw, desired.yaw()) + goalYawPerTick * curve.lookaheadTicks() * leadRetention),
                (float) Math.clamp(desired.pitch() + goalPitchPerTick * curve.lookaheadTicks() * leadRetention, -90.0D, 90.0D));
        if (!validRotation(client, client.player.getEyePosition(), target.getBoundingBox(), endpoint, base.throughBlocks())) {
            endpoint = new Rotation(state.yaw + AngleMath.wrappedAngleDifference(state.yaw, desired.yaw()), desired.pitch());
        }
        boolean expired = curveEnd == null || trajectorySeconds >= curveStartedSeconds + curveDurationSeconds;
        boolean stale = curveEnd != null && !validRotation(client, client.player.getEyePosition(), target.getBoundingBox(), curveEnd, base.throughBlocks());
        if (stale && curvePlannedTick == tick) {
            // Geometry may change between renders of one tick. Recover the live
            // goal without advancing a second curve-planning phase in that tick.
            return desired;
        }
        boolean changed = curveEnd != null && AngleMath.angularDistance(curveEnd.yaw(), curveEnd.pitch(), endpoint) >= curve.rebuildDegrees();
        Rotation progressed = curveStart == null || curveEnd == null
                ? new Rotation(state.yaw, state.pitch)
                : CubicRotationPath.sample(curveStart, curveEnd, curveYawTangent, curvePitchTangent,
                        (trajectorySeconds - curveStartedSeconds) / curveDurationSeconds, curve.bend(), curve.braking());
        if (curveStart == null || (curvePlannedTick != tick
                && (stale || expired || (changed && tick >= curveRebuildAfterTick)))) {
            // Consume the old curve's progressed sample (its endpoint when
            // expired) before rebuilding. Repeated short curves or moving
            // goals must not keep returning the unadvanced controller angle.
            // Invalid old geometry yields the live goal, still only as a
            // candidate for the acceleration/packet budgets below.
            curveStart = stale ? endpoint : progressed;
            curveEnd = new Rotation(
                    curveStart.yaw() + AngleMath.wrappedAngleDifference(curveStart.yaw(), endpoint.yaw()),
                    endpoint.pitch());
            // Shape supplies a position; the acceleration integrator below only
            // enforces budgets, rather than applying a second pursuit response.
            curveDurationSeconds = curve.durationTicks() / 20.0D
                    * profile.response(.58D) / Math.max(1.0D, response * settings.correction().rate());
            curveYawTangent = recentConfirmation() ? confirmedYawVelocity * curveDurationSeconds : 0.0D;
            curvePitchTangent = recentConfirmation() ? confirmedPitchVelocity * curveDurationSeconds : 0.0D;
            curveStartedSeconds = trajectorySeconds;
            curveRebuildAfterTick = tick + curve.reactionTicks();
            curvePlannedTick = tick;
        }
        return CubicRotationPath.sample(curveStart, curveEnd, curveYawTangent, curvePitchTangent,
                (trajectorySeconds - curveStartedSeconds) / curveDurationSeconds, curve.bend(), curve.braking());
    }

    private static double nextVelocity(double current, double wanted, double error, double speed, double acceleration, double braking, double delta) {
        double stopSpeed = Math.sqrt(2.0D * acceleration * Math.abs(error));
        double cap = speed * (1.0D - braking) + Math.min(speed, stopSpeed) * braking;
        double limited = Math.clamp(wanted, -cap, cap);
        return current + Math.clamp(limited - current, -acceleration * delta, acceleration * delta);
    }

    private static boolean validRotation(Minecraft client, Vec3 eye, AABB box, Rotation rotation, boolean throughBlocks) {
        if (box.contains(eye)) return true;
        double length = eye.distanceTo(box.getCenter()) + box.getXsize() + box.getYsize() + box.getZsize() + 1.0D;
        var hit = box.clip(eye, eye.add(Vec3.directionFromRotation(rotation.pitch(), rotation.yaw()).scale(length)));
        return hit.isPresent() && LineOfSight.canRayTraceTo(client, eye, hit.get(), throughBlocks);
    }

    private static MotionPrediction.Parameters responseParameters(MotionPrediction.Parameters base, double scale) {
        return new MotionPrediction.Parameters(base.maxSpeed(), base.maxAcceleration(), base.maxHorizonTicks(),
                base.verticalScale(), base.minResponseTicks() * scale, base.maxResponseTicks() * scale,
                base.maxTurnRateDegreesPerTick(), base.maxTurnAngleDegrees(), base.maxObservationGapTicks());
    }

    private static double unitSample(long index, long seed) {
        return (SeededNoise.seededSigned(index, seed) + 1.0D) * .5D;
    }

    private boolean recentConfirmation() {
        long age = (long) tick - confirmedTick;
        return confirmedTick != Integer.MIN_VALUE && age >= 0L && age <= 5L;
    }

    /** Crossing keeps the original solver's safe corridor; resume from its real exit rotation. */
    void clearMotion() {
        curveStart = curveEnd = smoothedGoal = previousGoal = null;
        curvePlannedTick = goalTick = correctionTick = Integer.MIN_VALUE;
        goalYawPerTick = goalPitchPerTick = overshootYaw = overshootPitch = 0.0D;
        pauseUntilTick = Integer.MIN_VALUE;
    }

    void reset() {
        world = null;
        trackedTarget = null;
        tick = finishedTick = scheduledTick = nextScheduleTick = Integer.MIN_VALUE;
        errorCursor = errorCount = 0;
        expectedTarget = previousTarget = previousSelf = null;
        inputTravel = Vec3.ZERO;
        inputAvailable = false;
        selfPrediction.reset();
        confirmedTick = Integer.MIN_VALUE;
        confirmedBaseTick = Integer.MIN_VALUE;
        confirmedYaw = confirmedPitch = 0.0F;
        confirmedBaseYaw = confirmedBasePitch = 0.0F;
        confirmedYawVelocity = confirmedPitchVelocity = 0.0D;
        settings = null;
        targetHorizon = selfHorizon = noiseTicks = noiseYaw = noisePitch = trajectorySeconds = frameFractionSeconds = 0.0D;
        leadRetention = 1.0D;
        clearMotion();
    }
}
