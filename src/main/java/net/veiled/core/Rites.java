package net.veiled.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * The rules of the rites (design addendum 12). Pure Java, no game calls, so every number can be tested.
 * Rewards are only ever randomised on the reward side (the Pilgrim's offers); pledge outcomes and losses never are.
 */
public final class Rites {
	private Rites() {}

	public static final String WAX = "vowkeeper_veiled:veiled_wax", CANDLE = "vowkeeper_veiled:vow_candle",
		ECHO_SHARD = "minecraft:echo_shard", EMERALD = "minecraft:emerald";

	// ------------------------------------------------------------------ Votary ranks

	public static final String[] TITLES = {"Acolyte", "Cantor", "Celebrant", "Hierophant", "Oracle"};
	public static final int[] DEVOTION = {0, 10, 30, 70, 150};

	/** 1..5 */
	public static int level(int devotion) {
		int lv = 1;
		for (int i = 0; i < DEVOTION.length; i++) if (devotion >= DEVOTION[i]) lv = i + 1;
		return lv;
	}

	public static String title(int level) { return L.t(TITLES[Math.max(1, Math.min(5, level)) - 1]); }

	/** Devotion needed for the next rank, or -1 at Oracle */
	public static int nextAt(int level) { return level >= 5 ? -1 : DEVOTION[level]; }

	/** binds per day with a Votary of this rank (Oracle: no limit) */
	public static int bindLimit(int level) { return level >= 5 ? Integer.MAX_VALUE : level + 1; }

	public static final int PILGRIM_BINDS = 3;

	// Devotion each rite gives the Votary it was done with
	public static final int DEV_BIND = 1, DEV_KEPT = 3, DEV_KEPT_HARD = 2, DEV_KEPT_EPIC = 4, DEV_VIGIL = 5;

	public static int devotionForKept(int grade) { return DEV_KEPT + (grade == 4 ? DEV_KEPT_HARD : grade >= 5 ? DEV_KEPT_EPIC : 0); }

	// ------------------------------------------------------------------ pledges and rites

	public static final String VOTIVE = "votive", WEIGHTED = "weighted", VIGIL = "vigil", HASTE = "haste",
		ABSOLUTION = "absolution", ECHO = "echo", TWIN = "twin", OMEN = "omen";
	public static final String KINDLE = "kindle", MAKE = "make";
	// the Pilgrim's own rites
	public static final String BURDEN = "burden", WAXASH = "waxash", FRAGMENT = "fragment", GIFT = "gift", RAINVOW = "rainvow";

	/**
	 * @param rank the Votary rank that unlocks it (0 = only the Pilgrim)
	 * @param target "vow" | "habit" | "missed" | "trial" | "vault" | "none"
	 */
	public record Def(String id, String label, int rank, String target, String blurb) {
		public String label() { return Story.rite(id, "name", label); }
		public String blurb() { return Story.rite(id, "blurb", blurb); }
	}

	public static final List<Def> VOTARY_RITES = List.of(
		new Def(KINDLE, "Kindling", 1, "vow", "Hold a Vow Candle and speak your mantra: the vow is kindled into the candle. Burning on a Vow Altar when the vow is kept: full effect and the candle grows a level. Kept elsewhere: half. Missed: extra Debt, and a candle that wasn't on the Altar is lost."),
		new Def(VOTIVE, "Votive Offering", 1, "vow", "Offer valuables on a vow. Kept: they come back, plus 15 / 30 / 50 % Favor for a common / fine / precious offering. Broken: they go to the Collector's vault."),
		new Def(WEIGHTED, "Weighted Oath", 2, "vow", "Raise the stakes. Kept: reward x1.5. Broken: penalty x1.25. Costs a Vow Candle."),
		new Def(VIGIL, "Vigil", 2, "habit", "Offer valuables on a habit for 7 days. Goal met: +25 % of its Favor for every kept day, your items back and an Uncommon Cache. Under half: items to the vault."),
		new Def(HASTE, "Ember of Haste", 3, "vow", "Promise yourself an earlier date. Kept by then: +40 % and a Common Cache. Missing the ember only loses the bonus. Costs a Veiled Wax."),
		new Def(ABSOLUTION, "Absolution", 3, "missed", "For a broken vow whose items the Collector holds: finish it within 48 hours and the rest of its Debt is lifted too. Costs a Veiled Wax and 2 Vow Candles."),
		new Def(ECHO, "Echo Seal", 4, "vow", "Medium or harder vows: the whole reward is paid a second time, with a Loot Cache. Once a week. The vow must stay open 4 hours after sealing."),
		new Def(TWIN, "Twin Seal", 5, "vow", "Seal valuables on a vow. Kept: they come back doubled. Once a day. The vow must stay open 4 hours after sealing."),
		new Def(OMEN, "Omen", 5, "trial", "Look into the week: swap one unfinished weekly trial for another. Costs 2 Veiled Wax."),
		new Def(MAKE, "Make a vow", 1, "none", "Name a new vow, weigh it and speak it into being. Only with the stand-alone vow mod.")
	);

	public record PilgrimRite(String id, String label, String rarity, int weight, String target, String blurb) {
		public String label() { return Story.rite("pilgrim_" + id, "name", label); }
		public String blurb() { return Story.rite("pilgrim_" + id, "blurb", blurb); }
		public String rarity() { return L.t(rarity); }
	}

	public static final List<PilgrimRite> PILGRIM_POOL = List.of(
		new PilgrimRite(TWIN, "Twin Seal", "rare", 2, "vow", "Seal valuables on a vow. Kept: they come back doubled. The vow must stay open 4 hours after sealing."),
		new PilgrimRite(ECHO, "Echo Seal", "rare", 2, "vow", "Medium or harder vows: the whole reward is paid again, with a Loot Cache. The vow must stay open 4 hours after sealing."),
		new PilgrimRite(HASTE, "Ember of Haste", "uncommon", 4, "vow", "Promise yourself an earlier date. Kept by then: +40 % and a Common Cache. Costs a Veiled Wax."),
		new PilgrimRite(BURDEN, "Lightened Burden", "uncommon", 4, "vault", "Halve the ransom of one thing the Collector holds."),
		new PilgrimRite(WAXASH, "Wax for Ash", "uncommon", 4, "none", "Pay off Debt in wax: 1 Veiled Wax for every 10 Debt, up to 30 this visit."),
		new PilgrimRite(FRAGMENT, "Pilgrim's Fragment", "rare", 3, "none", "A rare line for your Litany."),
		new PilgrimRite(OMEN, "Omen", "rare", 2, "trial", "Swap one unfinished weekly trial for another. Costs 2 Veiled Wax."),
		new PilgrimRite(GIFT, "Wayfarer's Gift", "uncommon", 3, "none", "A free Uncommon Cache, if you kept a vow today."),
		new PilgrimRite(RAINVOW, "Vow under the Rain", "uncommon", 3, "none", "Make a new vow with him. Kept: +20 %. Only with the stand-alone vow mod.")
	);

	public static Def def(String id) {
		for (Def d : VOTARY_RITES) if (d.id.equals(id)) return d;
		return null;
	}

	public static PilgrimRite pilgrimRite(String id) {
		for (PilgrimRite r : PILGRIM_POOL) if (r.id.equals(id)) return r;
		return null;
	}

	public static String label(String id) {
		Def d = def(id);
		if (d != null) return d.label();
		PilgrimRite r = pilgrimRite(id);
		return r != null ? r.label() : id;
	}

	public static String target(String id) {
		Def d = def(id);
		if (d != null) return d.target;
		PilgrimRite r = pilgrimRite(id);
		return r != null ? r.target : "none";
	}

	// ------------------------------------------------------------------ offerings

	/** 0 trivial (W < 1), 1 easy/medium (1-2), 2 hard (2-4), 3 epic (> 4) */
	public static int tier(double w) {
		if (w < 1.0) return 0;
		if (w <= 2.0) return 1;
		if (w <= 4.0) return 2;
		return 3;
	}

	public record Offer(String item, int count) {}

	/** what a Votive Offering (or Vigil) asks for at this weight tier: any ONE of these */
	public static List<Offer> votiveOptions(int tier) {
		return switch (tier) {
			case 0 -> List.of(new Offer("minecraft:copper_ingot", 4), new Offer("minecraft:coal", 8));
			case 1 -> List.of(new Offer("minecraft:iron_ingot", 3), new Offer("minecraft:gold_ingot", 2));
			case 2 -> List.of(new Offer("minecraft:emerald", 2), new Offer("minecraft:lapis_lazuli", 4), new Offer("minecraft:diamond", 1));
			default -> List.of(new Offer("minecraft:diamond", 2), new Offer("minecraft:netherite_scrap", 1));
		};
	}

	/** the most a Twin Seal may double at this tier (count = the cap); trivial vows can't take one */
	public static List<Offer> twinCaps(int tier) {
		return switch (tier) {
			case 0 -> List.of();
			case 1 -> List.of(new Offer("minecraft:iron_ingot", 4), new Offer("minecraft:gold_ingot", 3), new Offer("minecraft:redstone", 8));
			case 2 -> List.of(new Offer("minecraft:diamond", 2), new Offer("minecraft:emerald", 4));
			default -> List.of(new Offer("minecraft:diamond", 3), new Offer("minecraft:netherite_scrap", 1));
		};
	}

	/** common | fine | precious | null */
	public static String offerClass(String item) {
		if (item == null) return null;
		return switch (item) {
			case "minecraft:coal", "minecraft:copper_ingot", "minecraft:iron_ingot", "minecraft:redstone", "minecraft:quartz" -> "common";
			case "minecraft:gold_ingot", "minecraft:lapis_lazuli", "minecraft:emerald", "minecraft:amethyst_shard" -> "fine";
			case "minecraft:diamond", "minecraft:netherite_scrap", "minecraft:echo_shard" -> "precious";
			default -> null;
		};
	}

	public static int votivePct(String cls) {
		if (cls == null) return 0;
		return switch (cls) { case "fine" -> 30; case "precious" -> 50; default -> 15; };
	}

	public static Offer findOffer(List<Offer> list, String item) {
		for (Offer o : list) if (o.item.equals(item)) return o;
		return null;
	}

	// ------------------------------------------------------------------ costs

	public record Cost(String item, int count) {}

	/** what a rite costs; each inner list is one way to pay (the first one the player can afford is used) */
	public static List<List<Cost>> costs(String kind) {
		return switch (kind) {
			case WEIGHTED -> List.of(List.of(new Cost(CANDLE, 1)));
			case HASTE -> List.of(List.of(new Cost(WAX, 1)));
			case ABSOLUTION -> List.of(List.of(new Cost(WAX, 1), new Cost(CANDLE, 2)));
			case ECHO -> List.of(List.of(new Cost(ECHO_SHARD, 1)), List.of(new Cost(WAX, 3)));
			case TWIN -> List.of(List.of(new Cost(WAX, 1)));
			case OMEN -> List.of(List.of(new Cost(WAX, 2)));
			default -> List.of(List.of());
		};
	}

	public static String costText(String kind) {
		List<List<Cost>> c = costs(kind);
		List<String> ways = new ArrayList<>();
		for (List<Cost> way : c) {
			if (way.isEmpty()) continue;
			List<String> parts = new ArrayList<>();
			for (Cost k : way) parts.add(k.count + " " + itemLabel(k.item, k.count));
			ways.add(String.join(" + ", parts));
		}
		return ways.isEmpty() ? "" : String.join(L.t(" or "), ways);
	}

	public static String itemLabel(String id, int n) {
		String base = switch (id) {
			case WAX -> "Veiled Wax";
			case CANDLE -> n == 1 ? "Vow Candle" : "Vow Candles";
			case ECHO_SHARD -> n == 1 ? "Echo Shard" : "Echo Shards";
			case "minecraft:copper_ingot" -> "Copper";
			case "minecraft:coal" -> "Coal";
			case "minecraft:iron_ingot" -> "Iron";
			case "minecraft:gold_ingot" -> "Gold";
			case "minecraft:redstone" -> "Redstone";
			case "minecraft:lapis_lazuli" -> "Lapis";
			case "minecraft:emerald" -> n == 1 ? "Emerald" : "Emeralds";
			case "minecraft:diamond" -> n == 1 ? "Diamond" : "Diamonds";
			case "minecraft:netherite_scrap" -> "Netherite Scrap";
			default -> {
				String p = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
				StringBuilder b = new StringBuilder();
				for (String w : p.split("_")) if (!w.isEmpty()) b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
				yield b.toString();
			}
		};
		return L.t(base);
	}

	// ------------------------------------------------------------------ fair play

	public static final long CLOSE_BEFORE = Days.HOUR, SET_TIME = 4 * Days.HOUR, MADE_WAIT = Days.HOUR,
		FRESH = 2 * Days.MIN, HASTE_GRACE = 5 * Days.MIN, ABSOLUTION_WINDOW = 48 * Days.HOUR;
	public static final int VIGIL_DAYS = 7;

	/**
	 * May this vow take this pledge now? Returns null when it may, or the reason it can't, in plain words.
	 * @param rank the Votary's rank, or 5 for a rite the Pilgrim offers
	 * @param fresh the source's data is recent (Super Productivity was read less than 2 minutes ago)
	 */
	public static String check(String kind, Model.Vow v, int rank, long now, boolean fresh, Model.PlayerRites pr, String today, String week) {
		Def d = def(kind);
		if (d == null && pilgrimRite(kind) == null) return "Unknown rite.";
		if (d != null && rank < d.rank) return L.f("The Votary must be a %s first.", title(d.rank));
		if (v == null) return "Pick a vow first.";
		if (kind.equals(VIGIL) && !v.habit) return "A Vigil is kept over a habit.";
		if (!kind.equals(VIGIL) && v.habit) return "Habits take only a Vigil.";
		if (v.grade <= 0) return "Say how hard it is first.";
		if (pr.pledges.containsKey(v.source + "|" + v.id)) return "This vow already carries a pledge.";
		if (!fresh) return "Waiting for your vows to be read again. Try again in a moment.";
		if (v.deadline != null && now > v.deadline - CLOSE_BEFORE) return "Pledges close an hour before the deadline.";
		if (v.createdAt > 0 && now - v.createdAt < MADE_WAIT) return L.f("A vow made in the game can take a pledge after an hour (%s left).", Days.span(v.createdAt + MADE_WAIT - now));
		switch (kind) {
			case WEIGHTED -> { if (v.deadline == null || v.penalty <= 0) return "A Weighted Oath needs a vow that can be missed (one with a deadline)."; }
			case TWIN -> {
				if (tier(v.weight) == 0) return "Too small a vow for a Twin Seal.";
				if (today.equals(pr.twinDay)) return "One Twin Seal a day.";
			}
			case ECHO -> {
				if (v.grade < 3) return "Only medium or harder vows can carry an Echo Seal.";
				if (week.equals(pr.echoWeek)) return "One Echo Seal a week.";
			}
			default -> { }
		}
		return null;
	}

	/** May the player bind this vow? null = yes. */
	/** May the player kindle this vow into the candle they hold? null = yes. */
	public static String checkKindle(Model.Vow v, Model.PlayerRites pr, int left, int heldLevel, boolean heldKindled) {
		if (heldLevel <= 0) return "Hold a Vow Candle in your hand to kindle a vow.";
		if (heldKindled) return "This candle already carries a vow.";
		if (v == null) return "Pick a vow first.";
		if (v.habit) return "Habits are kept with a Vigil, not a candle.";
		Model.Kindled k = pr.kindled.get(v.source + "|" + v.id);
		if (k != null && "open".equals(k.state)) return "A candle already carries this vow.";
		if (v.grade <= 0) return "Say how hard it is first.";
		if (left <= 0) return "No more kindling today with this figure.";
		return null;
	}

	/** The sooner date an Ember of Haste promises: 0 tonight, 1 tomorrow, 2 in three days. Returns 0 if not before the deadline. */
	public static long emberUntil(int choice, long now, java.time.ZoneId zone, int rollover, Long deadline) {
		String today = Days.dayKey(now, rollover, zone);
		int add = choice <= 0 ? 0 : choice == 1 ? 1 : 3;
		long t = Days.endOfDay(Days.addDays(today, add), rollover, zone);
		if (deadline != null && t >= deadline) return 0;
		return t;
	}

	// ------------------------------------------------------------------ outcomes

	public record Chip(String label, int pct) {
		public Chip { label = L.t(label); }
	}

	public static class Outcome {
		public List<Chip> chips = new ArrayList<>();
		/** extra Favor (on top of the source's own reward) */
		public int favor;
		/** a Loot Cache to add: "common" | "uncommon" | "rare" | null */
		public String cache;
		/** pledged items come back x this (0 = not now) */
		public int itemsBack;
		/** a seal that didn't set: give its cost back */
		public boolean refundPaid;
		public int extraDebt;
		public boolean itemsToVault;
		public List<String> notes = new ArrayList<>();

		public List<String> chipTexts() {
			List<String> out = new ArrayList<>();
			for (Chip c : chips) out.add(c.label + " +" + c.pct + "%");
			return out;
		}
	}

	static int pctOf(int base, int pct) { return (int) Math.max(1, Math.round(base * pct / 100.0)); }

	/**
	 * A vow was kept.
	 * @param b the binding (or null)  @param p the pledge (or null)
	 * @param base the reward the source paid  @param keptAt when it was done
	 */
	public static Outcome kept(Model.Pledge p, int base, long keptAt) {
		Outcome o = new Outcome();
		base = Math.max(1, base);
		if (p != null) {
			boolean set = keptAt - p.at >= SET_TIME;
			switch (p.kind) {
				case VOTIVE -> { o.chips.add(new Chip(L.f("Votive offering (%s)", L.t(p.offerClass)), votivePct(p.offerClass))); o.itemsBack = 1; }
				case WEIGHTED -> o.chips.add(new Chip("Weighted oath", 50));
				case HASTE -> {
					if (p.emberUntil > 0 && keptAt <= p.emberUntil + HASTE_GRACE) { o.chips.add(new Chip("Ember of haste", 40)); o.cache = "common"; }
					else o.notes.add(L.t("The ember went out before it was done: no haste bonus."));
				}
				case ECHO -> {
					if (set) { o.chips.add(new Chip("Echo seal", 100)); o.cache = p.grade >= 5 ? "rare" : "uncommon"; }
					else { o.refundPaid = true; o.notes.add(L.t("Done before the wax had set (4 h): the seal came back, no echo.")); }
				}
				case TWIN -> {
					if (set) o.itemsBack = 2;
					else { o.itemsBack = 1; o.refundPaid = true; o.notes.add(L.t("Done before the wax had set (4 h): your items and the wax came back, not doubled.")); }
				}
				default -> { }
			}
		}
		for (Chip c : o.chips) o.favor += pctOf(base, c.pct);
		return o;
	}

	/** A vow was missed. Typed and bound bonuses simply don't happen; only pledges can cost more. */
	public static Outcome missed(Model.Pledge p, int penalty) {
		Outcome o = new Outcome();
		if (p == null) return o;
		switch (p.kind) {
			case WEIGHTED -> o.extraDebt = (int) Math.ceil(Math.max(0, penalty) * 0.25);
			case VOTIVE, TWIN -> o.itemsToVault = true;
			case HASTE, ECHO -> o.notes.add(L.t("The seal was lost with the vow."));
			default -> { }
		}
		return o;
	}

	/** A Vigil's seven days are over. */
	public static Outcome vigil(int keptDays, int goal, int habitReward) {
		Outcome o = new Outcome();
		goal = Math.max(1, goal);
		if (keptDays >= goal) {
			int f = (int) Math.max(1, Math.round(0.25 * Math.max(1, habitReward) * keptDays));
			o.chips.add(new Chip(L.f("Vigil kept (%s days)", keptDays), 25));
			o.favor = f;
			o.itemsBack = 1;
			o.cache = "uncommon";
		} else if (keptDays * 2 >= goal) {
			o.itemsBack = 1;
			o.notes.add(L.t("Half the goal or more: your offering came back, without a bonus."));
		} else {
			o.itemsToVault = true;
		}
		return o;
	}

	/** what the rite screen shows under "If kept" / "If broken" (before anything is done) */
	public static List<String> preview(String kind, Model.Vow v, String offerItem, int offerCount, boolean typed, boolean alreadyBound) {
		return preview(kind, v, offerItem, offerCount, typed, alreadyBound, 0, 1);
	}

	/** what kindling this vow into a candle of this level does, as "+ ..." and "- ..." lines */
	public static List<String> kindlePreview(Model.Vow v, int level, int power, boolean typed, boolean rain) {
		List<String> out = new ArrayList<>();
		if (v == null) return out;
		int reward = Math.max(1, v.reward);
		Kindle.Result on = Kindle.kept(level, true, power, typed, rain, reward);
		Kindle.Result off = Kindle.kept(level, false, power, typed, rain, reward);
		out.add("+ " + L.f("Kept, burning on the Altar: +%s %% (about +%s Favor), the candle rises to %s", on.pct, on.favor, Kindle.roman(on.level)));
		out.add("+ " + L.f("Kept elsewhere: +%s %% (about +%s Favor)", off.pct, off.favor));
		if (v.deadline != null && v.penalty > 0) {
			Kindle.Result mOn = Kindle.missed(level, true, v.penalty), mOff = Kindle.missed(level, false, v.penalty);
			out.add("- " + L.f("Missed on the Altar: +%s Debt, the candle falls to %s", mOn.debt, Kindle.roman(mOn.level)));
			out.add("- " + L.f("Missed elsewhere: +%s Debt, and the candle is lost", mOff.debt));
		}
		out.add("- " + L.f("Broken off the Altar: +%s Debt, and the candle is lost", Kindle.breakDebt(level)));
		// what the candle itself gives and takes, by the vow's difficulty
		String key = Boons.gradeKey(v.grade);
		out.add("+ " + L.f("Boon on the Altar: %s", Boons.summary(Boons.get().boons.get(key), level, 1.0, false)));
		if (v.deadline != null && v.penalty > 0)
			out.add("- " + L.f("Toll on the Altar: %s (double if the candle wasn't there)", Boons.summary(Boons.get().tolls.get(key), level, 1.0, true)));
		return out;
	}

	/** @param power what the chosen Litany lines add to the binding bonus */
	public static List<String> preview(String kind, Model.Vow v, String offerItem, int offerCount, boolean typed, boolean alreadyBound, int power, int level) {
		List<String> kept = new ArrayList<>(), broken = new ArrayList<>();
		int base = v == null ? 0 : Math.max(1, v.reward);
		int pct = 0;
		String items = offerItem == null ? L.t("your offering") : offerCount + " " + itemLabel(offerItem, offerCount);
		switch (kind) {
			case VOTIVE -> { pct += votivePct(offerClass(offerItem)); kept.add(L.f("%s back", items)); broken.add(L.f("%s go to the Collector's vault (72 h, ransom)", items)); }
			case WEIGHTED -> { pct += 50; broken.add(L.f("Penalty x1.25: +%s Debt", v == null ? 0 : (int) Math.ceil(v.penalty * 0.25))); }
			case HASTE -> { kept.add(L.t("+40 % and a Common Cache, if done by the ember's date")); broken.add(L.t("Only the bonus is lost")); }
			case ECHO -> { kept.add(L.t("The whole reward again (+100 %) and a Loot Cache")); broken.add(L.t("The seal is lost")); }
			case TWIN -> { kept.add(L.f("%s back doubled", items)); broken.add(L.f("%s go to the Collector's vault (72 h, ransom)", items)); }
			case VIGIL -> { kept.add(L.f("Goal met: +25 %% per kept day, %s back, an Uncommon Cache", items)); broken.add(L.f("Under half the goal: %s go to the vault", items)); }
			default -> { }
		}
		if (pct > 0 && v != null) kept.add(0, L.f("+%s %% reward: about +%s Favor", pct, (int) Math.round(base * pct / 100.0)));
		if (broken.isEmpty()) broken.add("Nothing more than the vow's own penalty");
		List<String> out = new ArrayList<>();
		for (String k : kept) out.add("+ " + k);
		for (String b : broken) out.add("- " + b);
		return out;
	}

	// ------------------------------------------------------------------ the Pilgrim

	/** chance he comes today; days = real days since his last visit (999 = never) */
	public static double visitChance(int days, boolean openGradedToday, double base, double perDay) {
		double c = base + perDay * Math.max(0, Math.min(days, 30) - 1);
		if (openGradedToday) c += 0.10;
		return Math.min(1.0, c);
	}

	/** three different offers, rare ones less likely; "rainvow" only when a source can make vows */
	public static List<String> drawOffers(DoubleSupplier rng, boolean canCreate) {
		List<PilgrimRite> pool = new ArrayList<>();
		for (PilgrimRite r : PILGRIM_POOL) if (canCreate || !r.id.equals(RAINVOW)) pool.add(r);
		List<String> out = new ArrayList<>();
		while (out.size() < 3 && !pool.isEmpty()) {
			int total = 0;
			for (PilgrimRite r : pool) total += r.weight;
			double x = rng.getAsDouble() * total;
			int idx = pool.size() - 1;
			for (int i = 0; i < pool.size(); i++) {
				x -= pool.get(i).weight;
				if (x < 0) { idx = i; break; }
			}
			out.add(pool.remove(idx).id);
		}
		return out;
	}

	/** wax a "Wax for Ash" can take: 1 per 10 Debt, at most 30 Debt per visit */
	public static int waxForAsh(int wanted, int debt, int alreadyPaid) {
		int room = Math.min(30 - alreadyPaid, debt);
		return Math.max(0, Math.min(wanted, room / 10));
	}

	// ------------------------------------------------------------------ the Votary's wares (emeralds)

	public static final List<Model.Ware> VOTARY_WARES = List.of(
		new Model.Ware("candle", CANDLE, 2, 1, 1, "Vow Candles"),
		new Model.Ware("ink", "minecraft:ink_sac", 3, 1, 1, "Ink Sacs"),
		new Model.Ware("scroll", "vowkeeper_veiled:litany_scroll", 1, 2, 1, "Litany Scroll"),
		new Model.Ware("wax", WAX, 1, 3, 3, "Veiled Wax"),
		new Model.Ware("amethyst", "minecraft:amethyst_shard", 4, 2, 2, "Amethyst Shards"),
		new Model.Ware("echo", ECHO_SHARD, 1, 16, 5, "Echo Shard")
	);

	public static final List<Model.Ware> PILGRIM_WARES = List.of(
		new Model.Ware("wax2", WAX, 2, 2, 0, "Veiled Wax"),
		new Model.Ware("candles", CANDLE, 3, 1, 0, "Vow Candles")
	);

	/** one rare curio per visit */
	public static final List<Model.Ware> CURIOS = List.of(
		new Model.Ware("c_echo", ECHO_SHARD, 1, 10, 0, "Echo Shard"),
		new Model.Ware("c_heart", "minecraft:heart_of_the_sea", 1, 24, 0, "Heart of the Sea"),
		new Model.Ware("c_totem", "minecraft:totem_of_undying", 1, 20, 0, "Totem of Undying"),
		new Model.Ware("c_disc", "minecraft:disc_fragment_5", 1, 6, 0, "Disc Fragment")
	);

	/** every rite as {id, English name, English description}, for the story file */
	public static java.util.List<String[]> allRiteTexts() {
		java.util.List<String[]> out = new java.util.ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (Def d : VOTARY_RITES) if (seen.add(d.id())) out.add(new String[]{d.id(), d.label, d.blurb});
		for (PilgrimRite r : PILGRIM_POOL) if (seen.add("pilgrim_" + r.id())) out.add(new String[]{"pilgrim_" + r.id(), r.label, r.blurb});
		return out;
	}
}
