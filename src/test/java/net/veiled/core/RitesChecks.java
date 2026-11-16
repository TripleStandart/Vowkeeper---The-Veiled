package net.veiled.core;

import java.time.ZoneId;
import java.util.List;

/**
 * Checks for the rite rules. Runs with plain Java (java RitesChecks) and from JUnit (RitesTest).
 * Every number in design addendum 12 that the code relies on is checked here.
 */
public final class RitesChecks {
	static int passed = 0;
	static final java.util.List<String> FAILED = new java.util.ArrayList<>();

	static void check(String name, boolean ok) {
		if (ok) passed++; else FAILED.add(name);
	}

	static void eq(String name, Object want, Object got) {
		boolean ok = want == null ? got == null : want.equals(got);
		if (!ok) FAILED.add(name + ": wanted " + want + ", got " + got); else passed++;
	}

	static final ZoneId Z = ZoneId.of("Europe/Berlin");
	static final long NOW = java.time.ZonedDateTime.of(2026, 11, 13, 18, 0, 0, 0, Z).toInstant().toEpochMilli();

	static Model.Vow vow(String id, int grade, double w, int reward, int penalty, Long deadline) {
		Model.Vow v = new Model.Vow();
		v.id = id; v.source = "test"; v.title = "Task " + id; v.grade = grade; v.weight = w; v.reward = reward; v.penalty = penalty;
		v.deadline = deadline; v.group = "week";
		return v;
	}

	static Model.Pledge pledge(String kind, long at, int grade, String cls) {
		Model.Pledge p = new Model.Pledge();
		p.kind = kind; p.at = at; p.grade = grade; p.offerClass = cls;
		return p;
	}

	public static List<String> run() {
		passed = 0;
		FAILED.clear();

		// ranks
		eq("level 0", 1, Rites.level(0));
		eq("level 9", 1, Rites.level(9));
		eq("level 10", 2, Rites.level(10));
		eq("level 30", 3, Rites.level(30));
		eq("level 70", 4, Rites.level(70));
		eq("level 150", 5, Rites.level(150));
		eq("title 3", "Celebrant", Rites.title(3));
		eq("next at 1", 10, Rites.nextAt(1));
		eq("next at 5", -1, Rites.nextAt(5));
		eq("binds Acolyte", 2, Rites.bindLimit(1));
		eq("binds Hierophant", 5, Rites.bindLimit(4));
		eq("binds Oracle unlimited", Integer.MAX_VALUE, Rites.bindLimit(5));
		eq("devotion kept medium", 3, Rites.devotionForKept(3));
		eq("devotion kept hard", 5, Rites.devotionForKept(4));
		eq("devotion kept epic", 7, Rites.devotionForKept(5));

		// tiers and offerings
		eq("tier trivial", 0, Rites.tier(0.5));
		eq("tier easy", 1, Rites.tier(1.0));
		eq("tier medium", 1, Rites.tier(2.0));
		eq("tier hard", 2, Rites.tier(3.2));
		eq("tier epic", 3, Rites.tier(5.0));
		eq("votive easy asks 3 iron", 3, Rites.findOffer(Rites.votiveOptions(1), "minecraft:iron_ingot").count());
		eq("votive epic asks 2 diamonds", 2, Rites.findOffer(Rites.votiveOptions(3), "minecraft:diamond").count());
		check("twin not on trivial", Rites.twinCaps(0).isEmpty());
		eq("twin hard cap 2 diamonds", 2, Rites.findOffer(Rites.twinCaps(2), "minecraft:diamond").count());
		eq("class iron", "common", Rites.offerClass("minecraft:iron_ingot"));
		eq("class emerald", "fine", Rites.offerClass("minecraft:emerald"));
		eq("class diamond", "precious", Rites.offerClass("minecraft:diamond"));
		eq("class bread", null, Rites.offerClass("minecraft:bread"));
		eq("votive pct fine", 30, Rites.votivePct("fine"));
		eq("echo costs", "1 Echo Shard or 3 Veiled Wax", Rites.costText(Rites.ECHO));

		// kept: binding, typed bonus only on a kept vow
		Model.Bind b = new Model.Bind();
		Rites.Outcome o = Rites.kept(b, null, 68, NOW);
		eq("bound +10 % of 68", 7, o.favor);
		b.typed = true;
		o = Rites.kept(b, null, 68, NOW);
		eq("bound + typed = 7 + 3", 10, o.favor);
		eq("two chips", 2, o.chips.size());
		Rites.Outcome m = Rites.missed(b, null, 41);
		eq("typed bonus never on a miss", 0, m.extraDebt + m.favor);

		// stronger Litany lines bind harder
		eq("tier o1", 0, Litany.tier("o1"));
		eq("tier c5", 1, Litany.tier("c5"));
		eq("tier o11", 2, Litany.tier("o11"));
		eq("tier c17", 3, Litany.tier("c17"));
		eq("tier o24", 4, Litany.tier("o24"));
		eq("power of starters", 0, Litany.power("o1", "c4"));
		eq("power of the two last lines", 10, Litany.power("o24", "c22"));
		Model.Bind strong = new Model.Bind();
		strong.power = Litany.power("o24", "c24");
		eq("dread lines: +20 % of 68", 14, Rites.kept(strong, null, 68, NOW).favor);
		strong.power = Litany.power("o12", "c6");
		eq("sworn + spoken: +13 % of 100", 13, Rites.kept(strong, null, 100, NOW).favor);
		eq("no bonus from lines on a miss", 0, Rites.missed(strong, null, 41).extraDebt);
		String prevLen = "";
		boolean longer = true;
		for (int t = 0; t < 5; t++) {
			int sum = 0, n = 0;
			for (var e : Litany.OPENINGS.entrySet()) if (Litany.tier(e.getKey()) == t) { sum += e.getValue().length(); n++; }
			for (var e : Litany.CLOSINGS.entrySet()) if (Litany.tier(e.getKey()) == t) { sum += e.getValue().length(); n++; }
			String avg = String.format("%05d", sum * 100 / n);
			if (avg.compareTo(prevLen) <= 0) longer = false;
			prevLen = avg;
		}
		check("each tier's lines are longer than the last", longer);
		eq("preview with power", "+ +18 % reward: about +12 Favor", Rites.preview(Rites.BIND, vow("p", 4, 3.0, 68, 41, null), null, 0, false, false, 8).get(0));

		// votive
		o = Rites.kept(null, pledge(Rites.VOTIVE, NOW - Days.HOUR, 4, "fine"), 68, NOW);
		eq("votive fine +30 %", 20, o.favor);
		eq("votive items back x1", 1, o.itemsBack);
		m = Rites.missed(null, pledge(Rites.VOTIVE, NOW, 4, "fine"), 41);
		check("votive broken -> vault", m.itemsToVault);

		// weighted: reward x1.5, penalty x1.25
		o = Rites.kept(null, pledge(Rites.WEIGHTED, NOW, 3, null), 30, NOW);
		eq("weighted +50 %", 15, o.favor);
		m = Rites.missed(null, pledge(Rites.WEIGHTED, NOW, 3, null), 41);
		eq("weighted miss +25 % Debt (rounded up)", 11, m.extraDebt);
		check("rewards bigger than losses (weighted)", o.favor > Rites.missed(null, pledge(Rites.WEIGHTED, NOW, 3, null), 18).extraDebt);

		// haste
		Model.Pledge h = pledge(Rites.HASTE, NOW, 3, null);
		h.emberUntil = NOW + 3 * Days.HOUR;
		o = Rites.kept(null, h, 30, NOW + 2 * Days.HOUR);
		eq("haste in time +40 %", 12, o.favor);
		eq("haste in time: a Common Cache", "common", o.cache);
		o = Rites.kept(null, h, 30, NOW + 5 * Days.HOUR);
		eq("haste too late: nothing", 0, o.favor);
		m = Rites.missed(null, h, 20);
		eq("haste miss costs nothing extra", 0, m.extraDebt);

		// echo and twin: the wax must set (4 h)
		o = Rites.kept(null, pledge(Rites.ECHO, NOW - 5 * Days.HOUR, 3, null), 40, NOW);
		eq("echo +100 %", 40, o.favor);
		eq("echo medium -> uncommon cache", "uncommon", o.cache);
		o = Rites.kept(null, pledge(Rites.ECHO, NOW - 5 * Days.HOUR, 5, null), 40, NOW);
		eq("echo epic -> rare cache", "rare", o.cache);
		o = Rites.kept(null, pledge(Rites.ECHO, NOW - 2 * Days.HOUR, 3, null), 40, NOW);
		eq("echo too soon: no bonus", 0, o.favor);
		check("echo too soon: seal back", o.refundPaid);
		o = Rites.kept(null, pledge(Rites.TWIN, NOW - 5 * Days.HOUR, 3, null), 40, NOW);
		eq("twin doubled", 2, o.itemsBack);
		o = Rites.kept(null, pledge(Rites.TWIN, NOW - Days.HOUR, 3, null), 40, NOW);
		eq("twin too soon: x1", 1, o.itemsBack);
		check("twin too soon: wax back", o.refundPaid);

		// vigil
		o = Rites.vigil(7, 7, 12);
		eq("vigil kept: 25 % x 12 x 7", 21, o.favor);
		eq("vigil kept: cache", "uncommon", o.cache);
		o = Rites.vigil(4, 7, 12);
		eq("vigil half: items back", 1, o.itemsBack);
		eq("vigil half: no favor", 0, o.favor);
		o = Rites.vigil(2, 7, 12);
		check("vigil under half: vault", o.itemsToVault);

		// fair play
		Model.PlayerRites pr = new Model.PlayerRites();
		String today = "2026-11-13", week = Days.weekKey(today);
		Model.Vow v = vow("a", 4, 3.0, 68, 41, NOW + 2 * Days.DAY);
		eq("votive ok", null, Rites.check(Rites.VOTIVE, v, 1, NOW, true, pr, today, week));
		check("twin needs Oracle", Rites.check(Rites.TWIN, v, 4, NOW, true, pr, today, week) != null);
		eq("twin ok at Oracle", null, Rites.check(Rites.TWIN, v, 5, NOW, true, pr, today, week));
		check("not fresh", Rites.check(Rites.VOTIVE, v, 1, NOW, false, pr, today, week) != null);
		Model.Vow late = vow("b", 4, 3.0, 68, 41, NOW + 30 * Days.MIN);
		check("closes 1 h before", Rites.check(Rites.VOTIVE, late, 1, NOW, true, pr, today, week) != null);
		Model.Vow ungraded = vow("c", 0, 1.0, 10, 0, null);
		check("ungraded", Rites.check(Rites.VOTIVE, ungraded, 1, NOW, true, pr, today, week) != null);
		Model.Vow trivial = vow("d", 1, 0.5, 5, 3, NOW + Days.DAY);
		check("twin not on trivial vows", Rites.check(Rites.TWIN, trivial, 5, NOW, true, pr, today, week) != null);
		Model.Vow easy = vow("e", 2, 1.0, 10, 6, NOW + Days.DAY);
		check("echo needs medium+", Rites.check(Rites.ECHO, easy, 5, NOW, true, pr, today, week) != null);
		Model.Vow free = vow("f", 3, 1.5, 15, 0, null);
		check("weighted needs a deadline", Rites.check(Rites.WEIGHTED, free, 5, NOW, true, pr, today, week) != null);
		Model.Vow made = vow("g", 3, 1.5, 15, 9, NOW + 3 * Days.DAY);
		made.createdAt = NOW - 20 * Days.MIN;
		check("made in game: wait 1 h", Rites.check(Rites.VOTIVE, made, 5, NOW, true, pr, today, week) != null);
		made.createdAt = NOW - 2 * Days.HOUR;
		eq("made in game after 1 h ok", null, Rites.check(Rites.VOTIVE, made, 5, NOW, true, pr, today, week));
		pr.twinDay = today;
		check("one twin a day", Rites.check(Rites.TWIN, v, 5, NOW, true, pr, today, week) != null);
		pr.echoWeek = week;
		check("one echo a week", Rites.check(Rites.ECHO, v, 5, NOW, true, pr, today, week) != null);
		pr.pledges.put("test|a", new Model.Pledge());
		check("one pledge per vow", Rites.check(Rites.VOTIVE, v, 5, NOW, true, pr, today, week) != null);
		Model.Vow habit = vow("h", 3, 1.0, 10, 0, null);
		habit.habit = true;
		eq("vigil on habit ok", null, Rites.check(Rites.VIGIL, habit, 2, NOW, true, pr, today, week));
		check("vigil not on tasks", Rites.check(Rites.VIGIL, free, 5, NOW, true, pr, today, week) != null);
		check("habits only vigil", Rites.check(Rites.VOTIVE, habit, 5, NOW, true, pr, today, week) != null);

		// binding limits
		eq("bind ok", null, Rites.checkBind(v, new Model.PlayerRites(), 2));
		check("bind none left", Rites.checkBind(v, new Model.PlayerRites(), 0) != null);
		check("habits can't be bound", Rites.checkBind(habit, new Model.PlayerRites(), 2) != null);
		Model.PlayerRites prb = new Model.PlayerRites();
		Model.Bind ob = new Model.Bind(); ob.state = "open"; prb.binds.put("test|a", ob);
		check("already bound", Rites.checkBind(v, prb, 2) != null);

		// ember dates (rollover 4:00)
		long ember0 = Rites.emberUntil(0, NOW, Z, 4, null);
		eq("ember tonight ends 04:00 next morning", java.time.ZonedDateTime.of(2026, 11, 14, 4, 0, 0, 0, Z).toInstant().toEpochMilli(), ember0);
		eq("ember after the deadline refused", 0L, Rites.emberUntil(2, NOW, Z, 4, NOW + Days.DAY));

		// the Pilgrim
		eq("visit day after", 0.35, Rites.visitChance(1, false, 0.35, 0.15));
		eq("visit 3 days", 0.65, Math.round(Rites.visitChance(3, false, 0.35, 0.15) * 100) / 100.0);
		eq("visit open vows +10 %", 0.45, Math.round(Rites.visitChance(1, true, 0.35, 0.15) * 100) / 100.0);
		eq("visit capped at 1", 1.0, Rites.visitChance(999, true, 0.35, 0.15));
		double[] seq = {0.1, 0.5, 0.9, 0.3};
		int[] k = {0};
		List<String> offers = Rites.drawOffers(() -> seq[k[0]++ % seq.length], false);
		eq("three offers", 3, offers.size());
		check("distinct offers", offers.stream().distinct().count() == 3);
		check("no rain vow without a maker", !offers.contains(Rites.RAINVOW));
		for (int t = 0; t < 200; t++) {
			List<String> o2 = Rites.drawOffers(Math::random, false);
			if (o2.contains(Rites.RAINVOW) || o2.stream().distinct().count() != 3) { FAILED.add("random offers"); break; }
		}
		eq("wax for ash 47 debt, 3 wax", 3, Rites.waxForAsh(3, 47, 0));
		eq("wax for ash capped by visit", 1, Rites.waxForAsh(3, 47, 20));
		eq("wax for ash 8 debt", 0, Rites.waxForAsh(3, 8, 0));

		// the Litany
		String mantra = Litany.mantra("o1", "c1", "Write the report", 4, "before the third dusk");
		eq("mantra", "By ember and by ink, I bind myself: Write the report, a heavy burden, before the third dusk. What I promise, I keep.", mantra);
		eq("deadline today", "before tonight's dusk", Litany.deadlinePhrase(NOW + 3 * Days.HOUR, NOW, Z, 4, false, null));
		eq("deadline tomorrow", "before tomorrow's dusk", Litany.deadlinePhrase(NOW + Days.DAY, NOW, Z, 4, false, null));
		eq("deadline 2 days", "before the third dusk", Litany.deadlinePhrase(NOW + 2 * Days.DAY, NOW, Z, 4, false, null));
		eq("deadline 5 days", "within the week", Litany.deadlinePhrase(NOW + 5 * Days.DAY, NOW, Z, 4, false, null));
		eq("no deadline", "when the time is right", Litany.deadlinePhrase(null, NOW, Z, 4, false, null));
		eq("habit weekly", "3 times this week, as is my custom", Litany.deadlinePhrase(null, NOW, Z, 4, true, "3 times a week"));
		eq("clean removes formatting", "Fix bike", Litany.clean("§cFix\u0007 bike"));
		check("typed ignores case and punctuation", Litany.typedComplete("by ember AND by ink i bind myself write the report a heavy burden before the third dusk what i promise i keep", mantra));
		eq("typed progress (letters only)", 5, Litany.typedProgress("By emb", mantra));
		check("typed wrong letter stops", Litany.typedProgress("By x", mantra) == 2);
		eq("24 openings", 24, Litany.OPENINGS.size());
		eq("24 closings", 24, Litany.CLOSINGS.size());
		Model.PlayerRites fresh = new Model.PlayerRites();
		eq("starts with 8 fragments", 8, fresh.fragments.size());
		eq("next fragment", "o5", Litany.nextFragment(fresh.fragments));
		fresh.fragments.add("o5");
		eq("then a closing", "c5", Litany.nextFragment(fresh.fragments));

		// days
		eq("day key before rollover", "2026-11-12", Days.dayKey(java.time.ZonedDateTime.of(2026, 11, 13, 2, 0, 0, 0, Z).toInstant().toEpochMilli(), 4, Z));
		eq("between", 3, Days.between("2026-11-10", "2026-11-13"));
		eq("between never", 999, Days.between(null, "2026-11-13"));

		// preview text
		List<String> pv = Rites.preview(Rites.VOTIVE, v, "minecraft:emerald", 2, false, false);
		eq("preview votive first line", "+ +40 % reward: about +27 Favor", pv.get(0));
		check("preview votive broken line", pv.get(pv.size() - 1).startsWith("- 2 Emeralds go to the Collector's vault"));

		// German
		L.forced = "de_de";
		try {
			eq("de mantra", "Bei Glut und bei Tinte, binde ich mich: Bericht schreiben, eine schwere Last, vor der dritten Dämmerung. Was ich verspreche, halte ich.",
				Litany.mantra("o1", "c1", "Bericht schreiben", 4, Litany.deadlinePhrase(NOW + 2 * Days.DAY, NOW, Z, 4, false, null)));
			eq("de span", "2 Std. 05 Min.", Days.span(2 * Days.HOUR + 5 * Days.MIN));
			eq("de title", "Orakel", Rites.title(5));
			eq("de costs", "1 Echoscherbe oder 3 Schleierwachs", Rites.costText(Rites.ECHO));
			eq("de reason", "Der Geweihte muss zuerst Orakel sein.", Rites.check(Rites.TWIN, v, 4, NOW, true, new Model.PlayerRites(), today, week));
			eq("de chip", "Durch Mantra gebunden", Rites.kept(new Model.Bind(), null, 50, NOW).chips.get(0).label());
			eq("de habit period", "3-mal diese Woche, wie es mein Brauch ist", Litany.deadlinePhrase(null, NOW, Z, 4, true, "3 times a week"));
			eq("de line 24", 24, LangDe.OPENINGS.length + 0 * LangDe.CLOSINGS.length);
			check("de typing works with umlauts", Litany.typedComplete("bei glut und bei tinte binde ich mich bericht schreiben eine schwere last vor der dritten dämmerung was ich verspreche halte ich",
				Litany.mantra("o1", "c1", "Bericht schreiben", 4, "vor der dritten Dämmerung")));
			int bad = 0;
			for (var e : LangDe.MAP.entrySet()) {
				if (!e.getKey().contains("%s") && !e.getKey().contains("%%")) continue;
				int n = e.getKey().split("%s", -1).length - 1;
				Object[] args = new Object[n];
				java.util.Arrays.fill(args, "x");
				try { String.format(e.getKey(), args); String.format(e.getValue(), args); } catch (Exception ex) { bad++; FAILED.add("format: " + e.getKey()); }
			}
			eq("every German text formats", 0, bad);
			for (Rites.Def d : Rites.VOTARY_RITES) check("de label " + d.id(), LangDe.MAP.containsValue(d.label()));
		} finally {
			L.forced = "auto";
		}
		eq("back to English", "Oracle", Rites.title(5));

		List<String> out = new java.util.ArrayList<>();
		out.add(passed + " checks passed, " + FAILED.size() + " failed");
		out.addAll(FAILED);
		return out;
	}

	public static void main(String[] args) {
		List<String> r = run();
		for (String s : r) System.out.println(s);
		if (!FAILED.isEmpty()) System.exit(1);
	}
}
