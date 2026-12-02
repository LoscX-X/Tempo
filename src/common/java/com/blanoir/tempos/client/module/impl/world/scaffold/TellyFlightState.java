package com.blanoir.tempos.client.module.impl.world.scaffold;

/** Ordinary Telly flight phases and aim eligibility; never stores a placement hit. */
final class TellyFlightState {
    private int placementDeadline = Integer.MAX_VALUE;
    private boolean rotationStarted;
    private int lastLegalAimTick = Integer.MIN_VALUE;

    int deadline(int proposed) {
        placementDeadline = Math.min(placementDeadline, Math.max(0, proposed));
        return placementDeadline;
    }

    boolean waitingForRotation(int airTicks, boolean earlyRotation, int rotationDelay) {
        if (airTicks >= TellyTiming.rotationStartTick(earlyRotation, rotationDelay, placementDeadline)) {
            rotationStarted = true;
        }
        return !rotationStarted;
    }

    void legalAim(int tick) {
        lastLegalAimTick = tick;
    }

    boolean holdsAim(int tick, int holdTicks) {
        if (holdTicks <= 0 || lastLegalAimTick == Integer.MIN_VALUE) return false;
        long age = (long) tick - lastLegalAimTick;
        return age >= 0 && age <= holdTicks;
    }

    void clearAim() {
        lastLegalAimTick = Integer.MIN_VALUE;
    }

    void reset() {
        placementDeadline = Integer.MAX_VALUE;
        rotationStarted = false;
        clearAim();
    }
}
