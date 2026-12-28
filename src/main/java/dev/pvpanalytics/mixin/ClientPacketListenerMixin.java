package dev.pvpanalytics.mixin;

import dev.pvpanalytics.PvPAnalyticsClient;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric API has no event for server block updates or entity removal packets.
 * Each handler first runs on the network thread (HEAD: stamp arrival time), then again
 * on the client thread (TAIL: process).
 */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @Unique
    private static final Map<Object, Long> pvpanalytics$arrivals = Collections.synchronizedMap(new WeakHashMap<>());

    @Unique
    private static void pvpanalytics$stamp(Object packet) {
        if (PvPAnalyticsClient.tracking() && !Minecraft.getInstance().isSameThread()) pvpanalytics$arrivals.put(packet, System.nanoTime());
    }

    @Unique
    private static long pvpanalytics$arrival(Object packet) {
        Long time = pvpanalytics$arrivals.remove(packet);
        return time != null ? time : System.nanoTime();
    }

    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void pvpanalytics$blockHead(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        pvpanalytics$stamp(packet);
    }

    @Inject(method = "handleBlockUpdate", at = @At("TAIL"))
    private void pvpanalytics$blockTail(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (!PvPAnalyticsClient.tracking()) return;
        PvPAnalyticsClient.ANCHORS.onServerBlock(packet.getPos(), packet.getBlockState(), pvpanalytics$arrival(packet));
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    private void pvpanalytics$sectionHead(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        pvpanalytics$stamp(packet);
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("TAIL"))
    private void pvpanalytics$sectionTail(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        long arrived = pvpanalytics$arrival(packet);
        if (!PvPAnalyticsClient.tracking()) return;
        packet.runUpdates((pos, state) -> PvPAnalyticsClient.ANCHORS.onServerBlock(pos, state, arrived));
    }

    @Inject(method = "handleRemoveEntities", at = @At("HEAD"))
    private void pvpanalytics$removeHead(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        pvpanalytics$stamp(packet);
    }

    @Inject(method = "handleRemoveEntities", at = @At("TAIL"))
    private void pvpanalytics$removeTail(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        long arrived = pvpanalytics$arrival(packet);
        if (!PvPAnalyticsClient.tracking()) return;
        for (int id : packet.getEntityIds()) PvPAnalyticsClient.CRYSTALS.onServerRemove(id, arrived);
    }
}

