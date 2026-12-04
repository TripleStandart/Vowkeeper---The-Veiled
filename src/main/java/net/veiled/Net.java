package net.veiled;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

/** Two messages: the server sends the rite screen's view (JSON); the client sends what the player did. */
public final class Net {
	private Net() {}

	/**
	 * The most text the rite screen's view may be. Minecraft's usual text limit (32,767 characters) is too small once a
	 * long vow list meets the story and candle settings; 0.3.0 hit it and lost the connection. A custom payload from the
	 * server may be up to 1 MiB, so this stays well inside that.
	 */
	public static final int MAX_VIEW = 600_000;

	/** server -> client: open or refresh the rite screen */
	public record Open(String json) implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(Compat.id("open"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(MAX_VIEW), Open::json, Open::new);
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
		PayloadTypeRegistry.clientboundPlay().register(Presence.TYPE, Presence.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Mend.TYPE, Mend.CODEC);
	}

	/** the JSON arg of a "pledge" or "rite" action */
	public static class RiteArgs {
		public String vow, source, kind, item, target, title;
		public int count, ember, grade, deadline;
		public boolean typed;
	}

	/** server -> client: the Votary's mending (open the screen / the outcome), as JSON (Mending.Info) */
	public record Mend(String json) implements CustomPacketPayload {
		public static final Type<Mend> TYPE = new Type<>(Compat.id("mend"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Mend> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Mend::json, Mend::new);

		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** server -> client: whether the Hooded Pilgrim is here (for the hint in the corner) */
	public record Presence(boolean present) implements CustomPacketPayload {
		public static final Type<Presence> TYPE = new Type<>(Compat.id("presence"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Presence> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, Presence::present, Presence::new);

		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}
}
