package net.veiled;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

/** Two messages: the server sends the rite screen's view (JSON); the client sends what the player did. */
public final class Net {
	private Net() {}

	/** server -> client: open or refresh the rite screen */
	public record Open(String json) implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(Compat.id("open"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Open::json, Open::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** client -> server: a rite, a purchase, a Litany change... (arg is plain text or small JSON) */
	public record Act(String action, String arg, int num) implements CustomPacketPayload {
		public static final Type<Act> TYPE = new Type<>(Compat.id("act"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Act::action,
			ByteBufCodecs.STRING_UTF8, Act::arg,
			ByteBufCodecs.VAR_INT, Act::num,
			Act::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Open.TYPE, Open.CODEC);
	}

	/** the JSON arg of a "pledge" or "rite" action */
	public static class RiteArgs {
		public String vow, source, kind, item, target, title;
		public int count, ember, grade, deadline;
		public boolean typed;
	}
}
