package net.veiled.api;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import net.veiled.core.Model;

import java.util.List;

/**
 * Where vows come from. The Veiled ships one for Vowkeeper (Super Productivity). The stand-alone vow mod adds its own by
 * listing a class that implements this interface under the entrypoint "vowkeeper_veiled:vow_source" in its
 * fabric.mod.json, e.g.
 * <pre>"entrypoints": { "vowkeeper_veiled:vow_source": ["net.example.MyVowSource"] }</pre>
 * Every method is called on the server thread. A source never has to tell the add-on about changes: the add-on
 * asks {@link #status} every few seconds for the vows it cares about.
 */
public interface VowSource {

	/** short id, saved with every binding and pledge: "vowkeeper" */
	String id();

	/** shown next to a vow when several sources are installed: "SP" */
	String label();

	/** this player's open vows and habits (not lists or notes, not done ones) */
	List<Model.Vow> vows(ServerPlayer p);

	/**
	 * What became of a vow.
	 * @param state "open" | "kept" | "missed" | "redeemed" (missed, then finished late) | "gone" (deleted)
	 * @param reward the Favor the source paid when it was kept (before any pledge bonus)
	 * @param penalty the Debt it cost when it was missed
	 * @param doneAt when it was finished (ms), or 0 if unknown
	 */
	record Status(String state, int reward, int penalty, long doneAt) {
		public static final Status OPEN = new Status("open", 0, 0, 0);
		public static final Status GONE = new Status("gone", 0, 0, 0);
	}

	Status status(ServerPlayer p, String vowId);

	/** recently read (Super Productivity: less than 2 minutes ago). A stand-alone source is always fresh. */
	default boolean fresh(ServerPlayer p) { return true; }

	/** the player's difficulty for a vow (1..5), the same as the stars in the source's own book */
	void setGrade(ServerPlayer p, String vowId, int grade);

	/**
	 * Credit a rite's result and show it the way the source shows rewards (Vowkeeper: a reveal in the Vowbook).
	 * favor may be negative (an un-ticked vow takes its pledge bonus back).
	 */
	void grant(ServerPlayer p, Grant g);

	final class Grant {
		public boolean good = true;
		public String headline, title, sub;
		public int favor, debt, grade;
		public List<String> chips = List.of();
		/** a Loot Cache to add: "common" | "uncommon" | "rare" | null */
		public String cache;
		/** item labels to show ("2 Emerald") */
		public List<String> items = List.of();
	}

	/** put items in the source's vault (72 h, ransom). Returns the vault entry id, or null if the source has no vault. */
	default String toVault(ServerPlayer p, String vowId, String title, List<ItemStack> stacks) { return null; }

	/** give the items of a vault entry back, if it's still there */
	default boolean fromVault(ServerPlayer p, String vaultId) { return false; }

	default List<Model.VaultInfo> vault(ServerPlayer p) { return List.of(); }

	default boolean halveRansom(ServerPlayer p, String vaultId) { return false; }

	default int debt(ServerPlayer p) { return 0; }

	/** lowers Debt by up to amount; returns how much was taken off */
	default int payDebt(ServerPlayer p, int amount) { return 0; }

	default List<Model.TrialInfo> trials(ServerPlayer p) { return List.of(); }

	default boolean rerollTrial(ServerPlayer p, String trialId) { return false; }

	/** did the player keep at least one vow today? */
	default boolean keptToday(ServerPlayer p) { return false; }

	/**
	 * One round of a habit carried by a Vow Candle: "kept" once it's done for that round, "missed" when the round ended
	 * without it, "open" meanwhile, "gone" if the habit no longer exists. A round is one day (daily habits) or one period
	 * (weekly, monthly, every few days), from roundStart to roundEnd (day keys, yyyy-MM-dd).
	 */
	default Status habitStatus(ServerPlayer p, String habitId, String roundStart, String roundEnd) { return Status.OPEN; }

	/** a habit's last seven days: {kept days, due days} */
	default int[] habitWeek(ServerPlayer p, String habitId) { return new int[]{0, 7}; }

	/** can vows be made in the game (the stand-alone mod: yes; Vowkeeper: no, it only reads Super Productivity) */
	default boolean canCreate() { return false; }

	/** makes a vow and returns its id, or null. deadline may be null (no deadline). */
	default String createVow(ServerPlayer p, String title, int grade, Long deadline) { return null; }

	/** block ids the Votary may take as his workstation ("vowkeeper:vow_altar") */
	default List<String> altarBlocks() { return List.of(); }

	/** a short note on screen (Vowkeeper: its toast); return false to let the add-on use the action bar */
	default boolean toast(ServerPlayer p, String text, int argb, String icon) { return false; }

	/** the source wants its data again soon (e.g. read Super Productivity) */
	default void wantSync(ServerPlayer p) { }
}
