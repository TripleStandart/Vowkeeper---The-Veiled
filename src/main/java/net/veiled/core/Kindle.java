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
	/**
	 * Naming a candle (anvil). The first name binds it safely: +(2 + level) %. Every later name is a gamble that grows
	 * with the candle's level and how often it was renamed: 45 % it rises by m, 55 % it falls by m x 1.25 (rounded up),
	 * where m = ceil(level x renames / 2). The bond stays within -40..+40 % and is added to what a kept vow pays.
	 * @param renamesBefore how often it was named before this time
	 * @param r a random number 0..1
	 * @return {new bond, change}
	 */
	public static int[] rename(int level, int renamesBefore, int bond, double r) {
		int lv = clamp(level);
		if (renamesBefore <= 0) {
			int nb = Math.max(-40, Math.min(40, bond + 2 + lv));
			return new int[]{nb, nb - bond};
		}
		int m = Math.max(1, (int) Math.ceil(lv * (renamesBefore + 1) / 2.0));
		int change = r < 0.45 ? m : -(int) Math.ceil(m * 1.25);
		int nb = Math.max(-40, Math.min(40, bond + change));
		return new int[]{nb, nb - bond};
	}

	/**
	 * A Votary mends a candle at his altar for emeralds. If its name's bond is negative he may lift that
	 * (rank 3: 25 %, rank 4: 40 %, rank 5: 55 %, +2 % per emerald, at most 95 %). From 20 emeralds he may also strengthen
	 * it: 5 % + 1 % per emerald over 20 + 5 % per rank above 3 (at most 40 %), +(1 + level) %.
	 * @return {repair chance %, improve chance %, improve amount}; repair chance 0 when there's nothing to mend
	 */
	public static int[] mendChances(int rank, int emeralds, int level, int bond) {
		int rk = Math.max(3, Math.min(5, rank)), em = Math.max(0, Math.min(64, emeralds));
		int repair = bond < 0 ? Math.min(95, (rk == 3 ? 25 : rk == 4 ? 40 : 55) + 2 * em) : 0;
		int improve = em >= 20 ? Math.min(40, 5 + (em - 20) + 5 * (rk - 3)) : 0;
		return new int[]{repair, improve, 1 + clamp(level)};
	}

	/** the outcome for two random numbers: {new bond, repaired 0/1, improved 0/1} */
	public static int[] mend(int rank, int emeralds, int level, int bond, double r1, double r2) {
		int[] c = mendChances(rank, emeralds, level, bond);
		boolean repaired = c[0] > 0 && r1 * 100 < c[0];
		boolean improved = c[1] > 0 && r2 * 100 < c[1];
		int nb = repaired ? 0 : bond;
		if (improved) nb = Math.min(40, nb + c[2]);
		return new int[]{nb, repaired ? 1 : 0, improved ? 1 : 0};
	}

	/** what a candle's bond adds to a kept vow: all of it on the Altar, half elsewhere */
	public static int bondPct(int bond, boolean onAltar) { return onAltar ? bond : bond / 2; }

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

	/** as kept(), plus the candle's name bond (may be negative; the share never drops below 1 %) */
	public static Result kept(int level, boolean onAltar, int litanyPower, boolean typed, boolean rain, int bondPct, int reward) {
		Result r = kept(level, onAltar, litanyPower, typed, rain, reward);
		r.pct = Math.max(1, r.pct + bondPct);
		r.favor = (int) Math.max(1, Math.round(Math.max(1, reward) * r.pct / 100.0));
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
