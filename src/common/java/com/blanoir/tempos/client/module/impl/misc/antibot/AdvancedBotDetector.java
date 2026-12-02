package com.blanoir.tempos.client.module.impl.misc.antibot;

/** One reversible evidence model per observed player, using only sampled client facts. */
final class AdvancedBotDetector {
    private int observedTicks;
    private int suspiciousTicks;
    private int missingProfileTicks;
    private int historyTicks;
    private boolean seenGrounded;
    private boolean seenSwung;
    private boolean seenHeldItem;
    private boolean seenArmor;
    private boolean bot;

    void observe(Facts facts, AntiBotSettings.Policy policy) {
        missingProfileTicks =
                facts.missingProfile()
                        ? Math.min(policy.missingProfileTicks(), missingProfileTicks + 1)
                        : 0;
        observedTicks = Math.min(policy.observationTicks(), observedTicks + 1);
        seenGrounded |= facts.onGround();
        seenSwung |= facts.swinging();
        seenHeldItem |= facts.holdingItem();
        seenArmor |= facts.wearingArmor();
        if (facts.historyQualified()) {
            historyTicks = Math.min(policy.historyObservationTicks(), historyTicks + 1);
        }
        // Short-lived conflicting identities still need consecutive observations, but
        // must not wait for the ordinary entity-age grace period.
        boolean fastEvidence =
                policy.nonFinitePitch() && !Float.isFinite(facts.pitch())
                        || policy.conflictingIdentity()
                                && facts.missingProfile() && facts.duplicateName();
        if (!fastEvidence
                && (observedTicks < policy.observationTicks()
                        || facts.age() < policy.observationTicks())) {
            suspiciousTicks = 0;
            bot = false;
            return;
        }
        suspiciousTicks =
                (fastEvidence || hasCorroboratedEvidence(facts, policy)
                                || hasOptionalEvidence(facts, policy))
                        ? Math.min(policy.confirmationTicks(), suspiciousTicks + 1)
                        : 0;
        bot = suspiciousTicks >= policy.confirmationTicks();
    }

    boolean isBot() {
        return bot;
    }

    private boolean hasCorroboratedEvidence(Facts facts, AntiBotSettings.Policy policy) {
        if (!policy.corroboratedPitch()) return false;
        // Equivalent angles and one packed-rotation step must not reject a player.
        float pitch = facts.pitch() % 360.0F;
        if (pitch >= 180.0F) pitch -= 360.0F;
        if (pitch < -180.0F) pitch += 360.0F;
        boolean illegalPitch = Math.abs(pitch) > 90.0 + policy.pitchTolerance();
        boolean missingProfile = missingProfileTicks >= policy.missingProfileTicks();

        // Missing player info alone is ambiguous. Rotation needs an independent signal;
        // ordinary skin, latency and stair movement must not add up to a rejected target.
        return illegalPitch
                && (missingProfile || facts.invalidGroundVl() >= policy.groundViolationThreshold());
    }

    private boolean hasOptionalEvidence(Facts facts, AntiBotSettings.Policy policy) {
        if (policy.missingTab() && missingProfileTicks >= policy.missingProfileTicks()
                || policy.zeroPing() && facts.zeroPing()
                || policy.noTeam() && facts.noTeam()
                || policy.invalidName() && facts.invalidProfileName()) return true;
        if (!facts.historyQualified() || historyTicks < policy.historyObservationTicks()) return false;
        return policy.neverGrounded() && !seenGrounded
                || policy.neverSwung() && !seenSwung
                || policy.neverHeldItem() && !seenHeldItem
                || policy.neverWoreArmor() && !seenArmor;
    }

    record Facts(
            int age,
            float pitch,
            int invalidGroundVl,
            boolean missingProfile,
            boolean duplicateName,
            boolean zeroPing,
            boolean noTeam,
            boolean invalidProfileName,
            boolean onGround,
            boolean swinging,
            boolean holdingItem,
            boolean wearingArmor,
            boolean historyQualified) {}
}
