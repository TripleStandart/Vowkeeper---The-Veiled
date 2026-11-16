package net.veiled.core;

import java.time.ZoneId;
import java.util.ArrayList;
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

	public static final Map<String, String> OPENINGS = new LinkedHashMap<>();
	public static final Map<String, String> CLOSINGS = new LinkedHashMap<>();

	static {
		// in the order they are unlocked: each tier is heavier to speak and binds harder (see tier())
		String[] o = {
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
		String[] c = {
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
		for (int i = 0; i < o.length; i++) OPENINGS.put("o" + (i + 1), o[i]);
		for (int i = 0; i < c.length; i++) CLOSINGS.put("c" + (i + 1), c[i]);
	}

	public static final String[] TIER_NAMES = {"Whispered", "Spoken", "Sworn", "Graven", "Dread"};
	/** extra reward (percentage points) a line of each tier adds to "Bound by mantra" when the vow is kept */
	public static final int[] TIER_BONUS = {0, 1, 2, 3, 5};

	/** 0..4: lines 1-4 Whispered, 5-10 Spoken, 11-16 Sworn, 17-21 Graven, 22-24 Dread */
	public static int tier(String id) {
		int n;
		try { n = Integer.parseInt(id.substring(1)); } catch (Exception e) { return 0; }
		return n <= 4 ? 0 : n <= 10 ? 1 : n <= 16 ? 2 : n <= 21 ? 3 : 4;
	}

	public static int bonus(String id) { return id == null ? 0 : TIER_BONUS[tier(id)]; }

	/** what the chosen opening and closing add together (0..10) */
	public static int power(String opening, String closing) { return bonus(opening) + bonus(closing); }

	/** how many of each a new player has */
	public static final int START = 4;

	public static List<String> starting() {
		List<String> out = new ArrayList<>();
		for (int i = 1; i <= START; i++) { out.add("o" + i); out.add("c" + i); }
		return out;
	}

	public static String text(String id) {
		if (id == null) return "";
		String s = id.startsWith("o") ? OPENINGS.get(id) : CLOSINGS.get(id);
		if (s != null && L.de()) {
			try {
				int i = Integer.parseInt(id.substring(1)) - 1;
				s = (id.startsWith("o") ? LangDe.OPENINGS : LangDe.CLOSINGS)[i];
			} catch (Exception ignored) { }
		}
		return s == null ? "" : s;
	}

	public static String tierName(int tier) { return L.t(TIER_NAMES[Math.max(0, Math.min(4, tier))]); }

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
		return L.t(switch (grade) {
			case 1 -> "a small thing";
			case 2 -> "a plain task";
			case 3 -> "a true labour";
			case 4 -> "a heavy burden";
			case 5 -> "a great work";
			default -> "a thing of unknown weight";
		});
	}

	/** "before tonight's dusk" ... "when the time is right"; habits use their period */
	public static String deadlinePhrase(Long deadline, long now, ZoneId zone, int rollover, boolean habit, String period) {
		if (habit) {
			if (period == null || period.equals("daily")) return L.t("each day, as is my custom");
			String per = period.replace("a week", "this week").replace("a month", "this month");
			if (L.de()) per = per.replaceAll("(\\d+) times this week", "$1-mal diese Woche").replaceAll("(\\d+) times this month", "$1-mal diesen Monat")
				.replace("every other day", "jeden zweiten Tag");
			return L.f("%s, as is my custom", per);
		}
		if (deadline == null) return L.t("when the time is right");
		int d = Days.between(Days.dayKey(now, rollover, zone), Days.dayKey(deadline, rollover, zone));
		if (d <= 0) return L.t("before tonight's dusk");
		if (d == 1) return L.t("before tomorrow's dusk");
		if (d == 2) return L.t("before the third dusk");
		if (d <= 6) return L.t("within the week");
		return L.t("before the moon has turned");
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
		return L.f("%s I bind myself: %s, %s, %s. %s", text(opening), clean(title), gradePhrase(grade), deadlinePhrase, text(closing));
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
}
