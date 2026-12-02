package com.blanoir.tempos.client.utils.render;

import java.util.Objects;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;

/** Render-only swings with one coalesced successor and a continuously advancing phase. */
public final class AnimationPulse {
    private final long durationNanos;
    private final LongSupplier clock;
    private final DoubleSupplier speed;
    private long sampledAt;
    private double sampledSpeed;
    private double phase = 1;
    private boolean started;
    private boolean pending;

    public AnimationPulse(long durationMillis) {
        this(durationMillis, System::nanoTime);
    }

    public AnimationPulse(long durationMillis, LongSupplier clock) {
        this(durationMillis, clock, () -> 1.0D);
    }

    public AnimationPulse(long durationMillis, LongSupplier clock, DoubleSupplier speed) {
        if (durationMillis <= 0)
            throw new IllegalArgumentException("Animation duration must be positive");
        durationNanos = Math.multiplyExact(durationMillis, 1_000_000L);
        this.clock = Objects.requireNonNull(clock);
        this.speed = Objects.requireNonNull(speed);
    }

    public void start() {
        begin(clock.getAsLong());
    }

    public void enqueue() {
        long now = clock.getAsLong();
        advance(now);
        if (!started) begin(now);
        else pending = true;
    }

    public double progress() {
        advance(clock.getAsLong());
        return phase;
    }

    public boolean active() {
        advance(clock.getAsLong());
        return started;
    }

    public void reset() {
        started = false;
        pending = false;
        phase = 1;
    }

    private void begin(long now) {
        sampledAt = now;
        sampledSpeed = currentSpeed();
        phase = 0;
        pending = false;
        started = true;
    }

    private void advance(long now) {
        if (!started) return;
        long elapsed = now - sampledAt;
        if (elapsed > 0) {
            phase += (double) elapsed / durationNanos * sampledSpeed;
            sampledAt = now;
        }
        // A changed setting affects future time, never the phase already elapsed.
        sampledSpeed = currentSpeed();
        if (phase < 1) return;
        if (pending) {
            pending = false;
            phase -= 1;
            if (phase < 1) return;
        }
        reset();
    }

    private double currentSpeed() {
        double value = speed.getAsDouble();
        return Double.isFinite(value) && value > 0 ? value : 1.0D;
    }
}
