package net.veiled;

import net.veiled.core.L;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.Block;

import net.veiled.core.Kindle;
import net.veiled.core.Litany;
import net.veiled.core.Model;

import java.util.List;
import java.util.UUID;

/**
 * The server's book of kindled candles. A candle item or placed candle only carries its id; the truth (level, the
 * vow, whether it's lost) is kept here, and the item is brought in line whenever the server sees it: in a player's
 * inventory (every few seconds) or as a placed candle (its block entity checks itself).
 */
public final class CandleLedger {
	private CandleLedger() {}

	public static boolean isCandle(ItemStack st) { return !st.isEmpty() && st.is(Content.VOW_CANDLE); }

	public static CandleData data(ItemStack st) {
		CandleData d = st.get(Content.CANDLE_DATA);
		return d == null ? CandleData.BLANK : d;
	}

	/** writes the candle data and the things that follow from it: colour, glint, and stacking only when blank */
	public static void write(ItemStack st, CandleData d) {
		st.set(Content.CANDLE_DATA, d);
		if (d.kindled()) {
			st.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(Kindle.color(d.grade()), Kindle.flameColor(d.grade()))));
			st.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			st.set(DataComponents.MAX_STACK_SIZE, 1);
		} else {
			st.remove(DataComponents.CUSTOM_MODEL_DATA);
			st.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
			st.remove(DataComponents.MAX_STACK_SIZE);
		}
	}

	static Model.CandleState state(String id) { return id == null || id.isEmpty() ? null : Store.world().candles.get(id); }

	// ------------------------------------------------------------------ kindling

	/**
	 * Kindles the vow into one candle from the player's main hand. Returns the candle id, or null when the hand holds
	 * no blank Vow Candle.
	 */
	public static String kindle(ServerPlayer p, Model.Vow v) {
		ItemStack held = p.getMainHandItem();
		if (!isCandle(held) || data(held).kindled()) return null;
		int level = Kindle.clamp(data(held).level());
		String id = UUID.randomUUID().toString();
		Model.CandleState cs = new Model.CandleState();
		cs.owner = p.getUUID().toString();
		cs.level = level;
		cs.vowKey = v.source + "|" + v.id;
		cs.title = Litany.clean(v.title);
		cs.grade = v.grade;
		cs.deadline = v.deadline;
		cs.changed = System.currentTimeMillis();
		Store.world().candles.put(id, cs);
		Store.worldDirty();

		// the kindled candle goes into the hand, so you see it change; the rest of the stack moves into the inventory
		ItemStack one = held.split(1);
		CandleData was = data(one);
		cs.bond = was.bond();
		write(one, new CandleData(level, id, cs.title, cs.grade, v.deadline == null ? 0L : v.deadline, cs.owner).withBond(was.renames(), was.bond(), was.named()));
		ItemStack rest = held.copy();
		p.setItemInHand(InteractionHand.MAIN_HAND, one);
		if (!rest.isEmpty()) {
			p.getInventory().add(rest);
			if (!rest.isEmpty()) Block.popResource(Compat.level(p), p.blockPosition(), rest);
		}
		return id;
	}

	// ------------------------------------------------------------------ bringing items in line

	/**
	 * The stack as it should be now: unchanged, a blank candle again (the vow is over, maybe with a new level),
	 * or EMPTY when the candle was lost. Settled records are removed once an item has followed them.
	 */
	public static ItemStack sync(ItemStack st) {
		if (!isCandle(st)) return st;
		CandleData d = data(st);
		if (!d.kindled()) return st;
		Model.CandleState cs = state(d.id());
		if (cs == null) {
			// no record (e.g. the world was copied without The Veiled's folder): it becomes a blank candle again
			ItemStack out = st.copy();
			write(out, d.blankKeepingBond(d.level()));
			return out;
		}
		if (cs.open) {
			if (d.level() != cs.level) {
				ItemStack out = st.copy();
				write(out, new CandleData(cs.level, d.id(), d.title(), d.grade(), d.deadline(), d.owner()).withBond(d.renames(), d.bond(), d.named()));
				return out;
			}
			return st;
		}
		Store.world().candles.remove(d.id());
		Store.worldDirty();
		if (cs.lost) return ItemStack.EMPTY;
		ItemStack out = st.copy();
		write(out, d.blankKeepingBond(cs.level));
		return out;
	}

	/**
	 * A candle whose name changed since it was last seen was renamed on an anvil: the first name binds it (+bond),
	 * every later one is a gamble (Kindle.rename). The player hears how it went.
	 */
	public static ItemStack renamed(ServerPlayer p, ItemStack st) {
		if (!isCandle(st)) return st;
		var nameComp = st.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
		if (nameComp == null) return st;
		String name = nameComp.getString();
		CandleData d = data(st);
		if (name.equals(d.named())) return st;
		int[] r = Kindle.rename(d.level(), d.renames(), d.bond(), p.getRandom().nextDouble());
		ItemStack out = st.copy();
		write(out, d.withBond(d.renames() + 1, r[0], name));
		if (d.kindled()) { Model.CandleState cs = state(d.id()); if (cs != null) { cs.bond = r[0]; Store.worldDirty(); } }
		L.use(Compat.lang(p));
		try {
			String msg = d.renames() == 0 ? L.f("\"%s\" takes its name: its vows pay +%s %% more.", name, r[0])
				: r[1] >= 0 ? L.f("The new name holds: the bond grows by %s %% (now %s %%).", r[1], r[0])
				: L.f("The new name sits ill: the bond falls by %s %% (now %s %%).", -r[1], r[0]);
			Compat.actionBar(p, msg, r[1] >= 0 ? 0x8FD27A : 0xEF7A68);
			Compat.sound(Compat.level(p), p.getX(), p.getY(), p.getZ(), r[1] >= 0 ? net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME : net.minecraft.sounds.SoundEvents.CANDLE_EXTINGUISH, 1f, 1f);
		} finally { L.clear(); }
		return out;
	}

	/** brings every candle in a player's inventory in line */
	public static void syncInventory(ServerPlayer p) {
		var inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (!isCandle(st)) continue;
			ItemStack now = renamed(p, st);
			if (data(now).kindled()) now = sync(now);
			if (now != st) inv.setItem(i, now);
		}
	}

	// ------------------------------------------------------------------ the Altar

	public static void placedOnAltar(String id, String dim, BlockPos pos) {
		Model.CandleState cs = state(id);
		if (cs == null || !cs.open) return;
		if (cs.altar == null || !cs.altar.same(dim, pos.getX(), pos.getY(), pos.getZ())) {
			cs.altar = new Model.Pos(dim, pos.getX(), pos.getY(), pos.getZ());
			Store.worldDirty();
		}
	}

	/** a candle burning on the Altar was broken off: the vow is broken and the candle is gone */
	public static void broken(String id) {
		Model.CandleState cs = state(id);
		if (cs == null || !cs.open) return;
		cs.open = false;
		cs.lost = true;
		cs.changed = System.currentTimeMillis();
		Store.worldDirty();
		try {
			UUID owner = UUID.fromString(cs.owner);
			Model.PlayerRites pr = Store.rites(owner);
			for (Model.Kindled k : pr.kindled.values()) {
				if (id.equals(k.candle) && "open".equals(k.state)) { k.state = "broken"; k.level = cs.level; k.settledAt = System.currentTimeMillis(); }
			}
			Store.dirty(owner);
		} catch (Exception ignored) { }
	}

	/** is this candle (still) burning with an open vow? */
	public static boolean burning(ItemStack st) {
		if (!isCandle(st) || !data(st).kindled()) return false;
		Model.CandleState cs = state(data(st).id());
		return cs != null && cs.open;
	}
}
