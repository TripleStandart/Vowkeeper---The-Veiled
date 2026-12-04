package net.veiled;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;

import net.veiled.api.VowSource;
import net.veiled.core.Days;
import net.veiled.core.Kindle;
import net.veiled.core.L;
import net.veiled.core.Litany;
import net.veiled.core.Story;
import net.veiled.core.Model;
import net.veiled.core.Rites;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Runs every second: settles bound and pledged vows (asking each vow source what became of them), keeps the candles
 * in line, brings and sends away the Pilgrim, and draws the figures' particles.
 */
public final class Upkeep {
	private Upkeep() {}

	static int ticks;
	static final Map<UUID, Long> SESSION_START = new HashMap<>();

	public static void onJoin(ServerPlayer p) {
		SESSION_START.put(p.getUUID(), System.currentTimeMillis());
		PRESENT_SENT.remove(p.getUUID());
		Server.WORDS_SENT.remove(p.getUUID()); // a fresh login gets the story and candle settings again
		Store.rites(p.getUUID());
		// version 0.1.x put little candle displays on the Altar; those are gone now
		for (ServerLevel l : p.level().getServer().getAllLevels()) Compat.killTag(l, "veiled_candle");
	}

	public static void onLeave(ServerPlayer p) {
		SESSION_START.remove(p.getUUID());
		Server.SESSIONS.remove(p.getUUID());
		Store.unload(p.getUUID());
	}

	public static void onTick(MinecraftServer server) {
		if (++ticks % 20 != 0) return;
		long now = System.currentTimeMillis();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			try {
				L.use(Compat.lang(p));
				Model.PlayerRites pr = Store.rites(p.getUUID());
				if (ticks % 100 == 0) settle(p, pr, now);
				if (ticks % 40 == 0) candles(server, p, pr, now);
				if (ticks % 400 == 0) maybeVisit(p, pr, now);
				visit(server, p, pr, now);
				compass(server, p, pr, now);
				if (pr.vesperOwed > 0 && ticks % 100 == 0) owedVesper(p, pr, now);
				if (Store.cfg.particles && ticks % 60 == 0) motes(p);
			} catch (Exception e) {
				Veiled.LOG.error("The Veiled upkeep failed for {}", p.getName().getString(), e);
			} finally {
				L.clear();
			}
		}
		try { Server.holdFigures(); } catch (Exception e) { Veiled.LOG.error("Holding the figures still failed", e); }
		try { Vesper.tick(server, ticks); } catch (Exception e) { Veiled.LOG.error("Vesper's upkeep failed", e); }
		if (ticks % (20 * 30) == 0) Store.saveAll();
	}

	// ------------------------------------------------------------------ settling vows

	static void settle(ServerPlayer p, Model.PlayerRites pr, long now) {
		if (pr.kindled.isEmpty() && pr.pledges.isEmpty() && pr.absolution.isEmpty() && pr.paid.isEmpty()) return;
		boolean changed = false;
		// kindled candles: paid out the moment the source settles the vow (no need to visit anyone)
		for (var e : pr.kindled.entrySet()) {
			Model.Kindled k = e.getValue();
			if ("broken".equals(k.state) && !k.granted) { changed |= brokenCandle(p, k, now); continue; }
			if (!"open".equals(k.state)) continue;
			VowSource src = Sources.get(k.source);
			if (src == null) continue;
			VowSource.Status st = k.habit ? src.habitStatus(p, k.vow, k.roundStart == null ? Server.today() : k.roundStart, k.roundEnd == null ? Server.today() : k.roundEnd)
				: src.status(p, k.vow);
			switch (st.state()) {
				case "kept" -> { keptCandle(p, pr, src, e.getKey(), k, st, now); changed = true; }
				case "missed", "redeemed" -> { missedCandle(p, src, k, st, now); changed = true; }
				case "gone" -> { goneCandle(p, k, now); changed = true; }
				default -> { }
			}
		}
		// pledges
		for (var e : pr.pledges.entrySet()) {
			String k = e.getKey();
			Model.Pledge pl = e.getValue();
			if (Rites.VIGIL.equals(pl.kind)) { changed |= vigil(p, pr, k, pl, now); continue; }
			boolean open = "open".equals(pl.state), wasMissed = "missed".equals(pl.state);
			if (!open && !wasMissed) continue;
			VowSource src = Sources.get(pl.source);
			if (src == null) continue;
			VowSource.Status st = src.status(p, pl.vow);
			switch (st.state()) {
				case "kept" -> { if (open) { kept(p, pr, src, k, pl, st, now); changed = true; } }
				case "missed" -> { if (open) { missed(p, pr, src, k, pl, st, now); changed = true; } }
				case "redeemed" -> {
					if (open) missed(p, pr, src, k, pl, st, now);
					redeemed(p, pr, src, pl, now);
					changed = true;
				}
				case "gone" -> { gone(p, pl); changed = true; }
				default -> { }
			}
			// items the figure holds after a miss (sources without a vault) are lost after the held time
			if ("missed".equals(pl.state) && pl.heldUntil > 0 && now > pl.heldUntil) { pl.state = "done"; changed = true; }
		}
		// Absolution: finished within 48 h -> the rest of that vow's Debt is lifted
		for (var it = pr.absolution.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			String[] sv = e.getKey().split("\\|", 2);
			VowSource src = Sources.get(sv[0]);
			if (src == null || sv.length < 2) { it.remove(); continue; }
			VowSource.Status st = src.status(p, sv[1]);
			if ("redeemed".equals(st.state())) {
				int lift = src.payDebt(p, (int) Math.ceil(st.penalty() / 2.0));
				Server.note(p, L.f("Absolved: the last %s Debt of that vow is lifted", lift), 0xFF6FB0FF, "minecraft:recovery_compass");
				it.remove();
				changed = true;
			} else if (now > e.getValue() || "gone".equals(st.state())) { it.remove(); changed = true; }
		}
		// un-ticked in the source after being kept: the rite bonus goes back too (the candle keeps its new level)
		for (var it = pr.paid.iterator(); it.hasNext(); ) {
			Model.Paid pd = it.next();
			if (now - pd.at > 14 * Days.DAY) { it.remove(); changed = true; continue; }
			VowSource src = Sources.get(pd.source);
			if (src == null) continue;
			String[] sv = pd.vow.split("\\|", 2);
			if (sv.length < 2 || !"open".equals(src.status(p, sv[1]).state())) continue;
			if (pd.favor > 0) {
				VowSource.Grant g = new VowSource.Grant();
				g.favor = -pd.favor;
				src.grant(p, g);
				Server.note(p, L.f("Un-ticked: the rite bonus of %s Favor goes back", pd.favor), 0xFFC8B88A, "minecraft:gold_nugget");
			}
			it.remove();
			changed = true;
		}
		// forget what's long settled (keeps the file small)
		pr.kindled.values().removeIf(k -> !"open".equals(k.state) && (k.granted || !"broken".equals(k.state)) && now - k.settledAt > 3 * Days.DAY);
		pr.pledges.values().removeIf(pl -> !"open".equals(pl.state) && !"missed".equals(pl.state) && now - pl.settledAt > 3 * Days.DAY);
		if (changed) { Store.dirty(p.getUUID()); Server.send(p); }
	}

	// ------------------------------------------------------------------ kindled candles

	static Model.CandleState candle(Model.Kindled k) { return CandleLedger.state(k.candle); }

	static boolean onAltar(Model.CandleState cs) { return cs != null && cs.altar != null && !cs.lost; }

	static void keptCandle(ServerPlayer p, Model.PlayerRites pr, VowSource src, String key, Model.Kindled k, VowSource.Status st, long now) {
		Model.CandleState cs = candle(k);
		int level = cs != null ? cs.level : k.level;
		boolean altar = onAltar(cs);
		int bond = cs != null ? Kindle.bondPct(cs.bond, altar) : 0;
		Kindle.Result r = Kindle.kept(level, altar, k.power, k.typed, k.rain, bond, st.reward());
		List<String> chips = new ArrayList<>();
		if (bond != 0) chips.add(L.f("Candle's name %s%s%%", bond > 0 ? "+" : "", bond));
		int candlePct = altar ? Kindle.power(level) : Kindle.power(level) / 2;
		chips.add(L.f(altar ? "Candle %s on the Altar +%s%%" : "Candle %s, not on the Altar +%s%%", Kindle.roman(level), candlePct));
		if (k.power > 0) chips.add(L.f("Litany lines +%s%%", k.power));
		if (k.typed) chips.add(L.f("Spoken by heart +%s%%", 5));
		if (k.rain) chips.add(L.f("Vow under the rain +%s%%", 20));
		// the candle's boon: its kind by the vow's difficulty, its strength by the candle's level (half off the Altar)
		BoonGiver.Given boon = BoonGiver.boon(p, k.grade, level, altar ? 1.0 : 0.5, k.title);
		if (boon.name != null) { chips.add(boon.name); chips.addAll(boon.chips); }
		VowSource.Grant g = new VowSource.Grant();
		g.cache = boon.cache;
		g.headline = L.t("KINDLED VOW KEPT");
		g.title = k.title;
		g.grade = k.grade;
		g.favor = r.favor;
		g.chips = chips;
		g.sub = altar ? L.f("The candle rises to level %s.", Kindle.roman(r.level)) : L.t("Burning on a Vow Altar, it would have paid twice the candle's share and grown a level.");
		src.grant(p, g);
		if (cs != null) { cs.level = r.level; cs.open = false; cs.changed = now; Store.worldDirty(); }
		k.state = "kept";
		k.granted = true;
		k.settledAt = now;
		Server.addDevotion(p, k.votary, altar ? Rites.devotionForKept(k.grade) : Rites.DEV_BIND);
		if (r.favor > 0) pr.paid.add(new Model.Paid(key, src.id(), r.favor, now));
		if (altar) altarMoment(p, cs, true);
	}

	static void missedCandle(ServerPlayer p, VowSource src, Model.Kindled k, VowSource.Status st, long now) {
		Model.CandleState cs = candle(k);
		int level = cs != null ? cs.level : k.level;
		boolean altar = onAltar(cs);
		Kindle.Result r = Kindle.missed(level, altar, st.penalty());
		// the candle's toll: by the vow's difficulty and the candle's level, double when the candle is lost
		BoonGiver.Given toll = BoonGiver.toll(p, k.grade, level, altar ? 1.0 : 2.0);
		String tollLine = toll.name == null ? "" : " " + toll.line() + ".";
		if (r.debt > 0) {
			VowSource.Grant g = new VowSource.Grant();
			g.good = false;
			g.headline = L.t(altar ? "THE FLAME GOES OUT" : "THE CANDLE IS LOST");
			g.title = k.title;
			g.grade = k.grade;
			g.debt = r.debt;
			g.sub = (altar ? L.f("It stays on the Altar, unlit, and falls to level %s.", Kindle.roman(r.level))
				: L.t("It wasn't burning on a Vow Altar, so it crumbles to ash: double the candle's toll.")) + tollLine;
			src.grant(p, g);
		} else {
			Server.note(p, (altar ? L.f("The flame of \"%s\" goes out: the candle falls to level %s", k.title, Kindle.roman(r.level)) : L.f("The candle of \"%s\" crumbles to ash", k.title)) + tollLine, 0xFFEF7A68, "minecraft:gunpowder");
		}
		if (cs != null) { cs.level = Math.max(1, r.level); cs.lost = r.lost; cs.open = false; cs.changed = now; Store.worldDirty(); }
		k.state = "missed";
		k.granted = true;
		k.settledAt = now;
		if (altar) altarMoment(p, cs, false);
	}

	static void goneCandle(ServerPlayer p, Model.Kindled k, long now) {
		Model.CandleState cs = candle(k);
		if (cs != null) { cs.open = false; cs.changed = now; Store.worldDirty(); }
		k.state = "gone";
		k.granted = true;
		k.settledAt = now;
		Server.note(p, L.f("\"%s\" is gone: its candle is blank again", k.title), 0xFFC8B88A, "minecraft:paper");
	}

	static boolean brokenCandle(ServerPlayer p, Model.Kindled k, long now) {
		VowSource src = Sources.get(k.source);
		if (src == null) return false;
		Kindle.Result r = Kindle.broken(k.level);
		VowSource.Grant g = new VowSource.Grant();
		g.good = false;
		g.headline = L.t("THE VOW IS BROKEN");
		g.title = k.title;
		g.grade = k.grade;
		g.debt = r.debt;
		BoonGiver.Given toll = BoonGiver.toll(p, k.grade, k.level, 1.0);
		g.sub = L.f("Its candle (level %s) was broken off the Altar.", Kindle.roman(k.level)) + (toll.name == null ? "" : " " + toll.line() + ".");
		src.grant(p, g);
		k.granted = true;
		k.settledAt = now;
		return true;
	}

	/** the Altar answers when a candle on it is settled (if the player is near enough to see it) */
	static void altarMoment(ServerPlayer p, Model.CandleState cs, boolean kept) {
		if (cs == null || cs.altar == null) return;
		ServerLevel level = Compat.levelById(p.level().getServer(), cs.altar.dim);
		if (level == null) return;
		double x = cs.altar.x + 0.5, y = cs.altar.y + 0.5, z = cs.altar.z + 0.5;
		if (kept) {
			Compat.particles(level, ParticleTypes.END_ROD, x, y + 0.3, z, 20, 0.2, 0.05);
			Compat.particles(level, ParticleTypes.ENCHANT, x, y + 0.6, z, 40, 0.5, 0.6);
			Compat.sound(level, x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1.2f);
		} else {
			Compat.particles(level, ParticleTypes.LARGE_SMOKE, x, y + 0.2, z, 16, 0.1, 0.01);
			Compat.sound(level, x, y, z, SoundEvents.CANDLE_EXTINGUISH, 1f, 0.6f);
		}
	}

	// ------------------------------------------------------------------ pledges

	static void kept(ServerPlayer p, Model.PlayerRites pr, VowSource src, String k, Model.Pledge pl, VowSource.Status st, long now) {
		long keptAt = st.doneAt() > 0 ? st.doneAt() : now;
		Rites.Outcome o = Rites.kept(pl, st.reward(), keptAt);
		List<String> back = new ArrayList<>();
		if (o.itemsBack > 0) {
			Compat.give(p, pl.items, o.itemsBack);
			for (String s : pl.items) { String[] a = Compat.split(s); int n = Integer.parseInt(a[1]) * o.itemsBack; back.add(n + " " + Rites.itemLabel(a[0], n)); }
		}
		if (o.refundPaid) Compat.give(p, pl.paid, 1);
		if (o.favor > 0 || o.cache != null || !back.isEmpty()) {
			VowSource.Grant g = new VowSource.Grant();
			g.headline = L.t("PLEDGE KEPT");
			g.title = pl.title;
			g.grade = pl.grade;
			g.favor = o.favor;
			g.chips = o.chipTexts();
			g.cache = o.cache;
			g.items = back;
			g.sub = !back.isEmpty() ? L.f("Returned to you: %s", String.join(", ", back)) : null;
			src.grant(p, g);
		}
		for (String n : o.notes) Server.note(p, n, 0xFFC8B88A, "vowkeeper_veiled:veiled_wax");
		pl.state = "kept";
		pl.settledAt = now;
		Server.addDevotion(p, pl.votary, Rites.devotionForKept(pl.grade));
		if (o.favor > 0) pr.paid.add(new Model.Paid(k, src.id(), o.favor, now));
	}

	static void missed(ServerPlayer p, Model.PlayerRites pr, VowSource src, String k, Model.Pledge pl, VowSource.Status st, long now) {
		Rites.Outcome o = Rites.missed(pl, st.penalty());
		if (o.extraDebt > 0) {
			VowSource.Grant g = new VowSource.Grant();
			g.good = false;
			g.headline = L.t("THE OATH WEIGHS");
			g.title = pl.title;
			g.debt = o.extraDebt;
			g.sub = L.t("Your Weighted Oath: the penalty is a quarter heavier.");
			src.grant(p, g);
		}
		if (o.itemsToVault) {
			pl.vaultId = src.toVault(p, pl.vow, pl.title, Compat.stacks(pl.items));
			if (pl.vaultId == null) pl.heldUntil = now + Store.cfg.heldHours * Days.HOUR;
			Server.note(p, L.f("Your pledge on \"%s\" is forfeit: finish it late or pay the ransom", pl.title), 0xFFEF7A68, "minecraft:ender_eye");
		}
		for (String n : o.notes) Server.note(p, n, 0xFFC8B88A, "minecraft:gunpowder");
		pl.state = "missed";
		pl.settledAt = now;
	}

	static void redeemed(ServerPlayer p, Model.PlayerRites pr, VowSource src, Model.Pledge pl, long now) {
		if (!"missed".equals(pl.state)) return;
		if (pl.vaultId != null) src.fromVault(p, pl.vaultId);
		else if (pl.heldUntil > now) Compat.give(p, pl.items, 1);
		pl.state = "redeemed";
		pl.settledAt = now;
		Server.note(p, "Finished late: your pledged items came back", 0xFF6FB0FF, "minecraft:recovery_compass");
	}

	static void gone(ServerPlayer p, Model.Pledge pl) {
		long now = System.currentTimeMillis();
		if ("open".equals(pl.state)) {
			Compat.give(p, pl.items, 1);
			Compat.give(p, pl.paid, 1);
			Server.note(p, L.f("\"%s\" is gone: your pledge came back", pl.title), 0xFFC8B88A, "minecraft:paper");
		}
		pl.state = "gone";
		pl.settledAt = now;
	}

	static boolean vigil(ServerPlayer p, Model.PlayerRites pr, String k, Model.Pledge pl, long now) {
		if (!"open".equals(pl.state)) return false;
		if (Days.between(pl.startDay, Server.today()) < Rites.VIGIL_DAYS) return false;
		VowSource src = Sources.get(pl.source);
		if (src == null) return false;
		int[] hw = src.habitWeek(p, pl.vow);
		Rites.Outcome o = Rites.vigil(hw[0], hw[1], pl.habitReward);
		List<String> back = new ArrayList<>();
		if (o.itemsBack > 0) {
			Compat.give(p, pl.items, 1);
			for (String s : pl.items) { String[] a = Compat.split(s); back.add(a[1] + " " + Rites.itemLabel(a[0], Integer.parseInt(a[1]))); }
		}
		if (o.favor > 0 || o.cache != null) {
			VowSource.Grant g = new VowSource.Grant();
			g.headline = L.t("VIGIL KEPT");
			g.title = pl.title;
			g.grade = pl.grade;
			g.favor = o.favor;
			g.chips = o.chipTexts();
			g.cache = o.cache;
			g.items = back;
			g.sub = L.f("%s of %s days kept", hw[0], hw[1]);
			src.grant(p, g);
			Server.addDevotion(p, pl.votary, Rites.DEV_VIGIL);
		} else if (o.itemsToVault) {
			pl.vaultId = src.toVault(p, pl.vow, pl.title, Compat.stacks(pl.items));
			if (pl.vaultId == null) pl.heldUntil = now + Store.cfg.heldHours * Days.HOUR;
			Server.note(p, L.f("The Vigil over \"%s\" failed: %s of %s days", pl.title, hw[0], hw[1]), 0xFFEF7A68, "minecraft:ender_eye");
		} else {
			Server.note(p, L.f("The Vigil over \"%s\" is over: your offering came back", pl.title), 0xFFC8B88A, "minecraft:oak_sapling");
		}
		pl.state = o.itemsToVault ? "missed" : "kept";
		pl.settledAt = now;
		return true;
	}

	// ------------------------------------------------------------------ candles in inventories

	/** brings the candles a player carries in line with the book, and forgets very old, never-seen records */
	static void candles(MinecraftServer server, ServerPlayer p, Model.PlayerRites pr, long now) {
		CandleLedger.syncInventory(p);
		if (ticks % 6000 == 0) {
			boolean removed = Store.world().candles.values().removeIf(cs -> !cs.open && now - cs.changed > 60 * Days.DAY);
			if (removed) Store.worldDirty();
		}
	}

	// ------------------------------------------------------------------ the Pilgrim's Compass and his presence

	static final java.util.Map<java.util.UUID, Boolean> PRESENT_SENT = new java.util.HashMap<>();

	/**
	 * Every second: tells the player's game whether the Pilgrim is here (for the hint in the corner, if they want it),
	 * and turns every Pilgrim's Compass they carry: at him when he's here; otherwise at a far spot. Walking
	 * Config.compassBlocks closer to that spot gives a Config.compassChance roll for him to come; either way the compass
	 * then picks a new spot. It can bring him once a real day.
	 */
	static void compass(MinecraftServer server, ServerPlayer p, Model.PlayerRites pr, long now) {
		Entity pg = pr.visit != null && !pr.visit.gone ? Compat.findEntity(server, pr.visit.entity) : null;
		boolean present = pg != null;
		if (!Boolean.valueOf(present).equals(PRESENT_SENT.get(p.getUUID()))) {
			PRESENT_SENT.put(p.getUUID(), present);
			net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new Net.Presence(present));
		}
		var inv = p.getInventory();
		boolean carries = false;
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Content.PILGRIM_COMPASS)) { carries = true; break; }
		if (!carries) return;
		String today = Server.today();
		net.minecraft.core.GlobalPos target = null;
		if (present && pg.level() == p.level()) {
			target = net.minecraft.core.GlobalPos.of(p.level().dimension(), pg.blockPosition());
		} else if (!present && Compat.isOverworld(p) && !today.equals(pr.compassDay)) {
			if (pr.lureX == null) {
				double a = ThreadLocalRandom.current().nextDouble() * Math.PI * 2, dist = 400 + ThreadLocalRandom.current().nextDouble() * 400;
				pr.lureX = (int) (p.getX() + Math.cos(a) * dist);
				pr.lureZ = (int) (p.getZ() + Math.sin(a) * dist);
				pr.lureStart = dist;
				Store.dirty(p.getUUID());
			}
			double dx = pr.lureX - p.getX(), dz = pr.lureZ - p.getZ(), d = Math.sqrt(dx * dx + dz * dz);
			if (pr.lureStart - d >= Store.cfg.compassBlocks || d < 24) {
				pr.lureX = null;
				Store.dirty(p.getUUID());
				if (ThreadLocalRandom.current().nextDouble() < Store.cfg.compassChance && arrive(p, pr, now, 12, 24, false)) {
					pr.compassDay = today;
					Compat.actionBar(p, "The needle stops trembling. Someone hooded walks toward you.", 0xC58CFF);
				} else {
					Compat.actionBar(p, "The needle swings away to a new road.", 0x9A8F78);
				}
			} else {
				target = net.minecraft.core.GlobalPos.of(p.level().dimension(), new net.minecraft.core.BlockPos(pr.lureX, (int) p.getY(), pr.lureZ));
			}
		}
		var tracker = new net.minecraft.world.item.component.LodestoneTracker(java.util.Optional.ofNullable(target), false);
		for (int i = 0; i < inv.getContainerSize(); i++) {
			var st = inv.getItem(i);
			if (st.is(Content.PILGRIM_COMPASS) && !tracker.equals(st.get(net.minecraft.core.component.DataComponents.LODESTONE_TRACKER)))
				st.set(net.minecraft.core.component.DataComponents.LODESTONE_TRACKER, tracker);
		}
	}

	/** Vesper was promised by a boon: she comes as soon as there's a spot near the player (tries for 30 minutes) */
	static void owedVesper(ServerPlayer p, Model.PlayerRites pr, long now) {
		if (now > pr.vesperOwedUntil) { pr.vesperOwed = 0; Store.dirty(p.getUUID()); return; }
		if (Vesper.summon(p, pr.vesperOwed, pr.vesperOwedFor, true)) {
			pr.vesperOwed = 0;
			Store.dirty(p.getUUID());
		}
	}

	// ------------------------------------------------------------------ the Pilgrim

	static void maybeVisit(ServerPlayer p, Model.PlayerRites pr, long now) {
		if (pr.visit != null && !pr.visit.gone) return;
		if (!Compat.isOverworld(p) || !Sources.any()) return;
		String freq = Store.cfg.pilgrimFrequency;
		if ("never".equals(freq)) return;
		long start = SESSION_START.getOrDefault(p.getUUID(), now);
		if (now - start < Store.cfg.visitAfterMinutes * Days.MIN) return;
		if ("often".equals(freq) || "daily".equals(freq)) {
			// counted in in-game days: he comes again once enough of them have passed since his last visit
			long gameDay = Compat.worldTicks(p.level().getServer()) / 24000L;
			if (gameDay - pr.lastVisitGameDay >= ("daily".equals(freq) ? 1 : 3)) arrive(p, pr, now);
			return;
		}
		String today = Server.today();
		if (today.equals(pr.rolledDay) || today.equals(pr.lastVisitDay)) return;
		pr.rolledDay = today;
		Store.dirty(p.getUUID());
		boolean openToday = false;
		for (Model.Vow v : Sources.vows(p)) if (v.grade > 0 && ("today".equals(v.group) || "overdue".equals(v.group))) { openToday = true; break; }
		double chance = Rites.visitChance(Days.between(pr.lastVisitDay, today), openToday, Store.cfg.visitBase, Store.cfg.visitPerDay);
		if ("rare".equals(freq)) chance *= 0.5;
		if (ThreadLocalRandom.current().nextDouble() >= chance) return;
		if (!arrive(p, pr, now)) pr.rolledDay = null; // no spot right now: try again in 20 s
	}

	/** the test command: he comes now, whatever the day */
	public static boolean forceVisit(ServerPlayer p) {
		Model.PlayerRites pr = Store.rites(p.getUUID());
		if (pr.visit != null && !pr.visit.gone) {
			Entity e = Compat.findEntity(p.level().getServer(), pr.visit.entity);
			if (e instanceof Pilgrim pg) pg.discard();
			pr.visit = null;
		}
		return arrive(p, pr, System.currentTimeMillis());
	}

	static boolean arrive(ServerPlayer p, Model.PlayerRites pr, long now) {
		return arrive(p, pr, now, Store.cfg.arriveMin, Store.cfg.arriveMax, false);
	}

	/** he comes: between min and max blocks away (underRoof: also under a roof, for the ritual) */
	public static boolean arrive(ServerPlayer p, Model.PlayerRites pr, long now, int min, int max, boolean underRoof) {
		if (pr.visit != null && !pr.visit.gone) return false;
		String today = Server.today();
		Pilgrim pg = Compat.spawnNear(p, Content.PILGRIM, min, max, underRoof);
		if (pg == null) return false;
		pg.setDespawnDelay(2 * 24000 + 1200);
		pr.lastVisitGameDay = Compat.worldTicks(p.level().getServer()) / 24000L;
		Model.Visit v = new Model.Visit();
		v.entity = pg.getUUID().toString();
		v.arrive = now;
		v.arriveTick = Compat.worldTicks(p.level().getServer());
		v.leave = now + (long) (Store.cfg.stayDays * 24000) * 50L;
		v.offers = Rites.drawOffers(() -> ThreadLocalRandom.current().nextDouble(), Sources.canCreate());
		v.bindsLeft = Rites.PILGRIM_BINDS;
		v.gift = Litany.nextFragment(pr.fragments);
		pr.visit = v;
		pr.lastVisitDay = today;
		pr.visits++;
		ServerLevel level = Compat.level(p);
		Compat.sound(level, pg.getX(), pg.getY(), pg.getZ(), SoundEvents.BELL_BLOCK, 3f, 0.5f);
		Compat.sound(level, p.getX(), p.getY(), p.getZ(), SoundEvents.BELL_RESONATE, 0.8f, 0.6f);
		Server.note(p, Story.line("pilgrimArrives", "A bell tolls far away... someone hooded walks toward you."), 0xFFB48CFF, "minecraft:bell");
		return true;
	}

	static void visit(MinecraftServer server, ServerPlayer p, Model.PlayerRites pr, long now) {
		Model.Visit v = pr.visit;
		if (v == null || v.gone) return;
		Entity e = Compat.findEntity(server, v.entity);
		// in-game days pass: estimate the real moment he leaves (sleeping brings it closer)
		long maxTicks = (long) (Store.cfg.stayDays * 24000);
		if (v.arriveTick < 0) v.arriveTick = Compat.worldTicks(server); // a visit saved by 0.1.x
		long elapsed = Math.max(0, Compat.worldTicks(server) - v.arriveTick);
		v.leave = Math.min(v.leave, now + Math.max(0, maxTicks - elapsed) * 50L);
		// after a vow: he goes once you've stepped away from him
		boolean talking = Server.SESSIONS.containsKey(p.getUUID()) && "pilgrim".equals(Server.SESSIONS.get(p.getUUID()).mode);
		if (v.vowTaken && !talking && v.departAt == 0) {
			v.departAt = now + Store.cfg.leaveAfterVowSeconds * 1000L;
			if (e != null) Compat.actionBar(p, L.f("The Pilgrim waits %s more minutes, in case you bring more vows.", Math.max(1, Math.round(Store.cfg.leaveAfterVowSeconds / 60f))), 0x9A8F74);
		}
		if (talking) v.departAt = 0;
		if (v.departAt > 0) v.leave = Math.min(v.leave, v.departAt);
		if (now >= v.leave) {
			if (e instanceof Pilgrim pg) vanish(pg, false);
			else endVisit(p, pr);
			return;
		}
		// his lanterns, rain and ash are drawn by each player's own game every tick (client FigureEffects)
	}

	/** the Pilgrim leaves: smoke and ash, his gift fragment to the player he came for */
	public static void vanish(Pilgrim pg, boolean struck) {
		ServerLevel level = (ServerLevel) pg.level();
		Compat.particles(level, ParticleTypes.LARGE_SMOKE, pg.getX(), pg.getY() + 1, pg.getZ(), 30, 0.4, 0.02);
		Compat.particles(level, ParticleTypes.WHITE_ASH, pg.getX(), pg.getY() + 1, pg.getZ(), 40, 0.6, 0.02);
		Compat.particles(level, ParticleTypes.SOUL, pg.getX(), pg.getY() + 1.2, pg.getZ(), 6, 0.3, 0.02);
		Compat.sound(level, pg.getX(), pg.getY(), pg.getZ(), SoundEvents.FIRE_EXTINGUISH, 1f, 0.5f);
		String id = pg.getUUID().toString();
		for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
			Model.PlayerRites pr = Store.rites(p.getUUID());
			if (pr.visit != null && id.equals(pr.visit.entity)) {
				L.use(Compat.lang(p));
				try {
					if (struck) Compat.actionBar(p, "The Veil does not bleed. He is gone.", 0x9A8F74);
					endVisit(p, pr);
				} finally { L.clear(); }
			}
		}
		pg.discard();
	}

	static void endVisit(ServerPlayer p, Model.PlayerRites pr) {
		Model.Visit v = pr.visit;
		if (v == null) return;
		if (v.gift != null && !pr.fragments.contains(v.gift)) {
			pr.fragments.add(v.gift);
			Server.note(p, String.format(Story.line("pilgrimGift", "He left you a line for your Litany: \"%s\""), Litany.text(v.gift)), 0xFFC58CFF, "vowkeeper_veiled:litany_scroll");
		}
		v.gone = true;
		pr.visit = null;
		Server.SESSIONS.remove(p.getUUID());
		Store.dirty(p.getUUID());
	}

	// ------------------------------------------------------------------ the Votaries' gold motes

	static void motes(ServerPlayer p) {
		ServerLevel level = Compat.level(p);
		for (Villager v : Compat.votariesNear(level, p.getX(), p.getY(), p.getZ(), 16)) {
			int lv = Compat.villagerLevel(v);
			Compat.particles(level, ParticleTypes.WAX_ON, v.getX(), v.getY() + 1.0 + ThreadLocalRandom.current().nextDouble() * 0.8, v.getZ(), lv, 0.3, 0.01);
		}
	}
}
