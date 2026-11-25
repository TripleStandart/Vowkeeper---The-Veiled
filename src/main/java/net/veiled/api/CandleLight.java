package net.veiled.api;

import net.minecraft.world.level.block.state.BlockState;

import net.veiled.VowCandleBlock;

/**
 * For colored-light mods and shader packs: the colour of the light a placed Vow Candle gives.
 *
 * Minecraft's own light has no colour, so The Veiled keeps the colour in the block state instead:
 * {@code vowkeeper_veiled:vow_candle[flame=blue]}. The values are none, ivory, white, yellow, orange, blue and violet
 * (the flame of the hardest vow burning in that block). The same table is in
 * {@code assets/vowkeeper_veiled/light_colors.json} for mods that read data files instead of calling Java.
 *
 * <pre>
 *   int rgb = CandleLight.rgb(state);    // 0xRRGGBB, or 0 when nothing burns
 *   int level = CandleLight.level(state); // 0..15, the same as the block's light level
 * </pre>
 */
public final class CandleLight {
	private CandleLight() {}

	public static boolean isCandle(BlockState state) { return state.getBlock() instanceof VowCandleBlock; }

	public static int rgb(BlockState state) {
		return isCandle(state) ? state.getValue(VowCandleBlock.FLAME).rgb : 0;
	}

	public static int level(BlockState state) {
		return isCandle(state) ? VowCandleBlock.light(state) : 0;
	}
}
