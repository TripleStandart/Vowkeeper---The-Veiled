package net.veiled.core;

/**
 * Kindling: a vow spoken into a Vow Candle at one of the Veiled. The candle carries the vow until the task is done or
 * its deadline passes. Where the candle is at that moment decides what happens:
 *
 * <pre>
 *                     on a Vow Altar                       anywhere else (carried, placed, in a chest)
 * task done           full effect, candle +1 level         half the candle's effect, level unchanged
 * deadline missed     extra Debt (half), candle -1 level   extra Debt (double that), the candle is lost
 * broken off Altar    Debt by level, the candle is lost    -
 * </pre>
 *
 * The candle's effect is its power: 10 % + 5 % per level (I = 15 %, V = 35 %). Litany lines, typing the mantra and
 * a vow made in the Pilgrim's rain add to the reward the same way everywhere. Pure Java, no game calls.
 */
public final class Kindle {
	private Kindle() {}

	public static final int MAX_LEVEL = 5;

	/** the candle's own share of the reward bonus, in percent */
	/** set from the candles file (Boons.use) */
	public static volatile int POWER_BASE = 10, POWER_PER_LEVEL = 5, BREAK_DEBT = 15;

	public static int power(int level) { return POWER_BASE + POWER_PER_LEVEL * clamp(level); }

	public static int clamp(int level) { return Math.max(1, Math.min(MAX_LEVEL, level)); }

	/** Debt for breaking a burning candle off the Altar */
	public static int breakDebt(int level) { return BREAK_DEBT * clamp(level); }

	public static String roman(int level) {
		return switch (clamp(level)) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; default -> "V"; };
	}

	/** the reward bonus in percent for a kept vow */
	public static int keptPct(int level, boolean onAltar, int litanyPower, boolean typed, boolean rain) {
		int candle = onAltar ? power(level) : power(level) / 2;
		return candle + Math.max(0, Math.min(10, litanyPower)) + (typed ? 5 : 0) + (rain ? 20 : 0);
	}

	/** extra Debt in percent of the vow's own penalty for a missed vow */
	public static int missedPct(int level, boolean onAltar) {
		return onAltar ? power(level) / 2 : power(level);
	}

	public static class Result {
		public int favor, debt;
		/** the candle's level afterwards (0 = the candle is gone) */
		public int level;
		public boolean lost;
		public int pct;
	}

	public static Result kept(int level, boolean onAltar, int litanyPower, boolean typed, boolean rain, int reward) {
		Result r = new Result();
		r.pct = keptPct(level, onAltar, litanyPower, typed, rain);
		r.favor = (int) Math.max(1, Math.round(Math.max(1, reward) * r.pct / 100.0));
		r.level = onAltar ? Math.min(MAX_LEVEL, clamp(level) + 1) : clamp(level);
		return r;
	}

	public static Result missed(int level, boolean onAltar, int penalty) {
		Result r = new Result();
		r.pct = missedPct(level, onAltar);
		r.debt = (int) Math.ceil(Math.max(0, penalty) * r.pct / 100.0);
		r.lost = !onAltar;
		r.level = onAltar ? Math.max(1, clamp(level) - 1) : 0;
		return r;
	}

	public static Result broken(int level) {
		Result r = new Result();
		r.debt = breakDebt(level);
		r.lost = true;
		r.level = 0;
		return r;
	}

	/** wax colour of a kindled candle, by the vow's difficulty (blank candles are ivory) */
	public static int color(int grade) {
		return switch (grade) {
			case 1 -> 0xE8E4DA;  // trivial: white
			case 2 -> 0xF2C94C;  // easy: yellow
			case 3 -> 0xF08A3C;  // medium: orange
			case 4 -> 0x5FB8E8;  // hard: soul blue
			case 5 -> 0xA66BE0;  // epic: violet
			default -> 0xF4ECD8; // blank: ivory
		};
	}

	/** the colour of a burning candle's flame and its light, by the vow's difficulty (warm for blank or ungraded) */
	public static int flameColor(int grade) {
		return switch (grade) {
			case 1 -> 0xFFE9B0;  // trivial: pale warm white
			case 2 -> 0xFFD23C;  // easy: golden
			case 3 -> 0xFF8A2A;  // medium: orange
			case 4 -> 0x5CD8FF;  // hard: soul blue
			case 5 -> 0xC266FF;  // epic: violet
			default -> 0xFFC66A; // warm candle light
		};
	}

	/** the name of a flame colour, as the block state shows it to other mods: ivory, white, yellow, orange, blue, violet */
	public static String flameName(int grade) {
		return switch (grade) { case 1 -> "white"; case 2 -> "yellow"; case 3 -> "orange"; case 4 -> "blue"; case 5 -> "violet"; default -> "ivory"; };
	}

	/** the vow's difficulty and the wax colour it gives, e.g. "hard (soul blue)", in English (translate with L.t) */
	public static String gradeName(int grade) {
		return switch (grade) {
			case 1 -> "trivial (white wax)";
			case 2 -> "easy (yellow wax)";
			case 3 -> "medium (orange wax)";
			case 4 -> "hard (soul-blue wax)";
			case 5 -> "epic (violet wax)";
			default -> "ungraded (ivory wax)";
		};
	}
}
