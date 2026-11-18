package net.veiled;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What a Vow Candle item carries (the item component "vowkeeper_veiled:candle").
 * A blank candle has only a level; blank candles of the same level stack. A kindled candle also has an id (which
 * links it to its record on the server), the vow's title, difficulty, deadline and owner, so it never stacks.
 *
 * @param deadline the vow's deadline in ms, or 0 for none
 */
public record CandleData(int level, String id, String title, int grade, long deadline, String owner) {

	public static final CandleData BLANK = new CandleData(1, "", "", 0, 0L, "");

	public static CandleData blank(int level) { return new CandleData(Math.max(1, Math.min(5, level)), "", "", 0, 0L, ""); }

	public boolean kindled() { return id != null && !id.isEmpty(); }

	public static final Codec<CandleData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.optionalFieldOf("level", 1).forGetter(CandleData::level),
		Codec.STRING.optionalFieldOf("id", "").forGetter(CandleData::id),
		Codec.STRING.optionalFieldOf("title", "").forGetter(CandleData::title),
		Codec.INT.optionalFieldOf("grade", 0).forGetter(CandleData::grade),
		Codec.LONG.optionalFieldOf("deadline", 0L).forGetter(CandleData::deadline),
		Codec.STRING.optionalFieldOf("owner", "").forGetter(CandleData::owner)
	).apply(i, CandleData::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, CandleData> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, CandleData::level,
		ByteBufCodecs.STRING_UTF8, CandleData::id,
		ByteBufCodecs.STRING_UTF8, CandleData::title,
		ByteBufCodecs.VAR_INT, CandleData::grade,
		ByteBufCodecs.VAR_LONG, CandleData::deadline,
		ByteBufCodecs.STRING_UTF8, CandleData::owner,
		CandleData::new);
}
