package dev.handy.mods.handyindicator.client;

import dev.handy.mods.handyindicator.HandyIndicator;
import dev.handy.mods.handyindicator.mixin.client.ClientCommonPacketListenerImplAccessor;
import dev.handy.mods.handyindicator.net.ServerPresencePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

import java.util.List;

public class HandyIndicatorClient implements ClientModInitializer {
    /** Whether the last server joined was refused for lacking the mod (read by the game test). */
    public static volatile boolean refusedServer;

    @Override
    public void onInitializeClient() {
        // The mod adds block states to chests, barrels, hoppers and others, which changes how
        // the client numbers every block. A server without the mod numbers them differently,
        // so the world arrives scrambled (blocks in the wrong place, walking through walls;
        // issue #27). Refuse to join such a server, before any world data arrives.
        ClientConfigurationConnectionEvents.COMPLETE.register((handler, client) -> {
            refusedServer = !ClientConfigurationNetworking.canSend(ServerPresencePayload.TYPE);
            if (refusedServer) {
                HandyIndicator.LOGGER.warn("Server does not have Handy Indicator; disconnecting to avoid a scrambled world");
                ((ClientCommonPacketListenerImplAccessor) handler).handyindicator$getConnection()
                        .disconnect(Component.translatable("handyindicator.disconnect.server_missing"));
            }
        });

        // Tint sources: indicator (index 0), fuel (index 1), ready (index 2), full (index 3)
        BlockTintSource indicatorTint = (state) -> HandyIndicator.getIndicatorColor();
        BlockTintSource fuelTint = (state) -> HandyIndicator.getFuelColor();
        BlockTintSource readyTint = (state) -> HandyIndicator.getReadyColor();
        BlockTintSource fullTint = (state) -> HandyIndicator.getFullColor();
        List<BlockTintSource> tintSources = List.of(indicatorTint, fuelTint, readyTint, fullTint);

        // Register color providers for any block that has our mixin-injected
        // properties.
        //
        // We iterate the live BuiltInRegistries.BLOCK rather than maintaining
        // a hand-coded list of target blocks. This keeps the wiring honest —
        // if a future mixin adds HAS_ITEMS to a new block class, the iteration
        // picks it up automatically without a parallel list to maintain.
        //
        // Iteration order on the registry is initialization order. Other mods
        // adding their own blocks to this registry will appear here too if
        // they happen to declare any of our properties (vanishingly unlikely
        // in practice — these are mod-private property singletons — but
        // cheap to scan and harmless if it ever happens).
        //
        // Called once from onInitializeClient, so the linear scan over the
        // ~700-block registry is one-shot startup cost, not a hot path.
        for (Block block : BuiltInRegistries.BLOCK) {
            boolean hasIndicator = block.defaultBlockState().getProperties().contains(HandyIndicator.HAS_ITEMS)
                    || block.defaultBlockState().getProperties().contains(HandyIndicator.HAS_INPUT)
                    || block.defaultBlockState().getProperties().contains(HandyIndicator.HAS_ITEMS_READY);
            if (hasIndicator) {
                BlockColorRegistry.register(tintSources, block);
            }
        }
    }
}
