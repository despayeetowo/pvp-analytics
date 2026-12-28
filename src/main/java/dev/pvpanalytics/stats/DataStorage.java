package dev.pvpanalytics.stats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DataStorage {
    private static final Logger LOG = LoggerFactory.getLogger("pvpanalytics");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "pvpanalytics-save");
        t.setDaemon(true);
        return t;
    });

    public DataStorage(Path file) {
        this.file = file;
    }

    StatsData load() {
        if (!Files.exists(file)) return new StatsData();
        try {
            StatsData data = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), StatsData.class);
            if (data != null && data.isValid()) {
                if (data.anchorSequenceVersion < 2) {
                    if (data.anchors > 0) {
                        try {
                            Files.copy(file, file.resolveSibling(file.getFileName() + ".pre-local-timing"),
                                    StandardCopyOption.REPLACE_EXISTING);
                        } catch (IOException e) {
                            LOG.warn("Could not back up previous anchor statistics", e);
                        }
                    }
                    data.anchors = data.anchorSumNanos = data.fastestNanos = data.slowestNanos = 0;
                    data.recentAnchors.clear();
                    data.anchorSequenceVersion = 2;
                }
                if (data.anchorSequenceVersion < 3) {
                    // Older releases stored elapsed time without client tick boundaries.
                    data.recentAnchorTicks.clear();
                    for (long nanos : data.recentAnchors)
                        data.recentAnchorTicks.add(Math.max(1, Math.round(nanos / 50_000_000.0) + 1));
                    if (data.anchors > 0) {
                        data.fastestTicks = Math.max(1, Math.round(data.fastestNanos / 50_000_000.0) + 1);
                        data.anchorTickSum = Math.max(data.anchors,
                                Math.round(data.anchorSumNanos / 50_000_000.0) + data.anchors);
                    }
                    data.anchorSequenceVersion = 3;
                }
                return data;
            }
            throw new IOException("invalid contents");
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not read {}, keeping a .corrupt copy and starting fresh", file, e);
            try {
                Files.move(file, file.resolveSibling(file.getFileName() + ".corrupt"),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveError) {
                LOG.warn("Could not back up the damaged file", moveError);
            }
            return new StatsData();
        }
    }

    void saveAsync(StatsData data) {
        String json = GSON.toJson(data); // snapshot on the caller's thread
        writer.execute(() -> {
            try {
                Path temp = file.resolveSibling(file.getFileName() + ".tmp");
                Files.writeString(temp, json, StandardCharsets.UTF_8);
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOG.warn("Could not save statistics", e);
            }
        });
    }

    void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(3, TimeUnit.SECONDS)) LOG.warn("Save did not finish in time");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}



