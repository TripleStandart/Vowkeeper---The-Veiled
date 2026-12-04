package net.veiled;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import net.fabricmc.fabric.api.event.registry.RegistryEntryAddedCallback;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.world.poi.PoiHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Items, the Hooded Pilgrim, and the Votary profession (with the Vow Altar as its workstation). */
public final class Content {
	private Content() {}

	public static class TipItem extends Item {
		final String tip;
		public TipItem(Properties p, String tip) { super(p); this.tip = tip; }

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
			out.accept(Component.translatable(tip).withColor(0xC8B88A));
		}
	}

	/** Using a Litany Scroll speaks your mantra aloud (to you only). */
	public static class ScrollItem extends TipItem {
		public ScrollItem(Properties p) { super(p, "item.vowkeeper_veiled.litany_scroll.tip"); }

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (!level.isClientSide() && player instanceof ServerPlayer sp) Server.playScroll(sp);
			return InteractionResult.SUCCESS;
		}
	}

	public static Item VOW_CANDLE, VEILED_WAX, LITANY_SCROLL, PILGRIM_COMPASS;
	public static net.minecraft.core.component.DataComponentType<CandleData> CANDLE_DATA;
	public static VowCandleBlock VOW_CANDLE_BLOCK;
	public static net.minecraft.world.level.block.entity.BlockEntityType<VowCandleBlockEntity> CANDLE_BE;
	public static EntityType<Pilgrim> PILGRIM;
	public static EntityType<Vesper> VESPER;

	public static final ResourceKey<VillagerProfession> VOTARY_KEY = ResourceKey.create(Registries.VILLAGER_PROFESSION, Compat.id("votary"));
	/** one workstation type per altar block (the stand-alone mod may bring its own altar): altar_1 .. altar_4 */
	public static final List<ResourceKey<PoiType>> POI_KEYS = new ArrayList<>();
	static final int MAX_ALTARS = 4;
	static final Set<String> altarIds = new HashSet<>();
	static int nextPoi = 1;

	static Item item(String name, Item.Properties props, java.util.function.Function<Item.Properties, Item> make) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Compat.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, make.apply(props.setId(key)));
	}

	public static void register(List<String> altarBlocks) {
		CANDLE_DATA = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Compat.id("candle"),
			net.minecraft.core.component.DataComponentType.<CandleData>builder().persistent(CandleData.CODEC).networkSynchronized(CandleData.STREAM_CODEC).cacheEncoding().build());
		ResourceKey<net.minecraft.world.level.block.Block> bk = ResourceKey.create(Registries.BLOCK, Compat.id("vow_candle"));
		VOW_CANDLE_BLOCK = Registry.register(BuiltInRegistries.BLOCK, bk, new VowCandleBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
			.setId(bk).noOcclusion().instabreak().sound(net.minecraft.world.level.block.SoundType.CANDLE)
			.lightLevel(VowCandleBlock::light)));
		CANDLE_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Compat.id("vow_candle"),
			net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(VowCandleBlockEntity::new, VOW_CANDLE_BLOCK).build());
		VOW_CANDLE = item("vow_candle", new Item.Properties().stacksTo(16).component(CANDLE_DATA, CandleData.BLANK), VowCandleItem::new);
		VEILED_WAX = item("veiled_wax", new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON), p -> new TipItem(p, "item.vowkeeper_veiled.veiled_wax.tip"));
		LITANY_SCROLL = item("litany_scroll", new Item.Properties().stacksTo(1), ScrollItem::new);
		PILGRIM_COMPASS = item("pilgrim_compass", new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON).component(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true), p -> new TipItem(p, "item.vowkeeper_veiled.pilgrim_compass.tip"));

		ResourceKey<EntityType<?>> pk = ResourceKey.create(Registries.ENTITY_TYPE, Compat.id("pilgrim"));
		PILGRIM = Registry.register(BuiltInRegistries.ENTITY_TYPE, pk,
			EntityType.Builder.<Pilgrim>of(Pilgrim::new, MobCategory.CREATURE).sized(0.6f, 1.95f).clientTrackingRange(10).build(pk));
		FabricDefaultAttributeRegistry.register(PILGRIM, Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.45).add(Attributes.FOLLOW_RANGE, 32));

		ResourceKey<EntityType<?>> vk = ResourceKey.create(Registries.ENTITY_TYPE, Compat.id("vesper"));
		VESPER = Registry.register(BuiltInRegistries.ENTITY_TYPE, vk,
			EntityType.Builder.<Vesper>of(Vesper::new, MobCategory.CREATURE).sized(0.6f, 2.05f).clientTrackingRange(10).build(vk));
		FabricDefaultAttributeRegistry.register(VESPER, Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.4).add(Attributes.FOLLOW_RANGE, 32));

		for (int i = 1; i <= MAX_ALTARS; i++) POI_KEYS.add(ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, Compat.id("altar_" + i)));
		Registry.register(BuiltInRegistries.VILLAGER_PROFESSION, VOTARY_KEY, Compat.makeProfession(
			Component.translatable("entity.vowkeeper_veiled.villager.votary"),
			Content::isAltarPoi,
			SoundEvents.AMETHYST_BLOCK_CHIME));

		// the altar blocks: those registered already, and those other mods register later (mods load in any order)
		for (String id : altarBlocks) {
			Block b = Compat.block(id);
			if (b != null) addAltar(id, b);
		}
		RegistryEntryAddedCallback.event(BuiltInRegistries.BLOCK).register((rawId, id, block) -> {
			if (altarBlocks.contains(id.toString())) addAltar(id.toString(), block);
		});
	}

	static boolean isAltarPoi(Holder<PoiType> h) {
		for (ResourceKey<PoiType> k : POI_KEYS) if (h.is(k)) return true;
		return false;
	}

	static void addAltar(String id, Block b) {
		if (altarIds.contains(id) || nextPoi > MAX_ALTARS) return;
		altarIds.add(id);
		Identifier poi = Compat.id("altar_" + nextPoi++);
		PoiHelper.register(poi, 1, 1, b);
		Veiled.LOG.info("The Votary can work at {} ({})", id, poi);
	}

	public static boolean isAltarBlock(net.minecraft.world.level.block.state.BlockState s) {
		for (String id : altarIds) {
			Block b = Compat.block(id);
			if (b != null && s.is(b)) return true;
		}
		return false;
	}
}
