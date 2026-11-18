package net.veiled.core;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The player's mantra: an opening and a closing they choose from fragments, with the vow woven in between.
 * "By ember and by ink, I bind myself: Write the report, a heavy burden, before the third dusk. What I promise, I keep."
 */
public final class Litany {
	private Litany() {}

	/** the built-in English lines, in the order they are unlocked (the story file can replace them) */
	static final String[] BUILTIN_OPENINGS = {
			// Whispered (yours from the start)
			"By ember and by ink,",
			"Hear me, quiet ones,",
			"By the candle's narrow light,",
			"With wax and with word,",
			// Spoken (+1 %)
			"Before the silent Altar,",
			"As the bell is my witness,",
			"Under the hood of night,",
			"With empty hands and open eyes,",
			"By the thread that holds the day,",
			"In the hush before the dawn,",
			// Sworn (+2 %)
			"By the weight of my own name,",
			"By the ash of what I left undone,",
			"On the hours I have already burned,",
			"With the rain upon my hood and no roof promised,",
			"By the gold that does not tarnish and the hand that does,",
			"By the road the Pilgrim walks and does not walk back,",
			// Graven (+3 %)
			"Before every candle I have ever let go dark,",
			"By the breath I borrowed and have not yet repaid,",
			"Where the lantern does not reach and the Veil keeps count,",
			"With my face left at the threshold and only my word carried in,",
			"By the Collector's patient ledger, where my name is already written,",
			// Dread (+5 %)
			"Under a sky with no stars, before the Faceless who forget nothing,",
			"With my name unspoken until it is done, and forfeit if it is not,",
			"By the last candle of the world, by its wick, by the dark that waits for it,",
	};
	static final String[] BUILTIN_CLOSINGS = {
			// Whispered
			"What I promise, I keep.",
			"So it is spoken, so it is bound.",
			"Let the candle burn until it is done.",
			"My word is my wax.",
			// Spoken (+1 %)
			"Let no hour be wasted.",
			"I will not look away.",
			"Bound, and gladly.",
			"Small steps, kept faithfully.",
			"What is begun shall be ended.",
			"Let the bell ring when it is done.",
			// Sworn (+2 %)
			"Witness it, and hold me to it.",
			"The ink is dry; the vow is mine.",
			"Until it is finished, I am not.",
			"I owe it to the one I will be.",
			"The rain will not wash it away.",
			"It is heavier unspoken, so I have spoken it.",
			// Graven (+3 %)
			"Let the Collector come and find nothing owed.",
			"I carry it until I set it down finished, or it buries me.",
			"Silence keeps no promises; I do, and the Veil remembers.",
			"No shadow will hide it from me, and I will hide from no shadow.",
			"Ash to ember, ember to flame, flame to the work of my hands.",
			// Dread (+5 %)
			"From this breath on it is real, and the Veil itself will not unsay it.",
			"Let every candle gutter if I lie; let every bell be mine if I do not.",
			"Seal it in wax, in ash, in the dark behind the hood; I do not come back without it.",
	};

	/** id ("o1".."oN", "c1".."cN") -> English text of the lines in use, in unlock order */
	public static final Map<String, String> OPENINGS = new LinkedHashMap<>();
	public static final Map<String, String> CLOSINGS = new LinkedHashMap<>();
	private static final Map<String, Integer> TIER_OF = new HashMap<>();
	private static final Map<String, String> DE_TEXT = new HashMap<>();

	public static final String[] TIER_NAMES = {"Whispered", "Spoken", "Sworn", "Graven", "Dread"};
	/** extra reward (percentage points) a line of each tier adds to a kindled vow when it's kept (from the story file) */
	public static final int[] TIER_BONUS = {0, 1, 2, 3, 5};

	/** rebuilds the line lists from the story in use (ids and tiers follow the English lists) */
	public static synchronized void reindex() {
		Story st = Story.get();
		if (st == null) return;
		OPENINGS.clear(); CLOSINGS.clear(); TIER_OF.clear(); DE_TEXT.clear();
		index("o", st.en_us.openings, st.de_de.openings, OPENINGS);
		index("c", st.en_us.closings, st.de_de.closings, CLOSINGS);
		for (int i = 0; i < 5; i++) TIER_BONUS[i] = st.tierBonus.get(i);
	}

	private static void index(String kind, List<List<String>> en, List<List<String>> de, Map<String, String> out) {
		int n = 0;
		for (int t = 0; t < 5 && t < en.size(); t++) {
			List<String> tier = en.get(t);
			List<String> deTier = de != null && t < de.size() ? de.get(t) : List.of();
			for (int i = 0; i < tier.size(); i++) {
				String id = kind + (++n);
				out.put(id, tier.get(i) == null ? "" : tier.get(i));
				TIER_OF.put(id, t);
				if (i < deTier.size() && deTier.get(i) != null && !deTier.get(i).isBlank()) DE_TEXT.put(id, deTier.get(i));
			}
		}
	}

	/** 0..4: lines 1-4 Whispered, 5-10 Spoken, 11-16 Sworn, 17-21 Graven, 22-24 Dread */
	public static int tier(String id) {
		Integer t = id == null ? null : TIER_OF.get(id);
		return t == null ? 0 : t;
	}

	public static int bonus(String id) { return id == null ? 0 : TIER_BONUS[tier(id)]; }

	/** what the chosen opening and closing add together (0..10) */
	public static int power(String opening, String closing) { return bonus(opening) + bonus(closing); }

	/** a new player has every line of the first tier */
	public static List<String> starting() {
		List<String> out = new ArrayList<>();
		for (String id : OPENINGS.keySet()) if (tier(id) == 0) out.add(id);
		for (String id : CLOSINGS.keySet()) if (tier(id) == 0) out.add(id);
		return out;
	}

	public static String text(String id) {
		if (id == null) return "";
		String s = id.startsWith("o") ? OPENINGS.get(id) : CLOSINGS.get(id);
		if (s != null && L.de()) s = DE_TEXT.getOrDefault(id, s);
		return s == null ? "" : s;
	}

	public static String tierName(int tier) {
		int t = Math.max(0, Math.min(4, tier));
		Story st = Story.get();
		String s = st == null ? null : st.lang().tierNames.get(t);
		return s == null || s.isBlank() ? L.t(TIER_NAMES[t]) : s;
	}

	/** the next fragment not owned yet (openings and closings alternate); null when all are owned */
	public static String nextFragment(Set<String> owned) {
		int nO = 0, nC = 0;
		for (String f : owned) { if (f.startsWith("o")) nO++; else if (f.startsWith("c")) nC++; }
		boolean opening = nO <= nC;
		for (int pass = 0; pass < 2; pass++) {
			Map<String, String> m = opening ? OPENINGS : CLOSINGS;
			for (String id : m.keySet()) if (!owned.contains(id)) return id;
			opening = !opening;
		}
		return null;
	}

	public static String gradePhrase(int grade) {
		return word(Story.get().lang().weight, Story.GRADE_KEYS[grade >= 1 && grade <= 5 ? grade : 0]);
	}

	private static String word(Map<String, String> m, String key) {
		String s = m.get(key);
		return s == null ? key : s;
	}

	/** "before tonight's dusk" ... "when the time is right"; habits use their period (words from the story file) */
	public static String deadlinePhrase(Long deadline, long now, ZoneId zone, int rollover, boolean habit, String period) {
		Map<String, String> w = Story.get().lang().when;
		if (habit) {
			if (period == null || period.equals("daily")) return word(w, "habitDaily");
			String per = period.replace("a week", "this week").replace("a month", "this month");
			if (L.de()) per = per.replaceAll("(\\d+) times this week", "$1-mal diese Woche").replaceAll("(\\d+) times this month", "$1-mal diesen Monat")
				.replace("every other day", "jeden zweiten Tag");
			return word(w, "habitPeriod").replace("{period}", per);
		}
		if (deadline == null) return word(w, "none");
		int d = Days.between(Days.dayKey(now, rollover, zone), Days.dayKey(deadline, rollover, zone));
		if (d <= 0) return word(w, "today");
		if (d == 1) return word(w, "tomorrow");
		if (d == 2) return word(w, "third");
		if (d <= 6) return word(w, "week");
		return word(w, "later");
	}

	/** strips formatting codes and control characters, caps the length (titles are user data) */
	public static String clean(String title) {
		if (title == null) return "";
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < title.length(); i++) {
			char ch = title.charAt(i);
			if (ch == '§') { i++; continue; }
			if (Character.isISOControl(ch)) continue;
			b.append(ch);
		}
		String s = b.toString().trim().replaceAll("\\s+", " ");
		return s.length() > 80 ? s.substring(0, 79).trim() + "..." : s;
	}

	public static String mantra(String opening, String closing, String title, int grade, String deadlinePhrase) {
		return fill(Story.get().lang().mantra, text(opening), clean(title), gradePhrase(grade), deadlinePhrase, text(closing));
	}

	/** the mantra's shape with everything but the vow ("..."), e.g. for the Litany scroll */
	public static String mantraShape(String opening, String closing) {
		return fill(Story.get().lang().mantra, text(opening), "...", "", "", text(closing))
			.replaceAll("(,\\s*)+\\.", ".").replaceAll("\\s+,", ",").replaceAll("\\s{2,}", " ").trim();
	}

	private static String fill(String tpl, String opening, String vow, String weight, String when, String closing) {
		return tpl.replace("{opening}", opening).replace("{vow}", vow).replace("{weight}", weight).replace("{when}", when).replace("{closing}", closing).trim();
	}

	/** spoken when a kept vow's candle is put out */
	public static String closingWords(String closing, String title) {
		return L.f("It is done: %s. %s", clean(title), text(closing));
	}

	public static List<String> words(String s) {
		List<String> out = new ArrayList<>();
		for (String w : s.split(" ")) if (!w.isEmpty()) out.add(w);
		return out;
	}

	/** letters and digits only, lower case (typing the mantra ignores case, spaces and punctuation) */
	public static String normalize(String s) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < s.length(); i++) {
			char ch = s.charAt(i);
			if (Character.isLetterOrDigit(ch)) b.append(Character.toLowerCase(ch));
		}
		return b.toString().toLowerCase(Locale.ROOT);
	}

	/** how many characters of the (normalized) target the typed text matches from the start */
	public static int typedProgress(String typed, String target) {
		String a = normalize(typed), t = normalize(target);
		int n = 0;
		while (n < a.length() && n < t.length() && a.charAt(n) == t.charAt(n)) n++;
		return n;
	}

	public static boolean typedComplete(String typed, String target) {
		String t = normalize(target);
		return !t.isEmpty() && normalize(typed).equals(t);
	}

	static { reindex(); }
}
