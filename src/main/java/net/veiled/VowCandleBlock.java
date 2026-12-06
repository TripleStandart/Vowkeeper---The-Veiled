package net.veiled;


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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Placed Vow Candles: up to four on one block, or one alone on a Vow Altar. Each candle keeps its own item data
 * (level, vow, name) in the block entity, and its wax is tinted by its vow's difficulty.
 */
public class VowCandleBlock extends BaseEntityBlock {
	/** 1..4 candles; 5 = five blank candles standing as a pentagram (the summoning ritual; lit_1 then lights all five) */
	public static final IntegerProperty CANDLES = IntegerProperty.create("candles", 1, 5);
	public static final BooleanProperty ON_ALTAR = BooleanProperty.create("on_altar");
	/** which candle (1st to 4th) is burning: each has its own flame in the model */
	public static final BooleanProperty LIT_1 = BooleanProperty.create("lit_1");
	public static final BooleanProperty LIT_2 = BooleanProperty.create("lit_2");
	public static final BooleanProperty LIT_3 = BooleanProperty.create("lit_3");
	public static final BooleanProperty LIT_4 = BooleanProperty.create("lit_4");
	static final BooleanProperty[] LIT = {LIT_1, LIT_2, LIT_3, LIT_4};
	/**
	 * The colour of the light, for colored-light mods and shader packs: the flame of the hardest vow burning here
	 * (none, ivory, white, yellow, orange, blue, violet). See net.veiled.api.CandleLight.
	 */
	public static final EnumProperty<Flame> FLAME = EnumProperty.create("flame", Flame.class);

	public enum Flame implements StringRepresentable {
		NONE("none", 0), IVORY("ivory", 0xFFC66A), WHITE("white", 0xFFE9B0), YELLOW("yellow", 0xFFD23C),
		ORANGE("orange", 0xFF8A2A), BLUE("blue", 0x5CD8FF), VIOLET("violet", 0xC266FF);

		final String name;
		/** RGB of the light */
		public final int rgb;

		Flame(String name, int rgb) { this.name = name; this.rgb = rgb; }

		@Override public String getSerializedName() { return name; }

		static Flame of(int grade) {
			return switch (grade) { case 1 -> WHITE; case 2 -> YELLOW; case 3 -> ORANGE; case 4 -> BLUE; case 5 -> VIOLET; default -> IVORY; };
		}
	}

	/**
	 * How far the candle is drawn lower than its block (in steps of 2 pixels, 0..7), so it stands on what's really under
	 * it: a chiseled or partial block, or a support another mod drew lower (see Config.followLoweredBlocks).
	 */
	public static final IntegerProperty DROP = IntegerProperty.create("drop", 0, 7);

	/** how many candles here are burning */
	public static int litCount(BlockState s) {
		int n = 0;
		for (BooleanProperty p : LIT) if (s.getValue(p)) n++;
		return n;
	}

	public static boolean lit(BlockState s) { return litCount(s) > 0; }

	/** light level: one candle 7, then 3 more for each; on the Altar 12 */
	public static int light(BlockState s) {
		int n = litCount(s);
		if (n == 0) return 0;
		return s.getValue(ON_ALTAR) ? 12 : Math.min(15, 4 + 3 * n);
	}

	/** the state that matches what's in the block entity: how many candles, which burn, and the light's colour */
	public static BlockState stateFor(BlockState base, VowCandleBlockEntity be) {
		BlockState s = base.setValue(CANDLES, Math.max(1, Math.min(5, be.count())));
		if (be.count() >= 5) {
			// the pentagram: unlit, or all five burning violet while the ritual runs
			if (be.getLevel() != null) s = s.setValue(DROP, drop(be.getLevel(), be.getBlockPos(), false));
			boolean r = be.ritual > 0;
			return s.setValue(LIT_1, r).setValue(LIT_2, false).setValue(LIT_3, false).setValue(LIT_4, false).setValue(FLAME, r ? Flame.VIOLET : Flame.NONE);
		}
		if (be.getLevel() != null) s = s.setValue(DROP, drop(be.getLevel(), be.getBlockPos(), s.getValue(ON_ALTAR)));
		int hardest = -1;
		for (int i = 0; i < 4; i++) {
			boolean burning = i < be.count() && CandleLedger.data(be.get(i)).kindled();
			s = s.setValue(LIT[i], burning);
			if (burning) hardest = Math.max(hardest, CandleLedger.data(be.get(i)).grade());
		}
		return s.setValue(FLAME, hardest < 0 ? Flame.NONE : Flame.of(hardest));
	}

	/** candle positions (block pixels, x and z of each candle's centre) for 1..4 candles */
	static final double[][][] SPOTS = {
		{{8, 8}},
		{{6, 8}, {10, 7}},
		{{8, 6}, {5.5, 10}, {10.5, 10}},
		{{6, 6}, {10, 6}, {6, 10.5}, {10, 10.5}},
		{{8.0, 2.8}, {12.95, 6.39}, {11.06, 12.21}, {4.94, 12.21}, {3.05, 6.39}},
	};
	static final VoxelShape ONE = Block.box(6.5, 0, 6.5, 9.5, 7, 9.5);
	static final VoxelShape MANY = Block.box(4, 0, 4, 12, 7, 12);
	static final VoxelShape ALTAR = Block.box(6, 0, 6, 10, 7, 10);

	public VowCandleBlock(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(CANDLES, 1).setValue(ON_ALTAR, false)
			.setValue(LIT_1, false).setValue(LIT_2, false).setValue(LIT_3, false).setValue(LIT_4, false).setValue(FLAME, Flame.NONE).setValue(DROP, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(CANDLES, ON_ALTAR, LIT_1, LIT_2, LIT_3, LIT_4, FLAME, DROP); }

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new VowCandleBlockEntity(pos, state); }

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Content.CANDLE_BE, VowCandleBlockEntity::serverTick);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		VoxelShape base = state.getValue(ON_ALTAR) ? ALTAR : state.getValue(CANDLES) == 1 ? ONE : MANY;
		int d = state.getValue(DROP);
		return d == 0 ? base : base.move(0, -d * 2 / 16.0, 0);
	}

	/**
	 * What a candle may stand on: a Vow Altar, anything with a solid top, and also partial blocks (chiseled blocks,
	 * slabs, stairs, carved shapes): anything with something to stand on. Only the Altar holds an Altar candle.
	 */
	static boolean supports(LevelReader level, BlockPos below, boolean onAltar) {
		BlockState bs = level.getBlockState(below);
		if (Content.isAltarBlock(bs)) return true;
		if (onAltar) return false;
		if (bs.is(Content.VOW_CANDLE_BLOCK)) return false; // candles go into the group, never on top of it
		if (bs.isFaceSturdy(level, below, Direction.UP)) return true;
		if (!bs.getFluidState().isEmpty() && bs.isAir()) return false;
		return top(level, below) > 0.05;
	}

	/** the height (0..1 of a block) of the top of what stands at pos: its collision shape, or its outline if it has none */
	static double top(BlockGetter level, BlockPos pos) {
		BlockState bs = level.getBlockState(pos);
		if (bs.isAir()) return 0;
		try {
			VoxelShape sh = bs.getCollisionShape(level, pos);
			if (sh.isEmpty()) sh = bs.getShape(level, pos);
			if (sh.isEmpty()) return 0;
			return Math.max(0, Math.min(1, sh.max(Direction.Axis.Y)));
		} catch (RuntimeException e) {
			return 1; // a block whose shape can't be read here: treat it as full
		}
	}

	/** whether candles sink with supports that another mod draws lower */
	static boolean followLowered() {
		String f = Store.cfg.followLoweredBlocks;
		if ("on".equals(f)) return true;
		if ("off".equals(f)) return false;
		var fl = net.fabricmc.loader.api.FabricLoader.getInstance();
		for (String id : new String[]{"slabbed", "lmps", "terrain_slabs", "terrainslabs", "slabsupdate", "placeonslabs", "chiselsandbits", "chisel_and_bits", "chiseled", "rechiseled", "chipped"})
			if (fl.isModLoaded(id)) return true;
		return false;
	}

	/**
	 * How far (in 2-pixel steps) the candle at pos is drawn lower: the gap between the top of its support and a full
	 * block, plus, when following lowered supports, how much the support itself sinks onto a partial block under it.
	 */
	static int drop(BlockGetter level, BlockPos pos, boolean onAltar) {
		double px = 0;
		BlockPos below = pos.below();
		if (!onAltar) px += (1 - top(level, below)) * 16;
		if (followLowered()) {
			BlockPos b = below;
			for (int depth = 0; depth < 3; depth++) {
				BlockPos under = b.below();
				double t = top(level, under);
				if (t <= 0.05 || t >= 0.999) break;
				px += (1 - t) * 16; // the support rests on a partial block: other mods draw it this much lower
				b = under;
			}
		}
		return (int) Math.max(0, Math.min(7, Math.round(px / 2)));
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return supports(level, pos.below(), state.getValue(ON_ALTAR));
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
		BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		if (dir == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
		if (dir == Direction.DOWN) return state.setValue(DROP, drop(level, pos, state.getValue(ON_ALTAR)));
		return state;
	}

	/** a candle in hand is placed by the item, not taken by the block */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (CandleLedger.isCandle(stack)) return InteractionResult.PASS;
		// the summoning: five blank candles as a pentagram, lit with Veiled Wax in the other hand
		if (state.getValue(CANDLES) == 5 && (stack.is(net.minecraft.world.item.Items.FLINT_AND_STEEL) || stack.is(net.minecraft.world.item.Items.FIRE_CHARGE))) {
			if (level.isClientSide()) return InteractionResult.SUCCESS;
			if (!(level.getBlockEntity(pos) instanceof VowCandleBlockEntity be) || be.ritual > 0) return InteractionResult.SUCCESS;
			if (be.anyKindled()) {
				if (player instanceof ServerPlayer sp) Compat.actionBar(sp, "Only five blank candles can call the Pilgrim. Take back the ones that carry a vow.", 0xC58CFF);
				return InteractionResult.SUCCESS;
			}
			ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
			if (!other.is(Content.VEILED_WAX)) {
				if (player instanceof ServerPlayer sp) Compat.actionBar(sp, "Hold Veiled Wax in your other hand to finish the ritual.", 0xC58CFF);
				return InteractionResult.SUCCESS;
			}
			if (!player.getAbilities().instabuild) { other.shrink(1); if (stack.is(net.minecraft.world.item.Items.FIRE_CHARGE)) stack.shrink(1); }
			be.ritual = 1;
			be.ritualBy = player.getStringUUID();
			level.setBlock(pos, stateFor(state, be), 3);
			level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1f, 0.8f);
			level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6f, 0.5f);
			return InteractionResult.SUCCESS;
		}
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
			level.setBlock(pos, stateFor(state, be), 3);
			be.changed();
		}
		return InteractionResult.SUCCESS;
	}

	/** a burning candle on the Altar takes a moment to break, so it doesn't happen by accident */
	@Override
	protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		if (state.getValue(ON_ALTAR) && lit(state)) return 1f / 50f;
		return super.getDestroyProgress(state, player, level, pos);
	}

	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
		return new ItemStack(Content.VOW_CANDLE);
	}

	/**
	 * Around the flames (client only). The flames themselves are part of the model (animated, full brightness, coloured
	 * by the vow), so this only adds a little smoke, a spark for the hardest vows, and the Altar's rising runes.
	 */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!(level.getBlockEntity(pos) instanceof VowCandleBlockEntity be)) return;
		boolean altar = state.getValue(ON_ALTAR);
		int n = be.count();
		for (int i = 0; i < n; i++) {
			CandleData d = CandleLedger.data(be.get(i));
			if (!d.kindled()) continue;
			double[] sp = altar ? new double[]{8, 8} : SPOTS[Math.max(0, n - 1)][Math.min(i, n - 1)];
			double tip = altar ? 11.5 / 16.0 : (i % 2 == 0 ? 11.3 : 10.3) / 16.0;
			double x = pos.getX() + sp[0] / 16.0, y = pos.getY() + tip - state.getValue(DROP) * 2 / 16.0, z = pos.getZ() + sp[1] / 16.0;
			if (random.nextFloat() < 0.08f) level.addParticle(ParticleTypes.SMOKE, x, y + 0.02, z, 0, 0.01, 0);
			boolean close = d.deadline() > 0 && d.deadline() - System.currentTimeMillis() < 24 * 3600_000L;
			if (close && random.nextFloat() < 0.25f) level.addParticle(ParticleTypes.SMOKE, x, y + 0.04, z, 0, 0.015, 0);
			if (d.grade() == 4 && random.nextFloat() < 0.05f) level.addParticle(ParticleTypes.SOUL, x, y + 0.05, z, 0, 0.01, 0);
			if (d.grade() >= 5 && random.nextFloat() < 0.12f) level.addParticle(ParticleTypes.WITCH, x, y + 0.05, z, 0, 0, 0);
			if (altar) {
				// the Altar answers the candle: runes drift toward it, more with every level
				if (random.nextFloat() < 0.15f * d.level())
					level.addParticle(ParticleTypes.ENCHANT, x + (random.nextDouble() - 0.5) * 1.2, y + 0.5 + random.nextDouble() * 0.4, z + (random.nextDouble() - 0.5) * 1.2, 0, -0.5, 0);
				if (d.level() >= 4 && random.nextFloat() < 0.06f) level.addParticle(ParticleTypes.END_ROD, x, y + 0.15, z, 0, 0.015, 0);
			}
		}
	}
}
