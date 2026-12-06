package net.veiled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import net.veiled.core.Days;
import net.veiled.core.Kindle;
import net.veiled.core.L;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Vow Candle. Blank, it waits for a vow: hold it when you speak to one of the Veiled and kindle a vow into it.
 * It can be placed anywhere (up to four share a block) and picked up again with an empty hand. On a Vow Altar a
 * kindled candle burns alone and can't be taken off while its vow is open: breaking it breaks the vow.
 */
public class VowCandleItem extends Item {

	/** the client's player (set by the client half), so a vow's title shows only to its owner */
	public static Supplier<UUID> clientPlayer = () -> null;

	public VowCandleItem(Properties p) { super(p); }

	@Override
	public Component getName(ItemStack stack) {
		CandleData d = CandleLedger.data(stack);
		return Component.translatable(d.kindled() ? "item.vowkeeper_veiled.vow_candle.kindled" : "item.vowkeeper_veiled.vow_candle.leveled", Kindle.roman(d.level()));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		CandleData d = CandleLedger.data(stack);
		int lv = Kindle.clamp(d.level());
		out.accept(Component.literal(L.f("Level %s  -  power +%s %%", Kindle.roman(lv), Kindle.power(lv))).withColor(0xFFD86A));
		if (!d.kindled()) {
			out.accept(Component.literal(L.t("Hold it when you speak to one of the Veiled to kindle a vow into it.")).withColor(0xC8B88A));
			return;
		}
		UUID me = clientPlayer.get();
		boolean mine = me != null && me.toString().equals(d.owner());
		out.accept(Component.literal(mine ? L.f("Vow: %s", d.title()) : L.t("A sealed vow")).withColor(Kindle.color(d.grade())));
		if (mine) {
			String when = d.deadline() > 0 ? L.f("Deadline in %s", Days.span(d.deadline() - System.currentTimeMillis())) : L.t("No deadline");
			out.accept(Component.literal(when).withColor(0xB3A787));
		}
		if (d.renames() > 0)
			out.accept(Component.literal(L.f("Its name's bond: %s%s %% on kept vows (named %s times)", d.bond() >= 0 ? "+" : "", d.bond(), d.renames()))
				.withColor(d.bond() >= 0 ? 0xC9A2FF : 0xEF7A68));
		out.accept(Component.literal(d.renames() == 0 ? L.t("Name it on an anvil: the first name binds it and its vows pay more.")
			: L.t("Another name is a gamble: the bond may grow, or fall a little more often and a little harder.")).withColor(0x9A8F78));
		out.accept(Component.literal(L.t("On a Vow Altar when it's kept: full effect, +1 level. Elsewhere: half.")).withColor(0x8FD27A));
		out.accept(Component.literal(L.t("Missed: on the Altar it loses a level; anywhere else it is lost.")).withColor(0xEF7A68));
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		Level level = ctx.getLevel();
		Player player = ctx.getPlayer();
		BlockPos pos = ctx.getClickedPos();
		Direction face = ctx.getClickedFace();
		ItemStack st = ctx.getItemInHand();
		BlockState clicked = level.getBlockState(pos);
		CandleData d = CandleLedger.data(st);

		// another candle on a candle cluster (not on the Altar), up to four
		boolean fifth = clicked.is(Content.VOW_CANDLE_BLOCK) && clicked.getValue(VowCandleBlock.CANDLES) == 4;
		if (clicked.is(Content.VOW_CANDLE_BLOCK) && clicked.getValue(VowCandleBlock.CANDLES) >= 5) {
			if (!level.isClientSide() && player instanceof ServerPlayer sp) Compat.actionBar(sp, "Five candles are the most one block holds.", 0xC58CFF);
			return InteractionResult.FAIL;
		}
		if (clicked.is(Content.VOW_CANDLE_BLOCK) && !clicked.getValue(VowCandleBlock.ON_ALTAR) && (clicked.getValue(VowCandleBlock.CANDLES) < 4 || fifth)) {
			if (!level.isClientSide() && level.getBlockEntity(pos) instanceof VowCandleBlockEntity be) {
				be.add(st.copyWithCount(1));
				level.setBlock(pos, VowCandleBlock.stateFor(clicked, be), 3);
				be.changed();
				placed(level, pos, player, st);
			}
			return InteractionResult.SUCCESS;
		}

		boolean altar = face == Direction.UP && Content.isAltarBlock(clicked);
		BlockPos target = altar ? pos.above() : clicked.canBeReplaced() ? pos : pos.relative(face);
		if (!level.getBlockState(target).canBeReplaced()) return InteractionResult.FAIL;
		if (altar && !d.kindled()) {
			// a blank candle on a Vow Altar: ask the Votary who works there to mend it
			if (!level.isClientSide() && player instanceof ServerPlayer sp) Mending.start(sp, pos);
			return InteractionResult.SUCCESS;
		}
		if (altar) {
			String why = null;
			if (player != null && !player.getUUID().toString().equals(d.owner())) why = "This candle carries someone else's vow.";
			else if (!level.isClientSide() && !CandleLedger.burning(st)) why = "Its vow is over. Kindle a new one first.";
			if (why != null) {
				if (!level.isClientSide() && player instanceof ServerPlayer sp) Compat.actionBar(sp, why, 0xEF7A68);
				return InteractionResult.FAIL;
			}
		}
		BlockState place = Content.VOW_CANDLE_BLOCK.defaultBlockState()
			.setValue(VowCandleBlock.ON_ALTAR, altar)
			.setValue(VowCandleBlock.LIT_1, d.kindled());
		if (!place.canSurvive(level, target)) return InteractionResult.FAIL;
		if (!level.isClientSide()) {
			level.setBlock(target, place.setValue(VowCandleBlock.DROP, VowCandleBlock.drop(level, target, altar)), 3);
			if (level.getBlockEntity(target) instanceof VowCandleBlockEntity be) {
				be.add(st.copyWithCount(1));
				level.setBlock(target, VowCandleBlock.stateFor(level.getBlockState(target), be), 3);
				be.changed();
			}
			if (altar && level instanceof ServerLevel sl) {
				CandleLedger.placedOnAltar(d.id(), Compat.dimId(sl), target);
				if (player instanceof ServerPlayer sp) Compat.actionBar(sp, "It burns on the Altar. Keep the vow and it grows; break it off and the vow breaks.", 0xFFD86A);
				Compat.sound(sl, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, SoundEvents.FIRECHARGE_USE, 0.4f, 1.6f);
			}
			placed(level, target, player, st);
		}
		return InteractionResult.SUCCESS;
	}

	static void placed(Level level, BlockPos pos, Player player, ItemStack st) {
		level.playSound(null, pos, SoundEvents.CANDLE_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1f, 1f);
		if (player == null || !player.getAbilities().instabuild) st.shrink(1);
	}
}
