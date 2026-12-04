package net.vowkeeper;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import net.veiled.api.VowSource;
import net.veiled.core.Model;

import net.vowkeeper.core.Days;
import net.vowkeeper.core.Engine;
import net.vowkeeper.core.Grading;
import net.vowkeeper.core.Ledger;
import net.vowkeeper.core.Moment;
import net.vowkeeper.core.SpData;
import net.vowkeeper.core.View;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Veiled's bridge into Vowkeeper. It lives in Vowkeeper's package (inside The Veiled's jar), so it can use
 * Vowkeeper's own server classes without any change to Vowkeeper. Fabric loads every mod with one class loader,
 * which makes this work. Loaded only when Vowkeeper is installed.
 *
 * Only reads Vowkeeper's view of Super Productivity; nothing here ever talks to SP.
 */
public final class VeiledBridge implements VowSource {

	@Override public String id() { return "vowkeeper"; }

	@Override public String label() { return "SP"; }

	static ServerState.PD pd(ServerPlayer p) { return ServerState.pd(p); }

	@Override
	public List<Model.Vow> vows(ServerPlayer p) {
		List<Model.Vow> out = new ArrayList<>();
		ServerState.PD d = pd(p);
		if (d.data == null || d.L.created == 0) return out;
		View v = ServerState.view(p, d);
		for (View.Row r : v.rows) {
			if (r.done || "note".equals(r.group) || "done".equals(r.group)) continue;
			Model.Vow m = new Model.Vow();
			m.id = r.id;
			m.source = id();
			m.title = r.title;
			m.group = r.group;
			m.grade = r.grade;
			m.weight = Grading.weight(Math.max(r.grade, 0), r.est, r.spent, r.prio);
			m.reward = r.reward;
			m.penalty = r.penalty;
			m.deadline = r.deadline;
			out.add(m);
		}
		for (View.HabitRow h : v.habits) {
			Model.Vow m = new Model.Vow();
			m.id = h.id;
			m.source = id();
			m.title = h.title;
			m.group = "habit";
			m.habit = true;
			m.grade = h.grade;
			m.weight = Grading.habitWeight(Math.max(h.grade, 0));
			m.reward = h.reward;
			m.penalty = h.period == null ? h.penaltyEach : h.debtIfMissed;
			m.period = h.periodText == null ? "daily" : h.periodText;
			// one round of it can be carried by a candle: today (daily), or the current period
			String today = ServerState.today(d);
			m.due = h.period != null || h.dueToday;
			m.roundStart = h.period == null ? today : (h.periodStart == null ? today : h.periodStart);
			m.roundEnd = h.period == null ? today : (h.periodFinish == null ? today : h.periodFinish);
			try { m.deadline = net.veiled.core.Days.endOfDay(m.roundEnd, ServerState.cfg.dayRolloverHour, java.time.ZoneId.systemDefault()); }
			catch (RuntimeException ignored) { }
			out.add(m);
		}
		return out;
	}

	@Override
	public Status status(ServerPlayer p, String vowId) {
		ServerState.PD d = pd(p);
		Ledger.TaskRec rec = d.L.tasks.get(vowId);
		SpData.Task t = null;
		if (d.data != null) for (SpData.Task x : d.data.tasks) if (vowId.equals(x.id)) { t = x; break; }
		if (rec == null) return d.data != null && t == null ? Status.GONE : Status.OPEN;
		long doneAt = t != null && t.doneOn != null ? t.doneOn : 0;
		if (rec.missed && rec.rewarded) return new Status("redeemed", rec.rewardAmt, rec.penalty, doneAt);
		if (rec.rewarded) return new Status("kept", rec.rewardAmt, rec.penalty, doneAt == 0 ? System.currentTimeMillis() : doneAt);
		if (rec.missed) return new Status("missed", 0, rec.penalty, 0);
		if (d.data != null && t == null) return Status.GONE;
		return Status.OPEN;
	}

	@Override
	public boolean fresh(ServerPlayer p) {
		ServerState.PD d = pd(p);
		return d.data != null && Math.abs(System.currentTimeMillis() - d.data.fetched) < 2 * 60_000L;
	}

	@Override
	public void setGrade(ServerPlayer p, String vowId, int grade) {
		Actions.handle(p, new Net.Action("grade", vowId, Math.max(1, Math.min(5, grade))));
	}

	@Override
	public void grant(ServerPlayer p, Grant g) {
		ServerState.PD d = pd(p);
		Ledger L = d.L;
		if (g.favor > 0) { L.favor += g.favor; L.lifetime += g.favor; }
		if (g.favor < 0) L.favor = Math.max(0, L.favor + g.favor);
		if (g.debt > 0) { L.debt += g.debt; L.lastDebtUp = System.currentTimeMillis(); }
		if (g.cache != null) Engine.addPick(L, ServerState.api(p, d, ServerState.today(d)), g.cache, "Rite", false);
		if (g.favor > 0 || g.debt > 0 || g.cache != null || !g.items.isEmpty()) {
			Moment m = new Moment();
			m.kind = g.good ? "done" : "miss";
			m.headline = g.headline;
			m.title = g.title;
			m.sub = g.sub;
			m.grade = g.grade;
			m.favor = Math.max(0, g.favor);
			m.debt = g.debt;
			m.bonuses = new ArrayList<>(g.chips);
			m.cache = g.cache;
			m.items = new ArrayList<>(g.items);
			Moment.push(L, m, ThreadLocalRandom.current().nextDouble());
		}
		d.dirty = true;
		if (g.favor > 0) Actions.afterFavorChange(p, d);
		ServerState.sendState(p);
	}

	@Override
	public String toVault(ServerPlayer p, String vowId, String title, List<ItemStack> stacks) {
		ServerState.PD d = pd(p);
		var server = p.level().getServer();
		Ledger.VaultEntry v = new Ledger.VaultEntry();
		v.id = "v" + System.currentTimeMillis() + ThreadLocalRandom.current().nextInt(1000, 9999);
		v.task = vowId;
		v.taskTitle = title;
		java.util.Map<String, Integer> agg = new java.util.LinkedHashMap<>();
		java.util.Map<String, String> names = new java.util.LinkedHashMap<>();
		for (ItemStack st : stacks) {
			if (st.isEmpty()) continue;
			v.stacks.add(McCompat.saveStack(server, st));
			v.count += st.getCount();
			agg.merge(McCompat.itemId(st), st.getCount(), Integer::sum);
			names.putIfAbsent(McCompat.itemId(st), McCompat.plainName(st));
		}
		if (v.count == 0) return null;
		for (var e : agg.entrySet()) v.labels.add(e.getValue() + " " + names.get(e.getKey()));
		v.names.addAll(agg.keySet());
		v.forfeit = System.currentTimeMillis() + (ServerState.cfg.harsh ? 24 : ServerState.cfg.vaultHours) * Days.HOUR;
		v.ransom = Math.max(10, v.count * 3);
		d.L.vault.add(v);
		d.dirty = true;
		ServerState.sendState(p);
		return v.id;
	}

	@Override
	public boolean fromVault(ServerPlayer p, String vaultId) {
		ServerState.PD d = pd(p);
		for (int i = 0; i < d.L.vault.size(); i++) {
			Ledger.VaultEntry v = d.L.vault.get(i);
			if (!v.id.equals(vaultId)) continue;
			d.L.vault.remove(i);
			Collector.giveBack(p, v);
			d.dirty = true;
			ServerState.sendState(p);
			return true;
		}
		return false;
	}

	@Override
	public List<Model.VaultInfo> vault(ServerPlayer p) {
		List<Model.VaultInfo> out = new ArrayList<>();
		for (Ledger.VaultEntry v : pd(p).L.vault) {
			Model.VaultInfo i = new Model.VaultInfo();
			i.id = v.id; i.vow = v.task; i.title = v.taskTitle; i.labels = new ArrayList<>(v.labels); i.ransom = v.ransom; i.forfeit = v.forfeit;
			out.add(i);
		}
		return out;
	}

	@Override
	public boolean halveRansom(ServerPlayer p, String vaultId) {
		ServerState.PD d = pd(p);
		for (Ledger.VaultEntry v : d.L.vault) {
			if (!v.id.equals(vaultId)) continue;
			v.ransom = Math.max(1, v.ransom / 2);
			d.dirty = true;
			ServerState.sendState(p);
			return true;
		}
		return false;
	}

	@Override public int debt(ServerPlayer p) { return pd(p).L.debt; }

	@Override
	public int payDebt(ServerPlayer p, int amount) {
		ServerState.PD d = pd(p);
		int paid = Math.max(0, Math.min(amount, d.L.debt));
		d.L.debt -= paid;
		d.dirty = true;
		ServerState.sendState(p);
		return paid;
	}

	@Override
	public List<Model.TrialInfo> trials(ServerPlayer p) {
		List<Model.TrialInfo> out = new ArrayList<>();
		Ledger.Trials T = pd(p).L.trials;
		if (T == null) return out;
		for (Ledger.Trial t : T.list) {
			if (t.done) continue;
			Model.TrialInfo i = new Model.TrialInfo();
			i.id = t.id; i.text = t.text; i.progress = t.progress; i.goal = t.goal;
			out.add(i);
		}
		return out;
	}

	@Override
	public boolean rerollTrial(ServerPlayer p, String trialId) {
		ServerState.PD d = pd(p);
		Ledger.Trials T = d.L.trials;
		if (T == null) return false;
		for (int i = 0; i < T.list.size(); i++) {
			Ledger.Trial t = T.list.get(i);
			if (!t.id.equals(trialId) || t.done) continue;
			List<Engine.TrialDef> pool = new ArrayList<>();
			for (Engine.TrialDef def : Engine.TRIAL_POOL) {
				boolean taken = false;
				for (Ledger.Trial x : T.list) if (x.id.equals(def.id())) taken = true;
				if (!taken) pool.add(def);
			}
			if (pool.isEmpty()) return false;
			Engine.TrialDef def = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
			int goal = def.goals()[ThreadLocalRandom.current().nextInt(def.goals().length)];
			Ledger.Trial n = new Ledger.Trial();
			n.id = def.id(); n.stat = def.stat(); n.max = def.max(); n.goal = goal; n.text = String.format(def.text(), goal);
			T.list.set(i, n);
			d.dirty = true;
			ServerState.sendState(p);
			return true;
		}
		return false;
	}

	@Override
	public boolean keptToday(ServerPlayer p) {
		ServerState.PD d = pd(p);
		return ServerState.today(d).equals(d.L.comboDay) && d.L.combo > 0;
	}

	@Override
	public Status habitStatus(ServerPlayer p, String habitId, String roundStart, String roundEnd) {
		ServerState.PD d = pd(p);
		if (d.data == null) return Status.OPEN;
		View v = ServerState.view(p, d);
		View.HabitRow h = null;
		for (View.HabitRow x : v.habits) if (x.id.equals(habitId)) { h = x; break; }
		if (h == null) return Status.GONE;
		String today = ServerState.today(d);
		int pen = h.period == null ? h.penaltyEach : h.debtIfMissed;
		long now = System.currentTimeMillis();
		if (h.period == null) {
			// a daily habit: the round is one day
			if (roundEnd.equals(today)) return h.keptToday ? new Status("kept", h.reward, pen, now) : Status.OPEN;
			int i = h.days.indexOf(roundEnd);
			if (i < 0) return today.compareTo(roundEnd) > 0 ? new Status("missed", 0, pen, 0) : Status.OPEN;
			return ok(h, i) ? new Status("kept", h.reward, pen, now) : new Status("missed", 0, pen, 0);
		}
		// weekly, monthly, every few days: the round is the period the candle was kindled in
		if (today.compareTo(roundEnd) <= 0) return h.done >= Math.max(1, h.goal) ? new Status("kept", h.reward, pen, now) : Status.OPEN;
		int kept = 0;
		for (int i = 0; i < h.days.size(); i++) {
			String day = h.days.get(i);
			if (day != null && day.compareTo(roundStart) >= 0 && day.compareTo(roundEnd) <= 0 && ok(h, i)) kept++;
		}
		return kept >= Math.max(1, h.goal) ? new Status("kept", h.reward, pen, now) : new Status("missed", 0, pen, 0);
	}

	private static boolean ok(View.HabitRow h, int i) {
		double val = i < h.values.size() && h.values.get(i) != null ? h.values.get(i) : 0;
		return h.target > 0 ? val >= h.target : val > 0;
	}

	@Override
	public int[] habitWeek(ServerPlayer p, String habitId) {
		ServerState.PD d = pd(p);
		if (d.data == null) return new int[]{0, 7};
		View v = ServerState.view(p, d);
		for (View.HabitRow h : v.habits) {
			if (!h.id.equals(habitId)) continue;
			int kept = 0, due = 0;
			// the strip holds the last 7 days, then today: count the 7 finished days
			int n = Math.min(7, h.values.size());
			for (int i = 0; i < n; i++) {
				boolean sched = i < h.scheduled.size() && Boolean.TRUE.equals(h.scheduled.get(i));
				double val = h.values.get(i) == null ? 0 : h.values.get(i);
				boolean ok = h.target > 0 ? val >= h.target : val > 0;
				if (h.period == null) { if (sched) due++; if (sched && ok) kept++; }
				else if (ok) kept++;
			}
			if (h.period != null) due = Math.max(1, Math.min(7, h.goal > 0 ? h.goal : 1));
			return new int[]{kept, Math.max(1, due)};
		}
		return new int[]{0, 7};
	}

	@Override public List<String> altarBlocks() { return List.of("vowkeeper:vow_altar"); }

	@Override
	public boolean toast(ServerPlayer p, String text, int argb, String icon) {
		ServerState.toast(p, text, argb, icon);
		return true;
	}

	/** Vowkeeper's client reads SP every minute and on opening the Vowbook; The Veiled's screen asks for a read too. */
	@Override public void wantSync(ServerPlayer p) { }
}
