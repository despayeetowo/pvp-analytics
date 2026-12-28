package dev.pvpanalytics.stats;

import java.util.ArrayDeque;

/** Rates for one action. Persisted fields are saved; transient ones are session-only. */
public final class RateStats {
    private static final long SECOND = 1_000_000_000L;
    private static final long BURST_GAP = 1_500_000_000L;
    public long total;
    public int peak;
    public long intervals;
    public long activeNanos;
    public java.util.ArrayList<Long> recentIntervals = new java.util.ArrayList<>();
    private transient ArrayDeque<Long> clicks = new ArrayDeque<>();
    private transient ArrayDeque<Long> confirms = new ArrayDeque<>();
    private transient long lastClick;
    private transient boolean started;

    void record(long clicked, long confirmed) {
        total++;
        // Peak and average use click times, so network jitter cannot inflate them.
        if (started && clicked > lastClick && clicked - lastClick <= BURST_GAP) {
            if (recentIntervals == null) recentIntervals = new java.util.ArrayList<>();
            recentIntervals.add(clicked - lastClick);
            if (recentIntervals.size() > 30) recentIntervals.remove(0);
            intervals++;
            activeNanos += clicked - lastClick;
        }
        started = true;
        lastClick = clicked;
        clicks.addLast(clicked);
        while (!clicks.isEmpty() && clicked - clicks.peekFirst() >= SECOND) clicks.removeFirst();
        peak = Math.max(peak, clicks.size());
        confirms.addLast(confirmed);
        while (!confirms.isEmpty() && confirmed - confirms.peekFirst() > 30 * SECOND) confirms.removeFirst();
    }

    public int current() {
        long now = System.nanoTime();
        int n = 0;
        for (long t : confirms) if (now - t < SECOND) n++;
        return n;
    }

    public double average() {
        return activeNanos == 0 ? 0 : intervals * 1e9 / activeNanos;
    }

    /** Confirmations per second for the last {@code seconds} seconds, oldest first. */
    public float[] history(int seconds) {
        float[] out = new float[seconds];
        long now = System.nanoTime();
        for (long t : confirms) {
            int age = (int) ((now - t) / SECOND);
            if (age >= 0 && age < seconds) out[seconds - 1 - age]++;
        }
        return out;
    }
}
