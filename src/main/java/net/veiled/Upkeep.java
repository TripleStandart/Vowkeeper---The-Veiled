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
import net.veiled.core.L;
import net.veiled.core.Litany;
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
		Store.rites(p.getUUID());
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
				if (Store.cfg.particles && ticks % 60 == 0) motes(p);
			} catch (Exception e) {
				Veiled.LOG.error("The Veiled upkeep failed for {}", p.getName().getString(), e);
			} finally {
				L.clear();
			}
		}
		if (ticks % (20 * 30) == 0) Store.saveAll();
	}

	// ------------------------------------------------------------------ settling vows

	static void settle(ServerPlayer p, Model.PlayerRites pr, long now) {
		if (pr.binds.isEmpty() && pr.pledges.isEmpty() && pr.absolution.isEmpty() && pr.paid.isEmpty()) return;
		boolean changed = false;
		List<String> keys = new ArrayList<>(pr.binds.keySet());
		for (String k : pr.pledges.keySet()) if (!keys.contains(k)) keys.add(k);
		for (String k : keys) {
			Model.Bind b = pr.binds.get(k);
			Model.Pledge pl = pr.pledges.get(k);
			if (pl != null && Rites.VIGIL.equals(pl.kind)) { changed |= vigil(p, pr, k, pl, b, now); continue; }
			boolean bOpen = b != null && "open".equals(b.state), pOpen = pl != null && "open".equals(pl.state);
			boolean bMissed = b != null && "missed".equals(b.state), pMissed = pl != null && "missed".equals(pl.state);
			if (!bOpen && !pOpen && !bMissed && !pMissed) continue;
			String sourceId = b != null ? b.source : pl.source;
			String vowId = b != null ? b.vow : pl.vow;
			VowSource src = Sources.get(sourceId);
			if (src == null) continue;
			VowSource.Status st = src.status(p, vowId);
			switch (st.state()) {
				case "kept" -> { if (bOpen || pOpen) { kept(p, pr, src, k, bOpen ? b : null, pOpen ? pl : null, st, now); changed = true; } }
				case "missed" -> { if (bOpen || pOpen) { missed(p, pr, src, k, bOpen ? b : null, pOpen ? pl : null, st, now); changed = true; } }
				case "redeemed" -> {
					if (bOpen || pOpen) missed(p, pr, src, k, bOpen ? b : null, pOpen ? pl : null, st, now);
					redeemed(p, pr, src, b, pl, now);
					changed = true;
				}
				case "gone" -> { gone(p, b, pl); changed = true; }
				default -> { }
			}
			// items the figure holds after a miss (sources without a vault) are lost after the held time
			if (pl != null && "missed".equals(pl.state) && pl.heldUntil > 0 && now > pl.heldUntil) { pl.state = "done"; changed = true; }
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
		// un-ticked in the source after being kept: the rite bonus goes back too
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
			Model.Bind b = pr.binds.get(pd.vow);
			if (b != null && !b.closed) { b.state = "open"; }
			it.remove();
			changed = true;
		}
		// forget what's long settled (keeps the file small)
		pr.binds.values().removeIf(b -> !"open".equals(b.state) && b.candle == null && now - b.settledAt > 3 * Days.DAY && (b.closed || !"kept".equals(b.state)));
		pr.pledges.values().removeIf(pl -> !"open".equals(pl.state) && !"missed".equals(pl.state) && now - pl.settledAt > 3 * Days.DAY);
		if (changed) { Store.dirty(p.getUUID()); Server.send(p); }
	}

	static void kept(ServerPlayer p, Model.PlayerRites pr, VowSource src, String k, Model.Bind b, Model.Pledge pl, VowSource.Status st, long now) {
		long keptAt = st.doneAt() > 0 ? st.doneAt() : now;
		Rites.Outcome o = Rites.kept(b, pl, st.reward(), keptAt);
		String title = b != null ? b.title : pl.title;
		int grade = b != null ? b.grade : pl.grade;
		List<String> back = new ArrayList<>();
		if (pl != null && o.itemsBack > 0) {
			Compat.give(p, pl.items, o.itemsBack);
			for (String s : pl.items) { String[] a = Compat.split(s); int n = Integer.parseInt(a[1]) * o.itemsBack; back.add(n + " " + Rites.itemLabel(a[0], n)); }
		}
		if (pl != null && o.refundPaid) Compat.give(p, pl.paid, 1);
		if (o.favor > 0 || o.cache != null || !back.isEmpty()) {
			VowSource.Grant g = new VowSource.Grant();
			g.headline = L.t(pl != null ? "PLEDGE KEPT" : "BOUND VOW KEPT");
			g.title = title;
			g.grade = grade;
			g.favor = o.favor;
			g.chips = o.chipTexts();
			g.cache = o.cache;
			g.items = back;
			g.sub = !back.isEmpty() ? L.f("Returned to you: %s", String.join(", ", back)) : null;
			src.grant(p, g);
		}
		for (String n : o.notes) Server.note(p, n, 0xFFC8B88A, "vowkeeper_veiled:veiled_wax");
		if (b != null) { b.state = "kept"; b.settledAt = now; Server.addDevotion(p, b.votary, Rites.devotionForKept(grade)); }
		if (pl != null) { pl.state = "kept"; pl.settledAt = now; }
		if (o.favor > 0) pr.paid.add(new Model.Paid(k, src.id(), o.favor, now));
	}

	static void missed(ServerPlayer p, Model.PlayerRites pr, VowSource src, String k, Model.Bind b, Model.Pledge pl, VowSource.Status st, long now) {
		Rites.Outcome o = Rites.missed(b, pl, st.penalty());
		String title = b != null ? b.title : pl.title;
		if (o.extraDebt > 0) {
			VowSource.Grant g = new VowSource.Grant();
			g.good = false;
			g.headline = L.t("THE OATH WEIGHS");
			g.title = title;
			g.debt = o.extraDebt;
			g.sub = L.t("Your Weighted Oath: the penalty is a quarter heavier.");
			src.grant(p, g);
		}
		if (pl != null && o.itemsToVault) {
			pl.vaultId = src.toVault(p, pl.vow, title, Compat.stacks(pl.items));
			if (pl.vaultId == null) pl.heldUntil = now + Store.cfg.heldHours * Days.HOUR;
			Server.note(p, L.f("Your pledge on \"%s\" is forfeit: finish it late or pay the ransom", title), 0xFFEF7A68, "minecraft:ender_eye");
		}
		for (String n : o.notes) Server.note(p, n, 0xFFC8B88A, "minecraft:gunpowder");
		if (b != null) { b.state = "missed"; b.settledAt = now; }
		if (pl != null) { pl.state = "missed"; pl.settledAt = now; }
	}

	static void redeemed(ServerPlayer p, Model.PlayerRites pr, VowSource src, Model.Bind b, Model.Pledge pl, long now) {
		if (pl != null && "missed".equals(pl.state)) {
			if (pl.vaultId != null) src.fromVault(p, pl.vaultId);
			else if (pl.heldUntil > now) Compat.give(p, pl.items, 1);
			pl.state = "redeemed";
			pl.settledAt = now;
			Server.note(p, "Finished late: your pledged items came back", 0xFF6FB0FF, "minecraft:recovery_compass");
		}
		if (b != null && "missed".equals(b.state)) { b.state = "redeemed"; b.settledAt = now; }
	}

	static void gone(ServerPlayer p, Model.Bind b, Model.Pledge pl) {
		long now = System.currentTimeMillis();
		if (pl != null && "open".equals(pl.state)) {
			Compat.give(p, pl.items, 1);
			Compat.give(p, pl.paid, 1);
			Server.note(p, L.f("\"%s\" is gone: your pledge came back", pl.title), 0xFFC8B88A, "minecraft:paper");
		}
		if (pl != null) { pl.state = "gone"; pl.settledAt = now; }
		if (b != null) { b.state = "gone"; b.settledAt = now; Candles.remove(p.level().getServer(), b); }
	}

	static boolean vigil(ServerPlayer p, Model.PlayerRites pr, String k, Model.Pledge pl, Model.Bind b, long now) {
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
		if (b != null && "open".equals(b.state)) { b.state = o.itemsToVault ? "missed" : "kept"; b.settledAt = now; }
		return true;
	}

	// ------------------------------------------------------------------ candles

	static void candles(MinecraftServer server, ServerPlayer p, Model.PlayerRites pr, long now) {
		boolean changed = false;
		for (Model.Bind b : pr.binds.values()) {
			if (b.candle == null) continue;
			changed |= Candles.sync(server, b, now);
			Candles.flames(server, b, now);
		}
		if (changed) Store.dirty(p.getUUID());
	}

	// ------------------------------------------------------------------ the Pilgrim

	static void maybeVisit(ServerPlayer p, Model.PlayerRites pr, long now) {
		if (pr.visit != null && !pr.visit.gone) return;
		if (!Compat.isOverworld(p) || !Sources.any()) return;
		String today = Server.today();
		if (today.equals(pr.rolledDay) || today.equals(pr.lastVisitDay)) return;
		long start = SESSION_START.getOrDefault(p.getUUID(), now);
		if (now - start < Store.cfg.visitAfterMinutes * Days.MIN) return;
		pr.rolledDay = today;
		Store.dirty(p.getUUID());
		boolean openToday = false;
		for (Model.Vow v : Sources.vows(p)) if (v.grade > 0 && ("today".equals(v.group) || "overdue".equals(v.group))) { openToday = true; break; }
		double chance = Rites.visitChance(Days.between(pr.lastVisitDay, today), openToday, Store.cfg.visitBase, Store.cfg.visitPerDay);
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
		String today = Server.today();
		Pilgrim pg = Compat.spawnPilgrim(p, Store.cfg.arriveMin, Store.cfg.arriveMax);
		if (pg == null) return false;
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
		Server.note(p, "A bell tolls far away... someone hooded walks toward you.", 0xFFB48CFF, "minecraft:bell");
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
			if (e != null) Compat.actionBar(p, "The Pilgrim bows his empty hood. His road calls him on.", 0x9A8F74);
		}
		if (talking) v.departAt = 0;
		if (v.departAt > 0) v.leave = Math.min(v.leave, v.departAt);
		if (now >= v.leave) {
			if (e instanceof Pilgrim pg) vanish(pg, false);
			else endVisit(p, pr);
			return;
		}
		if (e == null || !Store.cfg.particles || ticks % 40 != 0) return;
		ServerLevel level = (ServerLevel) e.level();
		double t = (ticks / 20.0) * 0.6;
		for (int i = 0; i < 2; i++) {
			double a = t + i * Math.PI;
			Compat.particles(level, ParticleTypes.SOUL_FIRE_FLAME, e.getX() + Math.cos(a) * 0.9, e.getY() + 1.9 + 0.15 * Math.sin(t * 2 + i), e.getZ() + Math.sin(a) * 0.9, 2, 0.03, 0.0);
		}
		Compat.particles(level, ParticleTypes.FALLING_WATER, e.getX(), e.getY() + 1.6, e.getZ(), 3, 0.25, 0.0);
		Compat.particles(level, ParticleTypes.WHITE_ASH, e.getX(), e.getY() + 0.3, e.getZ(), 4, 0.3, 0.01);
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
			Server.note(p, L.f("He left you a line for your Litany: \"%s\"", Litany.text(v.gift)), 0xFFC58CFF, "vowkeeper_veiled:litany_scroll");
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
