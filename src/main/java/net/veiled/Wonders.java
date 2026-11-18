package net.veiled;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import net.veiled.core.Kindle;
import net.veiled.core.L;
import net.veiled.core.VesperDeals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Makes the special things: enchanted books, enchanted gear, levelled candles, and looks up effects by id. */
public final class Wonders {
	private Wonders() {}

	public static Optional<Holder.Reference<MobEffect>> effect(String id) {
		try { return BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(id)); }
		catch (Exception e) { return Optional.empty(); }
	}

	/** an enchanted book with one random enchantment (never a curse) */
	public static ItemStack book(ServerLevel level, RandomSource rnd, int maxLevelCap) {
		Registry<Enchantment> reg = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		List<Holder.Reference<Enchantment>> all = new ArrayList<>();
		reg.listElements().forEach(h -> { if (!h.is(EnchantmentTags.CURSE)) all.add(h); });
		if (all.isEmpty()) return ItemStack.EMPTY;
		Holder.Reference<Enchantment> h = all.get(rnd.nextInt(all.size()));
		int max = h.value().getMaxLevel();
		int lv = maxLevelCap > 0 ? Math.max(1, Math.min(max, maxLevelCap)) : max;
		return EnchantmentHelper.createBook(new EnchantmentInstance(h, lv));
	}

	/** an item enchanted like at an enchanting table of this power (30 = a full table) */
	public static ItemStack gear(ServerLevel level, RandomSource rnd, String id, int power) {
		ItemStack st = Compat.stack(id, 1);
		if (st.isEmpty()) return st;
		try {
			return EnchantmentHelper.enchantItem(rnd, st, Math.max(1, Math.min(50, power)), level.registryAccess(), Optional.empty());
		} catch (Exception e) {
			Veiled.LOG.warn("Couldn't enchant {}", id, e);
			return st;
		}
	}

	/** blank Vow Candles of a level */
	public static ItemStack candle(int level, int count) {
		ItemStack st = new ItemStack(Content.VOW_CANDLE, Math.max(1, Math.min(16, count)));
		CandleLedger.write(st, CandleData.blank(Kindle.clamp(level)));
		return st;
	}

	/** what one of Vesper's deals hands over */
	public static ItemStack make(ServerLevel level, RandomSource rnd, VesperDeals.Deal d) {
		String kind = d.kind == null ? "item" : d.kind.toLowerCase(Locale.ROOT);
		return switch (kind) {
			case "book" -> book(level, rnd, 0);
			case "gear" -> gear(level, rnd, d.id, d.enchantLevel);
			case "candle" -> candle(d.level, d.count);
			default -> Compat.stack(d.id == null ? "minecraft:air" : d.id, Math.max(1, d.count));
		};
	}

	/** a short name for the reveal: "Haste II", "Hero of the Village" (English, then German through L.t) */
	public static String effectName(String id, int amp) {
		String key = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		StringBuilder b = new StringBuilder();
		for (String w : key.split("_")) {
			if (w.isEmpty()) continue;
			if (b.length() > 0) b.append(' ');
			b.append(w.equals("of") || w.equals("the") ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1));
		}
		String name = L.t(b.toString());
		return amp <= 0 ? name : name + " " + Kindle.roman(amp + 1);
	}

	/** "45 s", "3 min", "1 h 20 min" */
	public static String time(int ticks) {
		int s = Math.max(1, ticks / 20);
		if (s < 120) return s + " s";
		int m = Math.round(s / 60f);
		return m < 60 ? m + " min" : (m / 60) + " h" + (m % 60 > 0 ? " " + (m % 60) + " min" : "");
	}
}
