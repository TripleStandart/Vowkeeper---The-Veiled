package net.veiled.client;

import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import net.veiled.CandleLedger;
import net.veiled.Content;
import net.veiled.VowCandleBlockEntity;
import net.veiled.core.Kindle;

import java.util.ArrayList;
import java.util.List;

/**
 * Wax colours of placed Vow Candles. The block model gives candle 1..4 the tint index 0..3, and each tint
 * reads that candle's item in the block entity: a kindled candle takes its vow's colour, a blank one stays ivory.
 */
final class CandleTints {
	private CandleTints() {}

	static void register() {
		List<BlockTintSource> list = new ArrayList<>();
		for (int i = 0; i < 4; i++) list.add(new One(i));
		BlockColorRegistry.register(list, Content.VOW_CANDLE_BLOCK);
	}

	record One(int index) implements BlockTintSource {
		@Override
		public int color(BlockState state) { return 0xFF000000 | Kindle.color(0); }

		@Override
		public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
			try {
				if (level.getBlockEntity(pos) instanceof VowCandleBlockEntity be) {
					var d = CandleLedger.data(be.get(index));
					return 0xFF000000 | Kindle.color(d.kindled() ? d.grade() : 0);
				}
			} catch (RuntimeException ignored) {
				// some render threads can't see block entities; ivory then
			}
			return color(state);
		}
	}
}
