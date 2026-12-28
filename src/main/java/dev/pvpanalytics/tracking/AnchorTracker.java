package dev.pvpanalytics.tracking;

import dev.pvpanalytics.PvPAnalyticsClient;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Tracks local actions and their server block updates at the same position. */
public final class AnchorTracker {
    private static final long TIMEOUT = 15_000_000_000L;
    private static final long CONFIRM_TIMEOUT = 3_000_000_000L;
    private static final class Sequence {
        final long started;
        final long startedTick;
        long detonateTick;
        long chargeAt, detonateAt;
        boolean placed, charged;
        Sequence(long now) { started = now; startedTick = PvPAnalyticsClient.clientTick(); }
    }
    private final Map<BlockPos, Sequence> pending = new HashMap<>();

    public void onUse(Player player, Level level, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
        long now = System.nanoTime();
        BlockPos clickedPos = hit.getBlockPos();
        BlockState clicked = level.getBlockState(clickedPos);
        if (clicked.is(Blocks.RESPAWN_ANCHOR) && !player.isSecondaryUseActive()) {
            int charge = clicked.getValue(RespawnAnchorBlock.CHARGE);
            Sequence sequence = pending.get(clickedPos);
            if (stack.is(Items.GLOWSTONE) && charge < 4) {
                if (sequence != null && charge == 0 && sequence.chargeAt == 0) sequence.chargeAt = now;
                return;
            }
            if (charge > 0) {
                if (sequence != null && sequence.chargeAt != 0 && sequence.detonateAt == 0
                        && !level.environmentAttributes().getValue(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, clickedPos)) {
                    sequence.detonateAt = now;
                    sequence.detonateTick = PvPAnalyticsClient.clientTick();
                }
                return;
            }
        }
        if (!stack.is(Items.RESPAWN_ANCHOR)) return;
        BlockPlaceContext context = new BlockPlaceContext(player, hand, stack, hit);
        if (context.canPlace()) pending.put(context.getClickedPos().immutable(), new Sequence(now));
    }

    public void onServerBlock(BlockPos pos, BlockState state, long arrived) {
        Sequence sequence = pending.get(pos);
        if (sequence == null || arrived < sequence.started) return;
        boolean anchor = state.is(Blocks.RESPAWN_ANCHOR);
        int charge = anchor ? state.getValue(RespawnAnchorBlock.CHARGE) : -1;
        if (charge == 0) sequence.placed = true;
        if (charge > 0 && sequence.placed && sequence.chargeAt != 0 && arrived >= sequence.chargeAt)
            sequence.charged = true;
        if (!anchor && sequence.detonateAt != 0 && arrived >= sequence.detonateAt) {
            pending.remove(pos);
            if (sequence.placed && sequence.charged && arrived - sequence.detonateAt <= CONFIRM_TIMEOUT
                    && arrived - sequence.started <= TIMEOUT)
                PvPAnalyticsClient.stats.recordAnchor(sequence.detonateAt - sequence.started,
                        Math.max(1, sequence.detonateTick - sequence.startedTick + 1));
        }
    }

    public void expire() {
        long now = System.nanoTime();
        pending.values().removeIf(s -> now - s.started > TIMEOUT
                || (!s.placed && now - s.started > CONFIRM_TIMEOUT)
                || (s.chargeAt != 0 && !s.charged && now - s.chargeAt > CONFIRM_TIMEOUT)
                || (s.detonateAt != 0 && now - s.detonateAt > CONFIRM_TIMEOUT));
    }

    public void clear() { pending.clear(); }
}



