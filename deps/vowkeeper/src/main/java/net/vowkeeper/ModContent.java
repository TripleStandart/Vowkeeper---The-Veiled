package net.vowkeeper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

/** The Vowbook (opens the journal anywhere) and the Vow Altar (a placeable block that opens it too). */
public final class ModContent {
	private ModContent() {}

	/** set by the client half: opens the Vowbook screen */
	public static Runnable clientOpener = () -> { };

	public static class VowbookItem extends Item {
		public VowbookItem(Properties p) { super(p); }

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (level.isClientSide()) clientOpener.run();
			return InteractionResult.SUCCESS;
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
			out.accept(Component.literal("Your vows, rewards and losses. Use it, or press K.").withColor(0xC8B88A));
		}
	}

	/** opens the Vowbook on its Timer tab (set by the client half) */
	public static Runnable clientTimerOpener = () -> { };

	/** The Potato Timer: a pomodoro timer (Minecraft has no tomatoes). Use it to open the Vowbook's Timer tab. */
	public static class PotatoTimerItem extends Item {
		public PotatoTimerItem(Properties p) { super(p); }

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (level.isClientSide()) clientTimerOpener.run();
			return InteractionResult.SUCCESS;
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
			out.accept(Component.literal("Focus sessions with breaks. Every finished session pays Favor.").withColor(0xC8B88A));
		}
	}

	public static class VowAltarBlock extends Block {
		private static final VoxelShape SHAPE = Shapes.or(
			Block.box(1, 0, 1, 15, 3, 15),
			Block.box(4, 3, 4, 12, 11, 12),
			Block.box(2, 11, 2, 14, 14, 14));

		public VowAltarBlock(Properties p) { super(p); }

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }

		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (level.isClientSide()) clientOpener.run();
			return InteractionResult.SUCCESS;
		}
	}

	public static Item VOWBOOK;
	public static Item POTATO_TIMER;
	public static Block VOW_ALTAR;
	public static Item VOW_ALTAR_ITEM;

	public static void register() {
		ResourceKey<Item> bookKey = ResourceKey.create(Registries.ITEM, McCompat.id("vowbook"));
		VOWBOOK = Registry.register(BuiltInRegistries.ITEM, bookKey,
			new VowbookItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON).setId(bookKey)));

		ResourceKey<Item> potatoKey = ResourceKey.create(Registries.ITEM, McCompat.id("potato_timer"));
		POTATO_TIMER = Registry.register(BuiltInRegistries.ITEM, potatoKey,
			new PotatoTimerItem(new Item.Properties().stacksTo(1).setId(potatoKey)));

		ResourceKey<Block> altarKey = ResourceKey.create(Registries.BLOCK, McCompat.id("vow_altar"));
		VOW_ALTAR = Registry.register(BuiltInRegistries.BLOCK, altarKey,
			new VowAltarBlock(BlockBehaviour.Properties.of().strength(1.5f, 6f).sound(SoundType.STONE).noOcclusion()
				.lightLevel(s -> 7).setId(altarKey)));
		ResourceKey<Item> altarItemKey = ResourceKey.create(Registries.ITEM, McCompat.id("vow_altar"));
		VOW_ALTAR_ITEM = Registry.register(BuiltInRegistries.ITEM, altarItemKey,
			new BlockItem(VOW_ALTAR, new Item.Properties().useBlockDescriptionPrefix().setId(altarItemKey)));
	}
}
