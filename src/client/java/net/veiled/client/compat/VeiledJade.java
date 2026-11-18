package net.veiled.client.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.veiled.CandleData;
import net.veiled.CandleLedger;
import net.veiled.Compat;
import net.veiled.VowCandleBlock;
import net.veiled.VowCandleBlockEntity;
import net.veiled.core.Days;
import net.veiled.core.Kindle;
import net.veiled.core.L;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade (only loaded when Jade is installed): looking at Vow Candles shows, for each candle, its name, level and power,
 * whether it carries a vow, and to the vow's owner the vow itself, its difficulty and deadline, and what will happen.
 */
public class VeiledJade implements IWailaPlugin {
	@Override
	public void registerClient(IWailaClientRegistration reg) {
		reg.registerBlockComponent(Candles.INSTANCE, VowCandleBlock.class);
	}

	enum Candles implements IBlockComponentProvider {
		INSTANCE;

		private static final Identifier UID = Compat.id("vow_candle");

		@Override
		public Identifier getUid() { return UID; }

		@Override
		public void appendTooltip(ITooltip tip, BlockAccessor acc, IPluginConfig config) {
			if (!(acc.getBlockEntity() instanceof VowCandleBlockEntity be)) return;
			boolean altar = acc.getBlockState().getValue(VowCandleBlock.ON_ALTAR);
			Player me = acc.getPlayer();
			if (altar) tip.add(Component.literal(L.t("Burning on a Vow Altar")).withColor(0xFFD86A));
			for (int i = 0; i < be.count(); i++) {
				ItemStack st = be.get(i);
				CandleData d = CandleLedger.data(st);
				int lv = Kindle.clamp(d.level());
				String name = st.getHoverName().getString();
				String head = be.count() > 1 ? (i + 1) + ". " + name : name;
				tip.add(Component.literal(head + "  " + L.f("(level %s, power +%s %%)", Kindle.roman(lv), Kindle.power(lv)))
					.withColor(d.kindled() ? Kindle.color(d.grade()) : 0xE8DCC0));
				if (!d.kindled()) {
					tip.add(Component.literal("  " + L.t("Blank: no vow. Hold it when you speak to one of the Veiled.")).withColor(0x9A8F78));
					continue;
				}
				boolean mine = me != null && me.getUUID().toString().equals(d.owner());
				if (!mine) {
					Player owner = null;
					try { owner = acc.getLevel().getPlayerByUUID(java.util.UUID.fromString(d.owner())); } catch (RuntimeException ignored) {}
					tip.add(Component.literal("  " + (owner != null ? L.f("A sealed vow of %s", owner.getName().getString()) : L.t("A sealed vow"))).withColor(0xB3A787));
					continue;
				}
				tip.add(Component.literal("  " + L.f("Vow: %s", d.title())).withColor(0xFFF2D0));
				tip.add(Component.literal("  " + L.t(Kindle.gradeName(d.grade()))).withColor(Kindle.color(d.grade())));
				long left = d.deadline() - System.currentTimeMillis();
				String when = d.deadline() <= 0 ? L.t("No deadline") : left > 0 ? L.f("Deadline in %s", Days.span(left)) : L.t("Deadline passed: settling soon");
				tip.add(Component.literal("  " + when).withColor(left > 0 && left < Days.HOUR * 3 ? 0xEF7A68 : 0xB3A787));
				if (altar) {
					tip.add(Component.literal("  " + L.f("Kept: full effect, rises to level %s", Kindle.roman(Math.min(Kindle.MAX_LEVEL, lv + 1)))).withColor(0x8FD27A));
					tip.add(Component.literal("  " + L.f("Missed: falls to level %s. Broken off: +%s Debt", Kindle.roman(Math.max(1, lv - 1)), Kindle.breakDebt(lv))).withColor(0xEF7A68));
				} else {
					tip.add(Component.literal("  " + L.t("Not on a Vow Altar: half effect if kept, lost if missed")).withColor(0xE0A050));
				}
			}
		}
	}
}
