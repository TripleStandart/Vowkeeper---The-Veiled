package net.veiled;

import java.util.ArrayList;
import java.util.List;

/** config/vowkeeper_veiled.json (written with defaults on first start; new settings are added automatically). */
public class Config {
	/** the Pilgrim: chance on the day after a visit, and how much it grows per quiet day */
	public double visitBase = 0.35, visitPerDay = 0.15;
	/** minutes of play in a session before the Pilgrim may come */
	public int visitAfterMinutes = 15;
	/** how long he stays at most, in in-game days (1 day = 20 real minutes; sleeping through a night counts). Max 2. */
	public double stayDays = 1.0;
	/**
	 * After a vow is made or sealed with him: seconds he waits once you've closed his screen (his grace, long enough to
	 * fetch another candle and kindle more vows; it starts again every time you speak to him)
	 */
	public int leaveAfterVowSeconds = 300;
	/** the Pilgrim's Compass: chance he appears once you've walked this many blocks toward where it points */
	public double compassChance = 0.2;
	public int compassBlocks = 200;
	/** the lowest Votary rank that mends candles at his altar (3 Celebrant, 4 Hierophant, 5 Oracle) */
	public int mendMinRank = 3;
	/**
	 * Candles sink to match a support that another mod drew lower (slab and chisel mods that lower blocks resting on
	 * partial blocks): "auto" = when such a mod is installed, "on", or "off"
	 */
	public String followLoweredBlocks = "auto";
	/**
	 * How often the Pilgrim comes on his own: "never", "rare" (half the usual chance, at most once a real day),
	 * "normal" (at most once a real day), "often" (every third in-game day), "daily" (every in-game day).
	 * The pentagram ritual and the Pilgrim's Compass can still call him.
	 */
	public String pilgrimFrequency = "normal";
	/** settings version, for moving old defaults along */
	public int configVersion = 0;
	/** (old setting, no longer used) */
	public Integer stayMinutes;
	/** how far away he appears (blocks) */
	public int arriveMin = 24, arriveMax = 40;
	/** the day starts at this hour (as in Vowkeeper) */
	public int dayRolloverHour = 4;
	/** blocks the Votary takes as his workstation; the vow sources add their own */
	public List<String> altarBlocks = new ArrayList<>(List.of("vowkeeper:vow_altar"));
	/** candles stay visible to every player (titles are never shown in the world) */
	public boolean candles = true;
	/** hours the figure keeps broken-pledge items when the vow source has no vault */
	public int heldHours = 72;
	/** gold motes around Votaries, embers around the Pilgrim */
	public boolean particles = true;
	/** "auto" = follow Minecraft's language (German for any de_xx), or "en_us" / "de_de" to choose one */
	public String language = "auto";
	/** allow /veiled pilgrim and /veiled devotion on a server (always allowed in singleplayer) */
	public boolean testCommands = false;

	public Config upgrade() {
		if (language == null || language.isBlank()) language = "auto";
		if (altarBlocks == null || altarBlocks.isEmpty()) altarBlocks = new ArrayList<>(List.of("vowkeeper:vow_altar"));
		visitBase = Math.max(0, Math.min(1, visitBase));
		visitPerDay = Math.max(0, Math.min(1, visitPerDay));
		stayDays = Math.max(0.1, Math.min(2.0, stayDays));
		if (configVersion < 2) { leaveAfterVowSeconds = Math.max(300, leaveAfterVowSeconds); configVersion = 2; }
		leaveAfterVowSeconds = Math.max(3, Math.min(1800, leaveAfterVowSeconds));
		compassChance = Math.max(0, Math.min(1, compassChance));
		compassBlocks = Math.max(32, Math.min(2000, compassBlocks));
		mendMinRank = Math.max(1, Math.min(5, mendMinRank));
		if (pilgrimFrequency == null || !List.of("never", "rare", "normal", "often", "daily").contains(pilgrimFrequency)) pilgrimFrequency = "normal";
		if (followLoweredBlocks == null || !List.of("auto", "on", "off").contains(followLoweredBlocks)) followLoweredBlocks = "auto";
		stayMinutes = null;
		arriveMin = Math.max(8, Math.min(64, arriveMin));
		arriveMax = Math.max(arriveMin + 4, Math.min(96, arriveMax));
		dayRolloverHour = Math.max(0, Math.min(12, dayRolloverHour));
		return this;
	}
}
