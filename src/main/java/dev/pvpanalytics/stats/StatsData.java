package dev.pvpanalytics.stats;

import java.util.ArrayList;
import java.util.List;

public final class StatsData {
    public int anchorSequenceVersion;
    public long anchors;
    public long anchorSumNanos;
    public long fastestNanos;
    public long anchorTickSum;
    public long fastestTicks;
    public long slowestNanos;
    public List<Long> recentAnchors = new ArrayList<>();
    public List<Long> recentAnchorTicks = new ArrayList<>();
    public RateStats placed = new RateStats();
    public RateStats broken = new RateStats();
    public RateStats crystalSequences = new RateStats();

    /** Relative timing stability over the most recent 30 samples. -1 means insufficient data. */
    public static double consistency(List<Long> samples) {
        if (samples == null || samples.size() < 3) return -1;
        double mean = 0, m2 = 0;
        int n = 0;
        for (Long value : samples) {
            if (value == null || value <= 0) return -1;
            double delta = value - mean;
            mean += delta / ++n;
            m2 += delta * (value - mean);
        }
        return Math.max(0, Math.min(100, 100 * (1 - Math.sqrt(Math.max(0, m2 / n)) / mean)));
    }
    public double anchorConsistency() { return consistency(recentAnchors); }
    public double crystalConsistency() { return consistency(crystalSequences.recentIntervals); }
    boolean isValid() {
        return anchors >= 0 && anchorSumNanos >= 0 && recentAnchors != null
                && !recentAnchors.contains(null) && recentAnchorTicks != null
                && (anchorSequenceVersion < 3 || (recentAnchorTicks.size() == recentAnchors.size()
                && !recentAnchorTicks.contains(null))) && placed != null && broken != null
                && crystalSequences != null && crystalSequences.total >= 0 && placed.total >= 0 && broken.total >= 0;
    }
}




