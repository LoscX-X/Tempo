package com.blanoir.tempos.client.manager.combat;

import com.blanoir.tempos.client.manager.input.click.ClickTiming;
import com.blanoir.tempos.client.utils.math.RandomRange;

/** Successful-attack deadlines with optional cadence variation and no overdue click replay. */
public final class ClickScheduler {
    private long nextClickAt;
    private ClickTiming timing;
    private ClickTiming.Mode currentMode;

    public boolean ready(long now) {
        return nextClickAt == 0 || now - nextClickAt >= 0;
    }

    public void clicked(long now, double minimum, double maximum) {
        clicked(now, minimum, maximum, ClickTiming.Mode.NORMAL);
    }

    public void clicked(long now, double minimum, double maximum, ClickTiming.Mode mode) {
        if (mode != currentMode) {
            timing = null;
            nextClickAt = 0;
            currentMode = mode;
        }
        long interval;
        if (mode == ClickTiming.Mode.NORMAL) {
            double sampledCps = RandomRange.between(minimum, maximum);
            interval = (long) (1_000_000_000D / Math.max(1D, sampledCps));
        } else {
            if (timing == null) timing = new ClickTiming(RandomRange.nextLong());
            interval = Math.max(50L, timing.nextDelayMillis(now / 1_000_000L, minimum, maximum, mode))
                    * 1_000_000L;
        }
        long base = nextClickAt == 0 || now - nextClickAt > 100_000_000L ? now : nextClickAt;
        long candidate = base + interval;
        nextClickAt = candidate - now <= 0 ? now + interval : candidate;
    }

    public void reset() {
        nextClickAt = 0;
        timing = null;
        currentMode = null;
    }
}
