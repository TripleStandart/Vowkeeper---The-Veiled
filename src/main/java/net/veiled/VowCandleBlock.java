package net.veiled;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Placed Vow Candles: up to four on one block, or one alone on a Vow Altar. Each candle keeps its own item data
 * (level, vow, name) in the block entity, and its wax is tinted by its vow's difficulty.
 */
public class VowCandleBlock extends BaseEntityBlock {
	public static final MapCodec<VowCandleBlock> CODEC = simpleCodec(VowCandleBlock::new);
	public static final IntegerProperty CANDLES = IntegerProperty.create("candles", 1, 4);
	public static final BooleanProperty ON_ALTAR = BooleanProperty.create("on_altar");
	public static final BooleanProperty LIT = BooleanProperty.create("lit");

	/** candle positions (block pixels, x and z of each candle's centre) for 1..4 candles */
	static final double[][][] SPOTS = {
		{{8, 8}},
		{{6, 8}, {10, 7}},
		{{8, 6}, {5.5, 10}, {10.5, 10}},
		{{6, 6}, {10, 6}, {6, 10.5}, {10, 10.5}},
	};
	static final VoxelShape ONE = Block.box(6.5, 0, 6.5, 9.5, 7, 9.5);
	static final VoxelShape MANY = Block.box(4, 0, 4, 12, 7, 12);
	static final VoxelShape ALTAR = Block.box(6, 0, 6, 10, 7, 10);

	public VowCandleBlock(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(CANDLES, 1).setValue(ON_ALTAR, false).setValue(LIT, false));
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(CANDLES, ON_ALTAR, LIT); }

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new VowCandleBlockEntity(pos, state); }

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Content.CANDLE_BE, VowCandleBlockEntity::serverTick);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		if (state.getValue(ON_ALTAR)) return ALTAR;
		return state.getValue(CANDLES) == 1 ? ONE : MANY;
	}

	static boolean supports(LevelReader level, BlockPos below, boolean onAltar) {
		BlockState bs = level.getBlockState(below);
		if (Content.isAltarBlock(bs)) return true;
		return !onAltar && bs.isFaceSturdy(level, below, Direction.UP);
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return supports(level, pos.below(), state.getValue(ON_ALTAR));
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
		BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		if (dir == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
		return state;
	}

	/** a candle in hand is placed by the item, not taken by the block */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (CandleLedger.isCandle(stack)) return InteractionResult.PASS;
		return super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	/** with an empty hand: take the last candle back (not from the Altar while its vow burns) */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		if (!(level.getBlockEntity(pos) instanceof VowCandleBlockEntity be)) return InteractionResult.PASS;
		if (state.getValue(ON_ALTAR) && be.anyBurning()) {
			if (player instanceof ServerPlayer sp) Compat.actionBar(sp, "Bound to the Altar until its vow is kept or missed. Breaking it breaks the vow.", 0xEF7A68);
			return InteractionResult.SUCCESS;
		}
		ItemStack st = be.removeLast();
		if (st.isEmpty()) return InteractionResult.PASS;
		if (!player.getInventory().add(st)) Block.popResource(level, pos, st);
		level.playSound(null, pos, SoundEvents.CANDLE_BREAK, SoundSource.BLOCKS, 1f, 1.2f);
		if (be.count() == 0) level.removeBlock(pos, false);
		else {
			level.setBlock(pos, state.setValue(CANDLES, be.count()).setValue(LIT, be.anyKindled()), 3);
			be.changed();
		}
		return InteractionResult.SUCCESS;
	}

	/** a burning candle on the Altar takes a moment to break, so it doesn't happen by accident */
	@Override
	protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		if (state.getValue(ON_ALTAR) && state.getValue(LIT)) return 1f / 50f;
		return super.getDestroyProgress(state, player, level, pos);
	}

	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
		return new ItemStack(Content.VOW_CANDLE);
	}

	/** flames of the candles that carry a vow (client only) */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!(level.getBlockEntity(pos) instanceof VowCandleBlockEntity be)) return;
		boolean altar = state.getValue(ON_ALTAR);
		int n = be.count();
		for (int i = 0; i < n; i++) {
			CandleData d = CandleLedger.data(be.get(i));
			if (!d.kindled()) continue;
			double[] s = altar ? new double[]{8, 8} : SPOTS[Math.max(0, n - 1)][Math.min(i, n - 1)];
			double top = altar ? (8 - 2) / 16.0 : 6.5 / 16.0;
			double x = pos.getX() + s[0] / 16.0, y = pos.getY() + top + 0.05, z = pos.getZ() + s[1] / 16.0;
			var flame = d.grade() == 4 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SMALL_FLAME;
			if (random.nextFloat() < 0.6f) level.addParticle(flame, x, y, z, 0, 0.002, 0);
			if (d.grade() >= 5 && random.nextFloat() < 0.3f) level.addParticle(ParticleTypes.WITCH, x, y + 0.05, z, 0, 0, 0);
			boolean close = d.deadline() > 0 && d.deadline() - System.currentTimeMillis() < 24 * 3600_000L;
			if (close && random.nextFloat() < 0.35f) level.addParticle(ParticleTypes.SMOKE, x, y + 0.08, z, 0, 0.01, 0);
			if (altar) {
				// the Altar answers the candle: runes rise, more with every level
				for (int k = 0; k < d.level(); k++) {
					if (random.nextFloat() < 0.25f) level.addParticle(ParticleTypes.ENCHANT, x + (random.nextDouble() - 0.5) * 0.8, y + 0.4, z + (random.nextDouble() - 0.5) * 0.8, 0, -0.4, 0);
				}
				if (d.level() >= 4 && random.nextFloat() < 0.1f) level.addParticle(ParticleTypes.END_ROD, x, y + 0.2, z, 0, 0.02, 0);
			}
		}
	}
}
