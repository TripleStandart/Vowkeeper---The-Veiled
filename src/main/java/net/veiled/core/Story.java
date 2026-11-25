package net.veiled.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every word of the rites that you may want to rewrite: the mantra's shape, the weight and deadline phrases, the
 * Litany lines (by tier), the names and descriptions of the rites, and what the figures say.
 * Saved as config/vowkeeper_veiled_story.json (English and German side by side). The server's copy is sent to each
 * player with the rite screen, so everyone on a server speaks the same words.
 */
public final class Story {
	public List<String> _help = new ArrayList<>();
	/** extra reward (percentage points) a line of each tier adds to a kindled vow when it's kept */
	public List<Integer> tierBonus = new ArrayList<>(List.of(0, 1, 2, 3, 5));
	public Lang en_us = new Lang();
	public Lang de_de = new Lang();

	public static final class Lang {
		/** the mantra; {opening} {vow} {weight} {when} {closing} are filled in */
		public String mantra;
		/** how a vow's difficulty is spoken: unknown, trivial, easy, medium, hard, epic */
		public Map<String, String> weight = new LinkedHashMap<>();
		/** how its deadline is spoken: today, tomorrow, third, week, later, none, habitDaily, habitPeriod ({period}) */
		public Map<String, String> when = new LinkedHashMap<>();
		/** names of the five tiers of Litany lines */
		public List<String> tierNames = new ArrayList<>();
		/** Litany openings, one list per tier (the first tier is what every player starts with) */
		public List<List<String>> openings = new ArrayList<>();
		/** Litany closings, one list per tier */
		public List<List<String>> closings = new ArrayList<>();
		/** rite id -> its name and description in the rite screen */
		public Map<String, Rite> rites = new LinkedHashMap<>();
		/** what the figures say (see the keys in the file) */
		public Map<String, String> lines = new LinkedHashMap<>();
	}

	public static final class Rite {
		public String name, blurb;
		public Rite() {}
		public Rite(String name, String blurb) { this.name = name; this.blurb = blurb; }
	}

	public static final String[] GRADE_KEYS = {"unknown", "trivial", "easy", "medium", "hard", "epic"};
	public static final int[] TIER_SIZES = {4, 6, 6, 5, 3};

	/** the words in use (the server's file; on a client, what the server sent) */
	private static volatile Story active;

	static {
		active = defaults();
		Litany.reindex();
	}

	/** null only while the classes are still loading */
	public static Story get() { return active; }

	public static void use(Story s) { if (s != null) { s.fill(); active = s; Litany.reindex(); } }

	public Lang lang() { return L.de() ? de_de : en_us; }

	// ------------------------------------------------------------------ lookups (fall back to the built-in words)

	public static String rite(String id, String field, String fallback) {
		Rite r = active.lang().rites.get(id);
		String s = r == null ? null : "name".equals(field) ? r.name : r.blurb;
		return s == null || s.isBlank() ? L.t(fallback) : s;
	}

	public static String line(String key, String fallback) {
		String s = active.lang().lines.get(key);
		return s == null || s.isBlank() ? L.t(fallback) : s;
	}

	// ------------------------------------------------------------------ defaults

	public static Story defaults() {
		Story s = new Story();
		s.fill();
		return s;
	}

	/** puts the built-in words wherever the file left something out (also adds new keys after an update) */
	public Story fill() {
		if (_help == null || _help.isEmpty()) _help = new ArrayList<>(List.of(
			"Every word of the rites, in English (en_us) and German (de_de). Change any text; leave the {placeholders} in place.",
			"mantra: {opening} {vow} {weight} {when} {closing}. weight: how each difficulty is spoken. when: how deadlines are spoken ({period} for habits).",
			"openings / closings: the Litany lines in five tiers (Whispered, Spoken, Sworn, Graven, Dread); tierBonus is what a line of each tier adds (in %).",
			"Players own lines by their position, so reword lines freely; adding or removing lines shifts which lines later players own.",
			"English decides how many lines there are; a missing German line falls back to the English one.",
			"rites: the name and description of each rite. lines: what the figures say (%s is filled in where it appears).",
			"Type /veiled reload in the game after saving (or restart). A file with a mistake is kept as .broken and the old words stay."));
		if (tierBonus == null || tierBonus.size() != 5) tierBonus = new ArrayList<>(List.of(0, 1, 2, 3, 5));
		for (int i = 0; i < 5; i++) tierBonus.set(i, Math.max(0, Math.min(10, tierBonus.get(i) == null ? 0 : tierBonus.get(i))));
		if (en_us == null) en_us = new Lang();
		if (de_de == null) de_de = new Lang();
		fillLang(en_us, false);
		fillLang(de_de, true);
		return this;
	}

	private static String tr(String en, boolean de) { return de ? LangDe.MAP.getOrDefault(en, en) : en; }

	private static void fillLang(Lang l, boolean de) {
		if (l.mantra == null || l.mantra.isBlank() || !l.mantra.contains("{vow}"))
			l.mantra = de ? "{opening} binde ich mich: {vow}, {weight}, {when}. {closing}" : "{opening} I bind myself: {vow}, {weight}, {when}. {closing}";
		if (l.weight == null) l.weight = new LinkedHashMap<>();
		String[] w = {"a thing of unknown weight", "a small thing", "a plain task", "a true labour", "a heavy burden", "a great work"};
		for (int i = 0; i < 6; i++) l.weight.putIfAbsent(GRADE_KEYS[i], tr(w[i], de));
		if (l.when == null) l.when = new LinkedHashMap<>();
		l.when.putIfAbsent("today", tr("before tonight's dusk", de));
		l.when.putIfAbsent("tomorrow", tr("before tomorrow's dusk", de));
		l.when.putIfAbsent("third", tr("before the third dusk", de));
		l.when.putIfAbsent("week", tr("within the week", de));
		l.when.putIfAbsent("later", tr("before the moon has turned", de));
		l.when.putIfAbsent("none", tr("when the time is right", de));
		l.when.putIfAbsent("habitDaily", tr("each day, as is my custom", de));
		l.when.putIfAbsent("habitPeriod", de ? "{period}, wie es mein Brauch ist" : "{period}, as is my custom");
		if (l.tierNames == null || l.tierNames.size() != 5) {
			l.tierNames = new ArrayList<>();
			for (String t : Litany.TIER_NAMES) l.tierNames.add(tr(t, de));
		}
		if (l.openings == null || l.openings.isEmpty()) l.openings = split(de ? LangDe.OPENINGS : Litany.BUILTIN_OPENINGS);
		if (l.closings == null || l.closings.isEmpty()) l.closings = split(de ? LangDe.CLOSINGS : Litany.BUILTIN_CLOSINGS);
		while (l.openings.size() < 5) l.openings.add(new ArrayList<>());
		while (l.closings.size() < 5) l.closings.add(new ArrayList<>());
		if (l.rites == null) l.rites = new LinkedHashMap<>();
		if (l.lines == null) l.lines = new LinkedHashMap<>();
	}

	private static List<List<String>> split(String[] all) {
		List<List<String>> out = new ArrayList<>();
		int i = 0;
		for (int size : TIER_SIZES) {
			List<String> t = new ArrayList<>();
			for (int k = 0; k < size && i < all.length; k++) t.add(all[i++]);
			out.add(t);
		}
		return out;
	}

	/** what the figures say, in English (keys of Lang.lines) */
	public static final Map<String, String> LINES = new LinkedHashMap<>();

	static {
		LINES.put("pilgrimArrives", "A bell tolls far away... someone hooded walks toward you.");
		LINES.put("pilgrimGift", "He left you a line for your Litany: \"%s\"");
		LINES.put("pilgrimNoOffer", "He doesn't offer that tonight.");
		LINES.put("vesperArrives", "Violet light gathers nearby... Vesper, the Veiled Trader, has come for your great work.");
		LINES.put("vesperGreeting", "\"Seven flames for seven wonders. Choose before they gutter.\"");
		LINES.put("vesperLeaves", "Vesper breathes out her crown of candles and is gone.");
		LINES.put("vesperNotYours", "\"I did not come for you, little flame.\"");
		LINES.put("vesperShuns", "Vesper turns her veil away from you for %s days.");
		LINES.put("vesperShunsDay", "Vesper turns her veil away from you for a day.");
	}

	/** for the config file: every name, description and line written out, so they can be edited in place */
	public Story complete(List<String[]> rites) {
		for (boolean de : new boolean[]{false, true}) {
			Lang l = de ? de_de : en_us;
			for (String[] r : rites) {
				Rite cur = l.rites.get(r[0]);
				if (cur == null) l.rites.put(r[0], cur = new Rite());
				if (cur.name == null || cur.name.isBlank()) cur.name = tr(r[1], de);
				if (cur.blurb == null || cur.blurb.isBlank()) cur.blurb = tr(r[2], de);
			}
			for (var e : LINES.entrySet()) {
				String cur = l.lines.get(e.getKey());
				if (cur == null || cur.isBlank()) l.lines.put(e.getKey(), tr(e.getValue(), de));
			}
		}
		return this;
	}
}
