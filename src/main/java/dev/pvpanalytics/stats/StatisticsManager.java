package dev.pvpanalytics.stats;

import java.util.ArrayDeque;
import java.util.Deque;

/** All access is on the client thread. */
public final class StatisticsManager {
    public record Activity(String text, long at) {}

    private static final int RECENT = 30;
    private final DataStorage storage;
    private final Deque<Activity> activity = new ArrayDeque<>();
    private StatsData data;
    private boolean dirty;

    public StatisticsManager(DataStorage storage) {
        this.storage = storage;
        this.data = storage.load();
    }

    public StatsData data() { return data; }

    public Deque<Activity> activity() { return activity; }

    public void recordAnchor(long nanos, long ticks) {
        data.anchorSequenceVersion = 3;
        if (data.anchors == 0 || nanos < data.fastestNanos) data.fastestTicks = ticks;
        data.anchorTickSum += ticks;
        data.anchors++;
        data.anchorSumNanos += nanos;
        data.fastestNanos = data.anchors == 1 ? nanos : Math.min(data.fastestNanos, nanos);
        data.slowestNanos = Math.max(data.slowestNanos, nanos);
        data.recentAnchors.add(nanos);
        data.recentAnchorTicks.add(ticks);
        while (data.recentAnchors.size() > RECENT) {
            data.recentAnchors.remove(0); data.recentAnchorTicks.remove(0);
        }
        log(String.format("Anchor sequence  %.1f ms", nanos / 1e6));
    }

    public void recordPlace(long clicked, long confirmed) {
        data.placed.record(clicked, confirmed);
        log("Crystal placed");
    }

    public void recordBreak(long clicked, long confirmed) {
        data.broken.record(clicked, confirmed);
        log("Crystal broken");
    }

    public void recordCrystalSequence(long placed, long broken) {
        data.crystalSequences.record(broken, broken);
        log("Crystal sequence");
    }
    private void log(String text) {
        activity.addFirst(new Activity(text, System.nanoTime()));
        while (activity.size() > 20) activity.removeLast();
        dirty = true;
    }

    public void reset() {
        data = new StatsData();
        activity.clear();
        dirty = true;
        saveIfDirty();
    }

    public void saveIfDirty() {
        if (!dirty) return;
        dirty = false;
        storage.saveAsync(data);
    }

    public void shutdown() {
        saveIfDirty();
        storage.close();
    }
}




