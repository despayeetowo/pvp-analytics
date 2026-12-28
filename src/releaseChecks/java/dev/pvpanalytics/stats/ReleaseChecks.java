package dev.pvpanalytics.stats;

import java.util.List;

/** Dependency-free checks run by the Gradle releaseChecks task. */
public final class ReleaseChecks {
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        require(StatsData.consistency(List.of()) == -1, "Insufficient samples");
        require(StatsData.consistency(List.of(100L, 100L, 100L)) == 100, "Equal timings");
        require(StatsData.consistency(List.of(0L, 100L, 100L)) == -1, "Invalid timing");
        double variable = StatsData.consistency(List.of(50L, 100L, 150L));
        require(variable > 0 && variable < 100, "Variable timings");
        RateStats rates = new RateStats();
        rates.record(1_000_000_000L, 1_000_000_000L);
        rates.record(1_200_000_000L, 1_200_000_000L);
        rates.record(1_400_000_000L, 1_400_000_000L);
        rates.record(1_600_000_000L, 1_600_000_000L);
        require(rates.total == 4 && rates.peak == 4, "Rolling peak");
        require(Math.abs(rates.average() - 5) < 0.0001, "Burst average");
        rates.record(4_000_000_000L, 4_000_000_000L);
        require(rates.intervals == 3, "Idle gaps excluded");
        require(StatsData.consistency(rates.recentIntervals) == 100, "Interval consistency");
        require(new StatsData().isValid(), "Empty data valid");
        System.out.println("Release checks passed");
    }
}