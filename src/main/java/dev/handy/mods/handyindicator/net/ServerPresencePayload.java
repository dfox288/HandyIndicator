package dev.handy.mods.handyindicator.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Empty C2S configuration payload that only exists so the server registers a receiver
 * for it. Fabric tells the client which channels the server listens on, so
 * {@code ClientConfigurationNetworking.canSend(TYPE)} reveals whether the server runs
 * Handy Indicator. It is never actually sent.
 */
public record ServerPresencePayload() implements CustomPacketPayload {

	public static final Type<ServerPresencePayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath("handyindicator", "server_presence"));

	public static final StreamCodec<FriendlyByteBuf, ServerPresencePayload> CODEC =
			StreamCodec.unit(new ServerPresencePayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
