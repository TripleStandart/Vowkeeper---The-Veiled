package net.veiled.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleSupplier;

/**
 * What a kindled candle gives when its vow is kept (a boon) and costs when it's missed (a toll), by the vow's
 * difficulty and scaled by the candle's level. Saved as config/vowkeeper_veiled_candles.json.
 *
 * Scale: kept on a Vow Altar 1, kept elsewhere 0.5; missed on the Altar 1, missed elsewhere (candle lost) 2.
 * Boons may roll chances (randomness only on rewards); tolls never do, and can't hurt or kill.
 */
public final class Boons {
	private Boons() {}

	/** one part of a boon or toll */
	public static final class Gift {
		/** effect | xp | item | book | cache | vesper (boons); effect | xpdrain | shun (tolls) */
		public String type;
		/** effect id ("minecraft:haste") or item id ("minecraft:emerald"); cache: common / uncommon / rare / legendary */
		public String id;
		/** effect strength: 0 = I, 1 = II ... */
		public int amplifier;
		/** from this candle level on the effect is one step stronger (0 = never) */
		public int strongerFrom;
		/** effect length in seconds for each candle level */
		public double secondsPerLevel;
		/** xp points / items / days for each candle level */
		public double perLevel;
		/** chance in % = chanceBase + chancePerLevel x level (both 0 = always). Ignored for tolls. */
		public double chanceBase, chancePerLevel;
		/** only from this candle level on */
		public int fromLevel = 1;
		/** book: highest enchantment level is the enchantment's own maximum ("max") or the candle's level ("level") */
		public String bookLevel;

		public Gift() {}

		static Gift of(String type, String id) { Gift g = new Gift(); g.type = type; g.id = id; return g; }
		Gift amp(int a) { amplifier = a; return this; }
		Gift stronger(int lv) { strongerFrom = lv; return this; }
		Gift secs(double s) { secondsPerLevel = s; return this; }
		Gift per(double n) { perLevel = n; return this; }
		Gift chance(double base, double per) { chanceBase = base; chancePerLevel = per; return this; }
		Gift from(int lv) { fromLevel = lv; return this; }
	}

	/** a boon or toll: its name (shown in the reveal), a line of flavour, and its parts */
	public static final class Rite {
		public String name, nameDe, flavour, flavourDe;
		public List<Gift> gifts = new ArrayList<>();

		public Rite() {}

		Rite(String name, String nameDe, String flavour, String flavourDe, Gift... gifts) {
			this.name = name; this.nameDe = nameDe; this.flavour = flavour; this.flavourDe = flavourDe;
			this.gifts = new ArrayList<>(List.of(gifts));
		}

		public String name() { return L.de() && nameDe != null && !nameDe.isBlank() ? nameDe : name; }
		public String flavour() { return L.de() && flavourDe != null && !flavourDe.isBlank() ? flavourDe : flavour; }
	}

	/** the whole candles file */
	public static final class Table {
		public List<String> _help = new ArrayList<>();
		/** a candle's share of the vow's reward, in %: base + perLevel x level (on the Altar; half elsewhere) */
		public int powerBase = 10, powerPerLevel = 5;
		/** Debt for breaking a burning candle off the Altar, per level */
		public int breakDebtPerLevel = 15;
		/** boons by difficulty: trivial, easy, medium, hard, epic */
		public Map<String, Rite> boons = new LinkedHashMap<>();
		/** tolls by difficulty */
		public Map<String, Rite> tolls = new LinkedHashMap<>();

		public Table fill() {
			Table d = defaults();
			if (_help == null || _help.isEmpty()) _help = d._help;
			powerBase = clamp(powerBase, 0, 100);
			powerPerLevel = clamp(powerPerLevel, 0, 50);
			breakDebtPerLevel = clamp(breakDebtPerLevel, 0, 200);
			if (boons == null) boons = new LinkedHashMap<>();
			if (tolls == null) tolls = new LinkedHashMap<>();
			for (String k : GRADES) {
				boons.putIfAbsent(k, d.boons.get(k));
				tolls.putIfAbsent(k, d.tolls.get(k));
			}
			return this;
		}
	}

	public static final String[] GRADES = {"trivial", "easy", "medium", "hard", "epic"};

	/** effects a toll may never use: anything that hurts, lifts you up to fall, or brings mobs */
	public static final Set<String> HARMFUL = Set.of("minecraft:instant_damage", "minecraft:wither", "minecraft:poison",
		"minecraft:levitation", "minecraft:bad_omen", "minecraft:raid_omen", "minecraft:trial_omen", "minecraft:infested",
		"minecraft:oozing", "minecraft:weaving", "minecraft:wind_charged", "minecraft:blindness");

	private static volatile Table active = defaults();

	public static Table get() { return active; }

	public static void use(Table t) {
		if (t == null) return;
		active = t.fill();
		Kindle.POWER_BASE = active.powerBase;
		Kindle.POWER_PER_LEVEL = active.powerPerLevel;
		Kindle.BREAK_DEBT = active.breakDebtPerLevel;
	}

	public static String gradeKey(int grade) { return GRADES[Math.max(1, Math.min(5, grade)) - 1]; }

	// ------------------------------------------------------------------ resolving

	/** one concrete outcome, ready to hand out */
	public record Outcome(String type, String id, int amount, int amplifier, int ticks, String bookLevel) {}

	/**
	 * What a boon or toll gives for a candle of this level.
	 * @param scale 1 on the Altar; 0.5 for a boon kept elsewhere; 2 for a toll whose candle was lost
	 * @param rnd   0..1 random numbers (only used for boons)
	 */
	public static List<Outcome> resolve(Rite rite, int level, double scale, boolean toll, DoubleSupplier rnd) {
		List<Outcome> out = new ArrayList<>();
		if (rite == null || rite.gifts == null) return out;
		int lv = Kindle.clamp(level);
		for (Gift g : rite.gifts) {
			if (g == null || g.type == null || lv < Math.max(1, g.fromLevel)) continue;
			String type = g.type.toLowerCase();
			if (toll && !(type.equals("effect") || type.equals("xpdrain") || type.equals("shun"))) continue;
			if (!toll && (type.equals("xpdrain") || type.equals("shun"))) continue;
			if (toll && type.equals("effect") && (g.id == null || HARMFUL.contains(g.id))) continue;
			if (!toll && (g.chanceBase > 0 || g.chancePerLevel > 0)) {
				double chance = Math.min(100, (g.chanceBase + g.chancePerLevel * lv) * Math.min(1, scale));
				if (rnd.getAsDouble() * 100 >= chance) continue;
			}
			int amp = Math.max(0, Math.min(4, g.amplifier + (g.strongerFrom > 0 && lv >= g.strongerFrom ? 1 : 0)));
			int ticks = (int) Math.round(g.secondsPerLevel * lv * scale * 20);
			int amount = g.perLevel <= 0 ? 1 : Math.max(1, (int) Math.round(g.perLevel * lv * scale));
			switch (type) {
				case "effect" -> { if (g.id != null && ticks >= 20) out.add(new Outcome("effect", g.id, 1, amp, Math.min(ticks, 20 * 60 * 120), null)); }
				case "xp", "xpdrain" -> out.add(new Outcome(type, null, Math.min(amount, 5000), 0, 0, null));
				case "item" -> { if (g.id != null) out.add(new Outcome("item", g.id, Math.min(amount, 256), 0, 0, null)); }
				case "book" -> out.add(new Outcome("book", null, Math.min(amount, 4), 0, 0, "level".equals(g.bookLevel) ? "level:" + lv : "max"));
				case "cache" -> out.add(new Outcome("cache", g.id == null ? "common" : g.id, 1, 0, 0, null));
				case "vesper" -> out.add(new Outcome("vesper", null, lv, 0, 0, null));
				case "shun" -> out.add(new Outcome("shun", null, Math.min(amount, 30), 0, 0, null));
				default -> { }
			}
		}
		return out;
	}

	/** a short description without rolling: "Forge Ember: Haste I 6 min, Emerald x3, Common Cache (36 %)" */
	public static String summary(Rite rite, int level, double scale, boolean toll) {
		if (rite == null) return "";
		List<String> parts = new ArrayList<>();
		int lv = Kindle.clamp(level);
		for (Gift g : rite.gifts) {
			if (g == null || g.type == null) continue;
			List<Outcome> one = resolve(single(g), lv, scale, toll, () -> 0.0);
			if (one.isEmpty()) continue;
			Outcome o = one.get(0);
			String text = switch (o.type()) {
				case "effect" -> pretty(o.id()) + (o.amplifier() > 0 ? " " + Kindle.roman(o.amplifier() + 1) : "") + " " + minutes(o.ticks());
				case "xp" -> "+" + o.amount() + " XP";
				case "xpdrain" -> "-" + o.amount() + " XP";
				case "item" -> pretty(o.id()) + " x" + o.amount();
				case "book" -> L.t("an enchanted book");
				case "cache" -> L.f("%s Cache", L.t(pretty(o.id())));
				case "vesper" -> L.t("Vesper may come");
				case "shun" -> L.f("Vesper stays away %s days", o.amount());
				default -> null;
			};
			if (text == null) continue;
			if (!toll && (g.chanceBase > 0 || g.chancePerLevel > 0)) {
				double c = Math.min(100, (g.chanceBase + g.chancePerLevel * lv) * Math.min(1, scale));
				if (c < 100) text += " (" + Math.round(c) + " %)";
			}
			parts.add(text);
		}
		return rite.name() + (parts.isEmpty() ? "" : ": " + String.join(", ", parts));
	}

	private static Rite single(Gift g) { Rite r = new Rite(); r.gifts = new ArrayList<>(List.of(g)); return r; }

	/** "minecraft:fire_resistance" -> "Fire Resistance" (then German through L.t) */
	public static String pretty(String id) {
		if (id == null) return "";
		String key = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		StringBuilder b = new StringBuilder();
		for (String w : key.split("_")) {
			if (w.isEmpty()) continue;
			if (b.length() > 0) b.append(' ');
			b.append(w.equals("of") || w.equals("the") ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1));
		}
		return L.t(b.toString());
	}

	static String minutes(int ticks) {
		int s = Math.max(1, ticks / 20);
		if (s < 120) return s + " s";
		int m = Math.round(s / 60f);
		return m < 60 ? m + " min" : (m / 60) + " h" + (m % 60 > 0 ? " " + (m % 60) + " min" : "");
	}

	static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

	// ------------------------------------------------------------------ the built-in boons and tolls

	public static Table defaults() {
		Table t = new Table();
		t._help = new ArrayList<>(List.of(
			"Boons are given when a kindled vow is kept, tolls when it's missed. Pick them by the vow's difficulty.",
			"Every number is per candle level (I-V). On a Vow Altar: as written. Kept elsewhere: half. Missed elsewhere (candle lost): double.",
			"Gift types for boons: effect, xp, item, book (enchanted book), cache (Vowkeeper cache: common/uncommon/rare/legendary), vesper (the Veiled Trader may come).",
			"Gift types for tolls: effect, xpdrain (takes experience points), shun (Vesper stays away for perLevel x level days). Tolls ignore chances and can't use harmful effects.",
			"effect: id, amplifier (0 = I), strongerFrom (level that adds +1), secondsPerLevel.  xp/item/xpdrain/shun: perLevel.  chanceBase + chancePerLevel: % chance (boons only).",
			"fromLevel: only from this candle level on. bookLevel: \"max\" or \"level\". Type /veiled reload after editing."));
		t.boons.put("trivial", new Rite("Hearthlight", "Herdlicht",
			"A small warmth, kept faithfully.", "Eine kleine Wärme, treu gehütet.",
			Gift.of("xp", null).per(8),
			Gift.of("effect", "minecraft:regeneration").secs(8)));
		t.boons.put("easy", new Rite("Gilded Wick", "Vergoldeter Docht",
			"The flame leaves a little gold behind.", "Die Flamme lässt ein wenig Gold zurück.",
			Gift.of("effect", "minecraft:luck").secs(120),
			Gift.of("item", "minecraft:gold_nugget").per(3),
			Gift.of("item", "minecraft:golden_carrot").per(1).chance(0, 12)));
		t.boons.put("medium", new Rite("Forge Ember", "Schmiedeglut",
			"Your hands remember the heat of the work.", "Deine Hände erinnern sich an die Hitze der Arbeit.",
			Gift.of("effect", "minecraft:haste").secs(120).stronger(4),
			Gift.of("effect", "minecraft:fire_resistance").secs(60),
			Gift.of("item", "minecraft:emerald").per(1),
			Gift.of("cache", "common").chance(0, 12)));
		t.boons.put("hard", new Rite("Soulflame", "Seelenflamme",
			"Blue fire walks with you a while.", "Blaues Feuer geht eine Weile mit dir.",
			Gift.of("effect", "minecraft:strength").secs(90),
			Gift.of("effect", "minecraft:speed").secs(90).stronger(5),
			Gift.of("xp", null).per(25),
			bookOf(0, 20),
			Gift.of("cache", "uncommon").from(3)));
		t.boons.put("epic", new Rite("Violet Vespers", "Violette Vesper",
			"Somewhere, seven candles are lit for you.", "Irgendwo werden sieben Kerzen für dich entzündet.",
			Gift.of("effect", "minecraft:hero_of_the_village").secs(600).stronger(3),
			Gift.of("effect", "minecraft:absorption").amp(1).secs(60),
			Gift.of("xp", null).per(50),
			Gift.of("vesper", null).chance(40, 12),
			Gift.of("cache", "rare").from(5)));

		t.tolls.put("trivial", new Rite("Guttering", "Flackern",
			"A small flame, a small hunger.", "Eine kleine Flamme, ein kleiner Hunger.",
			Gift.of("effect", "minecraft:hunger").secs(20)));
		t.tolls.put("easy", new Rite("Leaden Wick", "Bleierner Docht",
			"Your hands grow heavy with what you didn't do.", "Deine Hände werden schwer von dem, was du nicht getan hast.",
			Gift.of("effect", "minecraft:mining_fatigue").secs(45)));
		t.tolls.put("medium", new Rite("Cold Wax", "Kaltes Wachs",
			"The wax sets around your feet.", "Das Wachs erstarrt um deine Füße.",
			Gift.of("effect", "minecraft:slowness").secs(45),
			Gift.of("effect", "minecraft:weakness").secs(45)));
		t.tolls.put("hard", new Rite("Soot in the Eyes", "Ruß in den Augen",
			"The smoke of the dead flame follows you.", "Der Rauch der toten Flamme folgt dir.",
			Gift.of("effect", "minecraft:darkness").secs(15),
			Gift.of("effect", "minecraft:unluck").secs(180),
			Gift.of("xpdrain", null).per(15)));
		t.tolls.put("epic", new Rite("The Veil Turns Away", "Der Schleier wendet sich ab",
			"Seven candles go out at once, somewhere far away.", "Irgendwo weit fort verlöschen sieben Kerzen zugleich.",
			Gift.of("effect", "minecraft:weakness").amp(1).secs(60),
			Gift.of("effect", "minecraft:slowness").secs(60),
			Gift.of("effect", "minecraft:mining_fatigue").amp(1).secs(60),
			Gift.of("xpdrain", null).per(30),
			Gift.of("shun", null).per(1)));
		return t;
	}

	private static Gift bookOf(double base, double per) {
		Gift g = Gift.of("book", null).chance(base, per);
		g.bookLevel = "max";
		return g;
	}
}
