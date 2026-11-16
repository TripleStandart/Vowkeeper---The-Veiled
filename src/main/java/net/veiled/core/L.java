package net.veiled.core;

import java.util.Locale;

/**
 * Translation. Every text is written in English in the code; L.t looks up its German version when the language is
 * German. The language follows Minecraft's language setting (any de_xx), or the "language" setting in
 * config/vowkeeper_veiled.json ("auto", "en_us" or "de_de").
 *
 * The server works for several players at once, so it sets the language per player while it works for them (use);
 * the client's own language is the fallback.
 */
public final class L {
	private L() {}

	static final ThreadLocal<String> CURRENT = new ThreadLocal<>();
	/** the language of the Minecraft client in this game (set by the client) */
	public static volatile String clientLang = "en_us";
	/** "auto", "en_us" or "de_de" (from the config) */
	public static volatile String forced = "auto";

	public static void use(String lang) { CURRENT.set(lang); }

	public static void clear() { CURRENT.remove(); }

	public static String lang() {
		if (forced != null && !forced.equalsIgnoreCase("auto")) return forced.toLowerCase(Locale.ROOT);
		String c = CURRENT.get();
		return c != null ? c.toLowerCase(Locale.ROOT) : clientLang == null ? "en_us" : clientLang.toLowerCase(Locale.ROOT);
	}

	public static boolean de() { return lang().startsWith("de"); }

	/** the text in the current language (unknown texts, like task titles, stay as they are) */
	public static String t(String en) {
		if (en == null || !de()) return en;
		String g = LangDe.MAP.get(en);
		return g == null ? en : g;
	}

	/** a text with values, e.g. f("Pays %s Favor", 16) */
	public static String f(String en, Object... args) {
		return String.format(Locale.ROOT, t(en), args);
	}
}
