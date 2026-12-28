package dev.pvpanalytics;

import dev.pvpanalytics.gui.AnalyticsHud;
import dev.pvpanalytics.gui.HudConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import dev.pvpanalytics.stats.DataStorage;
import dev.pvpanalytics.stats.StatisticsManager;
import dev.pvpanalytics.tracking.AnchorTracker;
import dev.pvpanalytics.tracking.CrystalTracker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class PvPAnalyticsClient implements ClientModInitializer {
    public static StatisticsManager stats;
    public static HudConfig hud;
    public static final AnchorTracker ANCHORS = new AnchorTracker();
    public static final CrystalTracker CRYSTALS = new CrystalTracker();
    private Object lastLevel;
    private int ticks;
    private static long clientTick;
    public static long clientTick() { return clientTick; }

    @Override
    public void onInitializeClient() {
        DataStorage storage = new DataStorage(FabricLoader.getInstance().getConfigDir().resolve("pvpanalytics.json"));
        stats = new StatisticsManager(storage);
        hud = new HudConfig(FabricLoader.getInstance().getConfigDir().resolve("pvpanalytics-hud.properties"));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("pvpanalytics", "analytics"),
                (graphics, tickCounter) -> {
                    var client = Minecraft.getInstance();
                    if (tracking() && client.level != null && client.screen == null && !client.options.hideGui)
                        AnalyticsHud.renderWithGlass(graphics, hud);
                });
        KeybindHandler.register();

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (tracking() && level.isClientSide() && player == Minecraft.getInstance().player && !player.isSpectator()) {
                ItemStack stack = player.getItemInHand(hand);
                ANCHORS.onUse(player, level, hand, stack, hit);
                if (stack.is(Items.END_CRYSTAL)) CRYSTALS.onUse(level, hit);
            }
            return InteractionResult.PASS; // observe only, never change gameplay
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (tracking() && level.isClientSide() && player == Minecraft.getInstance().player
                    && !player.isSpectator() && entity instanceof EndCrystal) {
                CRYSTALS.onAttack(entity.getId());
            }
            return InteractionResult.PASS;
        });
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (tracking() && entity instanceof EndCrystal) CRYSTALS.onSpawn(entity.blockPosition(), entity.getId());
        });

        ClientTickEvents.START_CLIENT_TICK.register(client -> clientTick++);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != lastLevel) { // world or dimension change
                lastLevel = client.level;
                clearPending();
            }
            ANCHORS.expire();
            CRYSTALS.expire();
            KeybindHandler.tick(client);
            if (++ticks % 100 == 0) stats.saveIfDirty();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            clearPending();
            stats.saveIfDirty();
        }));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> stats.shutdown());
    }

    public static boolean tracking() { return hud != null && hud.tracking; }
    public static void setTracking(boolean enabled) {
        if (hud.tracking != enabled) {
            clearPending();
            hud.tracking = enabled;
            hud.save();
        }
    }
    private static void clearPending() {
        ANCHORS.clear();
        CRYSTALS.clear();
    }
}






