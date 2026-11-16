package net.vowkeeper.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The Potato Timer: a pomodoro timer (there are no tomatoes in Minecraft). Pure Java, driven by real time.
 * A flow is: session, short break, session, ... with a long break after every 4th session, until the planned number of
 * sessions is done. Every finished session pays Favor at the moment its break starts.
 */
public final class Pomodoro {
	private Pomodoro() {}

	public static final int LONG_EVERY = 4;
	public static final long MIN = 60000L;
	/** a phase that ended this long ago means the player was away: the flow ends there */
	public static final long STALE = 10 * MIN;

	public static boolean active(Ledger.Pomo p) { return p != null && p.phase != null; }

	public static boolean working(Ledger.Pomo p) { return p != null && "work".equals(p.phase); }

	static int clamp(int v, int a, int b) { return Math.max(a, Math.min(b, v)); }

	/** Start a flow. The lock choice is made here and can't be changed until the flow is over. */
	public static void start(Ledger L, int workMin, int shortMin, int longMin, int planned, boolean lock, long now) {
		Ledger.Pomo p = L.pomo == null ? (L.pomo = new Ledger.Pomo()) : L.pomo;
		if (active(p)) return;
		p.workMin = clamp(workMin, 10, 90);
		p.shortMin = clamp(shortMin, 1, 30);
		p.longMin = clamp(longMin, 5, 60);
		p.planned = clamp(planned, 1, 12);
		p.lock = lock;
		p.done = 0;
		p.flowStart = now;
		p.phase = "work";
		p.phaseStart = now;
		p.phaseEnd = now + p.workMin * MIN;
	}

	/** Stop the flow. The unfinished session pays nothing. */
	public static void stop(Ledger L) {
		if (L.pomo != null) { L.pomo.phase = null; L.pomo.phaseEnd = 0; }
	}

	/** Favor for one finished session: the setting is for 25 minutes, longer or shorter sessions scale with it */
	public static int reward(Config cfg, int workMin) {
		return (int) Math.max(1, Grading.round(cfg.pomoReward * Math.min(workMin, 60) / 25.0));
	}

	/** Advance the flow. Call about once a second while the player is online. */
	public static List<Event> tick(Ledger L, long now, Config cfg, Engine.Api api) {
		List<Event> ev = new ArrayList<>();
		Ledger.Pomo p = L.pomo;
		if (!active(p) || now < p.phaseEnd) return ev;
		boolean stale = now - p.phaseEnd > STALE;
		if (p.phase.equals("work")) {
			p.done++;
			String day = String.valueOf(now / Days.DAY);
			if (!day.equals(p.day)) { p.day = day; p.rewardedToday = 0; }
			int amount = 0;
			if (p.rewardedToday < cfg.pomoDailyCap) {
				p.rewardedToday++;
				amount = reward(cfg, p.workMin);
				// like every reward, half of it pays off Debt first
				int paid = L.debt > 0 ? Math.min(L.debt, amount / 2) : 0;
				L.debt -= paid;
				L.favor += amount - paid;
				L.lifetime += amount;
				Engine.log(L, now, "Potato session " + p.done + " of " + p.planned, "Focused " + p.workMin + " min", amount - paid, -paid);
			}
			L.stats.pomos++;
			Event e = new Event("pomo", "Potato session " + p.done + " of " + p.planned + " done"
				+ (amount > 0 ? ": +" + amount + " Favor." : " (today's session rewards are used up)."));
			e.title = "Session " + p.done + " of " + p.planned; e.favor = amount; e.done = p.done; e.goal = p.planned; e.level = p.workMin;
			ev.add(e);
			if (L.stats.pomos >= 25) Engine.grantDeed(L, "potato", now, ev);
			if (p.done >= p.planned) {
				Event f = new Event("pomo-flow", "Potato flow complete: " + p.planned + " sessions, " + p.planned * p.workMin + " minutes of focus.");
				f.title = p.planned + (p.planned == 1 ? " session" : " sessions") + ", " + p.planned * p.workMin + " minutes";
				if (p.planned >= LONG_EVERY && api != null && Engine.addPick(L, api, "common", "Potato flow", false) != null) f.rarity = "common";
				ev.add(f);
				p.phase = null;
			} else if (stale) {
				p.phase = null;
				ev.add(new Event("pomo-ended", "The potato flow ended while you were away."));
			} else {
				boolean lng = p.done % LONG_EVERY == 0;
				p.phase = lng ? "long" : "short";
				p.phaseStart = now;
				p.phaseEnd = now + (lng ? p.longMin : p.shortMin) * MIN;
			}
		} else {
			if (stale) {
				p.phase = null;
				ev.add(new Event("pomo-ended", "The potato flow ended while you were away."));
			} else {
				p.phase = "work";
				p.phaseStart = now;
				p.phaseEnd = now + p.workMin * MIN;
				Event e = new Event("pomo-start", "Break over: potato session " + (p.done + 1) + " of " + p.planned + " starts.");
				e.done = p.done + 1; e.goal = p.planned;
				ev.add(e);
			}
		}
		return ev;
	}

	/** "24:59" */
	public static String clock(long ms) {
		long s = Math.max(0, (ms + 999) / 1000);
		return String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60);
	}
}
