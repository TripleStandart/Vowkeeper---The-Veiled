package net.veiled.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The add-on's saved data and the shapes it sends to the client. Plain fields only (saved as JSON with Gson).
 * Nothing here is ever written to Super Productivity.
 */
public final class Model {
	private Model() {}

	/** a vow (task) or routine (habit) as a vow source reports it */
	public static class Vow {
		/** the source's own id for it */
		public String id;
		/** which mod it comes from: "vowkeeper", or the stand-alone mod's id */
		public String source;
		public String title;
		/** "overdue" | "today" | "week" | "later" | "open" (no deadline) | "habit" */
		public String group;
		public int grade;
		/** W = D x T x S, as the source computes it */
		public double weight;
		public int reward, penalty;
		/** a real deadline (ms) or null */
		public Long deadline;
		public boolean habit;
		/** habits: "daily", "3 times a week" ... */
		public String period;
		/** made in the game (stand-alone mod): when; 0 = not made in the game */
		public long createdAt;
		/** set by the add-on for the screen */
		public boolean bound, pledged;
	}

	/** where a candle stands */
	public static class Candle {
		public String dim;
		public int x, y, z;
		public int slot;
		/** unique tag part for the display entity */
		public String key;
		/** what the world shows right now: "" (nothing) | "lit" | "stub" | "broken" */
		public String shown = "";
	}

	/** a vow bound by speaking the mantra */
	public static class Bind {
		public String vow, source, title;
		public int grade;
		public long at;
		/** the mantra was typed rather than chanted (+5 % if the vow is kept) */
		public boolean typed;
		/** what the Litany lines it was spoken with add to the binding bonus (0..10 percentage points) */
		public int power;
		/** made with the Pilgrim ("Vow under the rain", +20 % if kept) */
		public boolean rain;
		/** the Votary (villager UUID) it was bound with, or null for the Pilgrim */
		public String votary;
		public Candle candle;
		/** "open" | "kept" | "missed" | "redeemed" | "gone" */
		public String state = "open";
		public boolean closed;
		public long settledAt;
		/** a deadline it had when bound (for the flickering flame) */
		public Long deadline;
	}

	/** a pledge on one vow */
	public static class Pledge {
		public String vow, source, kind, title;
		public int grade;
		public long at;
		public double weight;
		public int penalty;
		/** pledged items: "minecraft:iron_ingot 3" */
		public List<String> items = new ArrayList<>();
		public String offerClass;
		/** Ember of Haste: the sooner date (ms) */
		public long emberUntil;
		/** the seal / candle / wax that paid for it, to give back if the vow disappears: "veiled:veiled_wax 1" */
		public List<String> paid = new ArrayList<>();
		public boolean fromPilgrim;
		/** the Votary it was sealed with (for his Devotion), or null */
		public String votary;
		/** Vigil: the first day of its seven */
		public String startDay;
		public int habitReward;
		/** the source's vault entry holding the items after a miss */
		public String vaultId;
		/** items held by the figure itself (no vault in this source) until this moment */
		public long heldUntil;
		/** "open" | "kept" | "missed" | "redeemed" | "gone" | "done" */
		public String state = "open";
		public long settledAt;
	}

	/** Favor paid for a vow, remembered for two weeks so an un-ticked vow can take it back */
	public static class Paid {
		public String vow, source;
		public int favor;
		public long at;
		public Paid() {}
		public Paid(String vow, String source, int favor, long at) { this.vow = vow; this.source = source; this.favor = favor; this.at = at; }
	}

	/** the Pilgrim's current visit */
	public static class Visit {
		public String entity;
		public long arrive, leave;
		/** in-game time (ticks) when he arrived; his stay is counted in in-game time */
		public long arriveTick = -1;
		/** a vow was made or sealed with him: he leaves soon after you step away */
		public boolean vowTaken;
		/** real time (ms) when he decided to go; 0 = not yet */
		public long departAt;
		public List<String> offers = new ArrayList<>();
		public Set<String> used = new LinkedHashSet<>();
		public int bindsLeft = 3;
		/** the Litany fragment he brings (given at farewell or when he leaves) */
		public String gift;
		public boolean gone;
		/** Debt paid with wax this visit */
		public int ashPaid;
	}

	/** everything the add-on keeps per player: world/vowkeeper_veiled/<uuid>.json */
	public static class PlayerRites {
		public int v = 1;
		public String opening = "o1", closing = "c1";
		public Set<String> fragments = new LinkedHashSet<>(Litany.starting());
		public Map<String, Bind> binds = new LinkedHashMap<>();
		public Map<String, Pledge> pledges = new LinkedHashMap<>();
		public List<Paid> paid = new ArrayList<>();
		/** Absolution: vow id -> until (ms) */
		public Map<String, Long> absolution = new LinkedHashMap<>();
		public String bindDay;
		public int bindCount;
		public String twinDay, echoWeek;
		public String lastVisitDay, rolledDay;
		public int visits;
		public Visit visit;
		/** the Altar of the last Votary used (Pilgrim bindings put their candles here) */
		public Candle lastAltar;
		/** fragments given by Votary level-ups (villager uuid + level) so each is given once */
		public Set<String> levelGifts = new LinkedHashSet<>();

		public PlayerRites upgrade() {
			if (fragments == null || fragments.isEmpty()) fragments = new LinkedHashSet<>(Litany.starting());
			if (binds == null) binds = new LinkedHashMap<>();
			if (pledges == null) pledges = new LinkedHashMap<>();
			if (paid == null) paid = new ArrayList<>();
			if (absolution == null) absolution = new LinkedHashMap<>();
			if (levelGifts == null) levelGifts = new LinkedHashSet<>();
			if (opening == null || !fragments.contains(opening)) opening = "o1";
			if (closing == null || !fragments.contains(closing)) closing = "c1";
			return this;
		}

		/** binds made today (the daily limit) */
		public int bindsToday(String today) { return today.equals(bindDay) ? bindCount : 0; }
	}

	public static class Votary {
		public int devotion;
	}

	/** world-wide: world/vowkeeper_veiled/world.json */
	public static class World {
		public Map<String, Votary> votaries = new LinkedHashMap<>();
		/** "dim|x|y|z" -> five candle slots (candle key or null) */
		public Map<String, List<String>> altars = new LinkedHashMap<>();

		public World upgrade() {
			if (votaries == null) votaries = new LinkedHashMap<>();
			if (altars == null) altars = new LinkedHashMap<>();
			return this;
		}
	}

	// ------------------------------------------------------------------ sent to the client

	public static class VaultInfo {
		public String id, vow, title;
		public List<String> labels = new ArrayList<>();
		public int ransom;
		public long forfeit;
	}

	public static class TrialInfo {
		public String id, text;
		public int progress, goal;
	}

	public static class Ware {
		public String id, item, label;
		public int count, price, level;
		public Ware() {}
		public Ware(String id, String item, int count, int price, int level, String label) {
			this.id = id; this.item = item; this.count = count; this.price = price; this.level = level; this.label = label;
		}
	}

	/** what the rite screen shows */
	public static class View {
		/** "votary" | "pilgrim" */
		public String mode;
		/** true only when the player just right-clicked the figure (other views only refresh an open screen) */
		public boolean open;
		public int entity;
		public long now;
		public int level, devotion, nextAt;
		/** binds left today (-1 = no limit) */
		public int bindsLeft;
		public long leaveAt;
		/** the Pilgrim will leave as soon as you close his screen */
		public boolean departing;
		public List<Vow> vows = new ArrayList<>();
		public Map<String, Bind> binds = new LinkedHashMap<>();
		public Map<String, Pledge> pledges = new LinkedHashMap<>();
		/** kept, bound vows waiting for their closing words: id -> title */
		public Map<String, String> closings = new LinkedHashMap<>();
		public String opening, closing;
		public List<String> fragments = new ArrayList<>();
		/** how many of each relevant item the player carries */
		public Map<String, Integer> have = new LinkedHashMap<>();
		public List<String> offers = new ArrayList<>();
		public List<String> used = new ArrayList<>();
		public List<VaultInfo> vault = new ArrayList<>();
		public List<TrialInfo> trials = new ArrayList<>();
		public int debt;
		public boolean canCreate, fresh, sources;
		public List<Ware> wares = new ArrayList<>();
		public String twinDay, echoWeek, today, week;
		/** Absolution already set: vow id -> until */
		public Map<String, Long> absolution = new LinkedHashMap<>();
		public int zoneOffsetMin;
		public int rollover;
	}
}
