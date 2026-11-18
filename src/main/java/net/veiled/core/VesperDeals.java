package net.veiled.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * Vesper, the Veiled Trader: what she brings. She comes when an epic vow kindled into a candle is kept (the candle's
 * level makes her more likely to come and her wares better). Saved as config/vowkeeper_veiled_vesper.json.
 */
public final class VesperDeals {
	private VesperDeals() {}

	public static final class Deal {
		/** item | book (random enchanted book) | gear (an item enchanted at random, at enchantLevel) | candle (a blank Vow Candle) */
		public String kind = "item";
		/** item id (item, gear); for candle: ignored */
		public String id;
		public int count = 1;
		/** gear: enchanting power, like an enchanting table's level (30 = a full table) */
		public int enchantLevel = 30;
		/** candle: its level */
		public int level = 1;
		/** price in emeralds: lowest and highest (picked at random, then her discount) */
		public int priceMin = 4, priceMax = 8;
		/** an optional second price, e.g. "vowkeeper_veiled:veiled_wax 1" */
		public String extraCost;
		/** how often it shows up compared to the others */
		public int weight = 5;
		/** only from this candle level on */
		public int fromLevel = 1;
		/** how many times it can be bought */
		public int uses = 1;
		/** at most this many of this deal in one visit */
		public int maxPerVisit = 1;

		public Deal() {}

		static Deal item(String id, int count, int lo, int hi, int weight) {
			Deal d = new Deal(); d.id = id; d.count = count; d.priceMin = lo; d.priceMax = hi; d.weight = weight; return d;
		}
		Deal from(int lv) { fromLevel = lv; return this; }
		Deal per(int n) { maxPerVisit = n; return this; }
		Deal uses(int n) { uses = n; return this; }
		Deal extra(String s) { extraCost = s; return this; }
	}

	public static final class Table {
		public List<String> _help = new ArrayList<>();
		/** her name above her head and in messages */
		public String name = "Vesper, the Veiled Trader", nameDe = "Vesper, die Verhüllte Händlerin";
		/** real minutes she stays (she leaves sooner once everything is sold) */
		public int stayMinutes = 15;
		/** deals she brings: base + perLevel x candle level */
		public int dealsBase = 4, dealsPerLevel = 1;
		/** % off every price for each candle level */
		public int discountPerLevel = 5;
		/** she comes at most once per real day */
		public boolean oncePerDay = true;
		public List<Deal> deals = new ArrayList<>();

		public Table fill() {
			Table d = defaults();
			if (_help == null || _help.isEmpty()) _help = d._help;
			if (name == null || name.isBlank()) name = d.name;
			if (nameDe == null || nameDe.isBlank()) nameDe = d.nameDe;
			stayMinutes = Math.max(2, Math.min(120, stayMinutes));
			dealsBase = Math.max(1, Math.min(12, dealsBase));
			dealsPerLevel = Math.max(0, Math.min(3, dealsPerLevel));
			discountPerLevel = Math.max(0, Math.min(15, discountPerLevel));
			if (deals == null || deals.isEmpty()) deals = d.deals;
			return this;
		}

		public String name() { return L.de() ? nameDe : name; }
	}

	private static volatile Table active = defaults();

	public static Table get() { return active; }

	public static void use(Table t) { if (t != null) active = t.fill(); }

	/** one deal picked for this visit, with its price */
	public record Pick(Deal deal, int price) {}

	/** draws this visit's deals for a candle of this level (randomness is fine here: these are rewards) */
	public static List<Pick> draw(Table t, int level, DoubleSupplier rnd) {
		int lv = Kindle.clamp(level);
		int want = Math.min(12, t.dealsBase + t.dealsPerLevel * lv);
		List<Deal> pool = new ArrayList<>();
		for (Deal d : t.deals) if (d != null && d.weight > 0 && lv >= Math.max(1, d.fromLevel)) pool.add(d);
		Map<Deal, Integer> taken = new HashMap<>();
		List<Pick> out = new ArrayList<>();
		int guard = 0;
		while (out.size() < want && !pool.isEmpty() && guard++ < 200) {
			int total = 0;
			for (Deal d : pool) total += d.weight;
			double r = rnd.getAsDouble() * total;
			Deal chosen = pool.get(pool.size() - 1);
			for (Deal d : pool) { r -= d.weight; if (r < 0) { chosen = d; break; } }
			int n = taken.merge(chosen, 1, Integer::sum);
			if (n >= Math.max(1, chosen.maxPerVisit)) pool.remove(chosen);
			out.add(new Pick(chosen, price(t, chosen, lv, rnd.getAsDouble())));
		}
		return out;
	}

	/** a price between min and max, less her discount for the candle's level; at least 1 emerald, at most 64 */
	public static int price(Table t, Deal d, int level, double r) {
		int lo = Math.max(1, Math.min(d.priceMin, d.priceMax)), hi = Math.max(lo, Math.max(d.priceMin, d.priceMax));
		int base = lo + (int) Math.floor(r * (hi - lo + 1));
		double off = Math.min(0.75, t.discountPerLevel * Kindle.clamp(level) / 100.0);
		return Math.max(1, Math.min(64, (int) Math.round(Math.min(base, hi) * (1 - off))));
	}

	// ------------------------------------------------------------------ what she brings by default

	public static Table defaults() {
		Table t = new Table();
		t._help = new ArrayList<>(List.of(
			"Vesper comes when an epic vow kindled into a Vow Candle is kept (chance and level: see the epic boon in vowkeeper_veiled_candles.json).",
			"She brings dealsBase + dealsPerLevel x candle level deals, drawn by weight from the list below, and takes discountPerLevel % off per level.",
			"kind: item (id, count) | book (a random enchanted book at its highest level, curses never) | gear (id enchanted at random with enchantLevel) | candle (a blank Vow Candle of 'level').",
			"priceMin/priceMax: emeralds. extraCost: an optional second price like \"vowkeeper_veiled:veiled_wax 1\". fromLevel: needs at least this candle level. uses: times it can be bought.",
			"Type /veiled reload after editing; /veiled vesper <level> calls her for testing."));
		List<Deal> d = t.deals;
		Deal book = new Deal(); book.kind = "book"; book.priceMin = 5; book.priceMax = 10; book.weight = 40; book.maxPerVisit = 3; d.add(book);
		for (String g : new String[]{"minecraft:diamond_pickaxe", "minecraft:diamond_sword", "minecraft:diamond_axe", "minecraft:diamond_shovel",
				"minecraft:diamond_helmet", "minecraft:diamond_chestplate", "minecraft:diamond_leggings", "minecraft:diamond_boots", "minecraft:bow", "minecraft:crossbow", "minecraft:fishing_rod"}) {
			Deal x = Deal.item(g, 1, 8, 14, 3); x.kind = "gear"; x.enchantLevel = 30; d.add(x);
		}
		Deal np = Deal.item("minecraft:netherite_pickaxe", 1, 22, 32, 2).from(5); np.kind = "gear"; np.enchantLevel = 30; d.add(np);
		Deal ns = Deal.item("minecraft:netherite_sword", 1, 22, 32, 2).from(5); ns.kind = "gear"; ns.enchantLevel = 30; d.add(ns);
		d.add(Deal.item("minecraft:totem_of_undying", 1, 8, 12, 6));
		d.add(Deal.item("minecraft:golden_apple", 3, 4, 7, 7));
		d.add(Deal.item("minecraft:enchanted_golden_apple", 1, 18, 26, 2).from(4));
		d.add(Deal.item("minecraft:heart_of_the_sea", 1, 10, 16, 3));
		d.add(Deal.item("minecraft:nautilus_shell", 3, 4, 6, 3));
		d.add(Deal.item("minecraft:trident", 1, 12, 18, 2));
		d.add(Deal.item("minecraft:netherite_scrap", 2, 10, 16, 4).from(3));
		d.add(Deal.item("minecraft:elytra", 1, 28, 40, 1).from(5));
		d.add(Deal.item("minecraft:heavy_core", 1, 18, 26, 1).from(4));
		d.add(Deal.item("minecraft:echo_shard", 4, 6, 10, 4));
		d.add(Deal.item("minecraft:shulker_shell", 2, 8, 12, 4));
		d.add(Deal.item("minecraft:experience_bottle", 16, 4, 8, 7).uses(2));
		d.add(Deal.item("minecraft:name_tag", 2, 3, 5, 5));
		d.add(Deal.item("minecraft:saddle", 1, 3, 5, 3));
		d.add(Deal.item("minecraft:diamond_horse_armor", 1, 6, 9, 2));
		d.add(Deal.item("minecraft:wind_charge", 16, 3, 5, 3));
		d.add(Deal.item("minecraft:sniffer_egg", 1, 6, 9, 2));
		d.add(Deal.item("minecraft:goat_horn", 1, 3, 5, 2));
		d.add(Deal.item("minecraft:music_disc_pigstep", 1, 6, 10, 2));
		d.add(Deal.item("minecraft:music_disc_otherside", 1, 6, 10, 2));
		d.add(Deal.item("minecraft:music_disc_relic", 1, 6, 10, 2));
		d.add(Deal.item("minecraft:music_disc_creator", 1, 8, 12, 1).from(3));
		for (String trim : new String[]{"silence", "ward", "eye", "spire", "rib", "vex", "wild", "flow", "bolt"})
			d.add(Deal.item("minecraft:" + trim + "_armor_trim_smithing_template", 1, 6, 12, 1));
		d.add(Deal.item("minecraft:netherite_upgrade_smithing_template", 1, 10, 16, 2).from(3));
		Deal c3 = Deal.item("vowkeeper_veiled:vow_candle", 2, 4, 6, 6); c3.kind = "candle"; c3.level = 3; d.add(c3);
		Deal c5 = Deal.item("vowkeeper_veiled:vow_candle", 1, 10, 14, 2).from(4); c5.kind = "candle"; c5.level = 5; d.add(c5);
		d.add(Deal.item("vowkeeper_veiled:veiled_wax", 4, 3, 5, 6));
		return t;
	}
}
