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
 * Wax and flame colours of placed Vow Candles. The block model gives candle 1..4 the tint index 0..3 (wax) and 4..7
 * (flame), and each tint
 * reads that candle's item in the block entity: a kindled candle takes its vow's colour, a blank one stays ivory.
 */
final class CandleTints {
	private CandleTints() {}

	static void register() {
		List<BlockTintSource> list = new ArrayList<>();
		for (int i = 0; i < 4; i++) list.add(new One(i));
		for (int i = 0; i < 4; i++) list.add(new Flame(i)); // tint index 4..7: the flame of candle 1..4
		list.add(new One(4)); // tint index 8: the wax of the pentagram's fifth candle
		BlockColorRegistry.register(list, Content.VOW_CANDLE_BLOCK);
	}

	/** the flame of candle i, coloured by its vow */
	record Flame(int index) implements BlockTintSource {
		@Override
		public int color(BlockState state) { return 0xFF000000 | Kindle.flameColor(0); }

		@Override
		public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
			try {
				if (level.getBlockEntity(pos) instanceof VowCandleBlockEntity be) {
					var d = CandleLedger.data(be.get(index));
					return 0xFF000000 | Kindle.flameColor(d.kindled() ? d.grade() : 0);
				}
			} catch (RuntimeException ignored) { }
			return color(state);
		}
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
