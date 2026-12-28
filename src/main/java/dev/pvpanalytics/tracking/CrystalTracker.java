package dev.pvpanalytics.tracking;

import dev.pvpanalytics.PvPAnalyticsClient;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Associates a confirmed placement with a later local attack on that crystal. */
public final class CrystalTracker {
    private static final long PLACE_TIMEOUT = 1_500_000_000L;
    private static final long BREAK_TIMEOUT = 1_000_000_000L;
    private final Map<BlockPos, Long> placing = new HashMap<>();
    private final Map<Integer, Long> owned = new HashMap<>();
    private final Map<Integer, Long> breaking = new HashMap<>();

    public void onUse(Level level, BlockHitResult hit) {
        BlockState base = level.getBlockState(hit.getBlockPos());
        if (!base.is(Blocks.OBSIDIAN) && !base.is(Blocks.BEDROCK)) return;
        BlockPos above = hit.getBlockPos().above().immutable();
        if (!level.isEmptyBlock(above)) return;
        expire();
        placing.putIfAbsent(above, System.nanoTime());
    }

    public void onAttack(int entityId) {
        expire();
        breaking.putIfAbsent(entityId, System.nanoTime());
    }

    public void onSpawn(BlockPos pos, int entityId) {
        Long clicked = placing.remove(pos);
        if (clicked != null) {
            owned.put(entityId, clicked);
            PvPAnalyticsClient.stats.recordPlace(clicked, System.nanoTime());
        }
    }

    public void onServerRemove(int entityId, long arrived) {
        Long placed = owned.remove(entityId);
        Long clicked = breaking.remove(entityId);
        if (clicked != null && arrived >= clicked) {
            PvPAnalyticsClient.stats.recordBreak(clicked, arrived);
            if (placed != null && clicked >= placed && arrived - clicked <= BREAK_TIMEOUT)
                PvPAnalyticsClient.stats.recordCrystalSequence(placed, clicked);
        }
    }

    public void expire() {
        long now = System.nanoTime();
        placing.values().removeIf(t -> now - t > PLACE_TIMEOUT);
        breaking.values().removeIf(t -> now - t > BREAK_TIMEOUT);
    }

    public void clear() {
        placing.clear();
        owned.clear();
        breaking.clear();
    }
}
