package net.vowkeeper.core;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The plain snapshot the rule engine reads: what SP says right now, plus day keys. */
public class Snapshot {
	public String today, yesterday, week;
	public List<String> pastDays = new ArrayList<>();
	/** 40 days of history, so weekly and monthly habits can be judged even after a week away */
	public List<String> historyDays = new ArrayList<>();
	public Map<String, String> prevOf = new HashMap<>();
	public Map<String, Integer> dow = new HashMap<>();
	public List<STask> tasks = new ArrayList<>();
	public List<SHabit> habits = new ArrayList<>();
	public Map<String, String> projectNames = new HashMap<>();
	public boolean perfectToday;
	/** first snapshot of a session: caps new Debt (the Reckoning) */
	public boolean first;

	public static class STask {
		public String id, title, project, deadlineDay;
		public boolean done, needsGrade;
		/** deadline = a real (binding) deadline only: SP's deadline field, or a planned date the player confirmed */
		public Long doneOn, deadline;
		/** the date it's planned for in SP (due day / scheduled time): a plan, never punished by itself */
		public Long planned;
		/** it has a deadline in SP's own deadline field */
		public boolean explicit;
		/** the player marked it as a list or a note: not a task */
		public boolean note;
		public String kind;
		public long grace, est, spent;
		public int grade;
		public Integer prio;
	}

	public static class SHabit {
		public String id, title;
		public int grade;
		public double target;
		public boolean[] weekdays;
		/** null = daily; "week" | "month" | "days" */
		public String period;
		public int n, every;
		public boolean stopwatch;
		public Map<String, Double> values = new HashMap<>();
	}

	/** Options that come from the player and the server config. */
	public static class Opts {
		public int rollover;
		public int graceMin = 120;
		public Map<String, Integer> gradeTags = Config.defaultTags();
		/** in-game grades: task id -> 1..5 */
		public Map<String, Integer> grades = new HashMap<>();
		/** the ledger's task records (for what the player decided about each task) */
		public Map<String, Ledger.TaskRec> recs = new HashMap<>();
		public ZoneId zone = ZoneId.systemDefault();
	}

	public static int tagGrade(SpData.Task task, SpData data, Map<String, Integer> gradeTags) {
		int g = 0;
		for (String id : task.tags) {
			String title = data.tags.get(id);
			if (title == null) continue;
			String key = title.trim().replaceFirst("^#", "").toLowerCase(Locale.ROOT);
			Integer v = gradeTags.get(key);
			if (v != null) g = Math.max(g, Grading.clamp(v, 1, 5));
		}
		return g;
	}

	public static int gradeOf(SpData.Task task, SpData data, Opts opts) {
		Integer o = opts.grades.get(task.id);
		if (o != null && o > 0) return o;
		return tagGrade(task, data, opts.gradeTags);
	}

	/** A task's dates: scheduling (a plan) and deadlines are two separate things. */
	public static final class Dates {
		/** binding deadline, or null */
		public Long deadline;
		public long grace;
		/** planned date from SP's due day / scheduled time, or null */
		public Long planned;
		public boolean explicit;
	}

	private static Long endOfDay(String day, Opts opts) {
		try { return Days.endOfDay(day, opts.rollover, opts.zone); } catch (Exception e) { return null; }
	}

	/**
	 * Only two things make a deadline: SP's own deadline field, or a planned date (due day / scheduled time) that the
	 * player confirmed in the Vowbook ("yes, that's its deadline"). A planned date alone is just a plan.
	 */
	public static Dates datesOf(SpData.Task t, Opts opts) {
		Dates d = new Dates();
		long grace = Math.max(0, opts.graceMin) * 60000L;
		Long plan = null;
		long planGrace = 0;
		if (t.dueTime != null && t.dueTime > 0) { plan = t.dueTime; planGrace = grace; }
		else if (t.dueDay != null) plan = endOfDay(t.dueDay, opts);
		if (t.deadlineTime != null && t.deadlineTime > 0) { d.deadline = t.deadlineTime; d.grace = grace; d.explicit = true; }
		else if (t.deadlineDay != null) { d.deadline = endOfDay(t.deadlineDay, opts); d.explicit = d.deadline != null; }
		if (!d.explicit && plan != null) {
			Ledger.TaskRec rec = opts.recs.get(t.id);
			// confirmed by the player, and only for dates after that moment (a date already past is never sprung on you)
			if (rec != null && "deadline".equals(rec.kind) && plan > rec.boundAt) { d.deadline = plan; d.grace = planGrace; }
		}
		if (plan != null && (d.explicit || d.deadline == null)) d.planned = plan;
		return d;
	}

	public static double habitTarget(SpData.Counter h) { return (h.target != null && h.target > 0) ? h.target : 1; }

	/** what a habit is: name, grade, target per day, and how often (name brackets first, then SP's own settings) */
	public static SHabit habitView(SpData.Counter c) {
		Grading.HabitSpec p = Grading.parseHabitTitle(c.title);
		SHabit h = new SHabit();
		h.id = c.id; h.title = p.clean; h.grade = p.grade; h.target = habitTarget(c); h.weekdays = c.weekdays;
		h.period = p.period; h.n = p.n; h.every = p.every; h.stopwatch = c.stopwatch;
		if (h.period == null && c.freqPeriod != null && c.freqN != null) { h.period = c.freqPeriod; h.n = c.freqN; }
		if (h.period != null) h.weekdays = null; // "3 times a week" means any days
		return h;
	}

	public static Snapshot build(SpData data, Opts opts, long now) {
		Snapshot s = new Snapshot();
		s.today = Days.dayKey(now, opts.rollover, opts.zone);
		s.yesterday = Days.addDays(s.today, -1);
		s.week = Days.weekKey(s.today);
		s.projectNames = data.projects;
		for (int i = 7; i >= 1; i--) s.pastDays.add(Days.addDays(s.today, -i));
		for (int i = 40; i >= 1; i--) s.historyDays.add(Days.addDays(s.today, -i));
		for (String d : s.pastDays) { s.dow.put(d, Days.dow(d)); s.prevOf.put(d, Days.addDays(d, -1)); }
		s.dow.put(s.today, Days.dow(s.today));

		for (SpData.Task t : data.tasks) {
			if (t.id == null || t.parent != null) continue;
			if (t.done && t.doneOn != null && t.doneOn < now - 14 * Days.DAY) continue;
			Dates dt = datesOf(t, opts);
			int grade = gradeOf(t, data, opts);
			Ledger.TaskRec rec = opts.recs.get(t.id);
			STask st = new STask();
			st.id = t.id; st.title = t.title; st.done = t.done; st.doneOn = t.doneOn;
			st.deadline = dt.deadline;
			st.grace = dt.deadline == null ? 0 : dt.grace;
			st.planned = dt.planned;
			st.explicit = dt.explicit;
			st.kind = rec == null ? null : rec.kind;
			st.note = "note".equals(st.kind);
			// minus 1 ms: a deadline at the end of a day (next day's rollover) belongs to that day, not the next
			st.deadlineDay = dt.deadline == null ? null : Days.dayKey(dt.deadline - 1, opts.rollover, opts.zone);
			st.grade = grade; st.est = t.est; st.spent = t.spent; st.prio = t.prio; st.project = t.project;
			// the difficulty is always the player's: no grade means the Vowbook asks
			st.needsGrade = grade == 0;
			s.tasks.add(st);
		}

		int sched = 0, kept = 0;
		for (SpData.Counter c : data.counters) {
			if (!c.enabled || c.id == null) continue;
			SHabit h = habitView(c);
			for (String d : s.historyDays) if (c.values.containsKey(d)) h.values.put(d, c.values.get(d));
			if (c.values.containsKey(s.today)) h.values.put(s.today, c.values.get(s.today));
			s.habits.add(h);
			// only daily habits count toward a Perfect day
			if (h.period == null && (h.weekdays == null || h.weekdays[s.dow.get(s.today)])) {
				sched++;
				if (c.values.getOrDefault(s.today, 0.0) >= h.target) kept++;
			}
		}
		s.perfectToday = sched > 0 && kept == sched;
		return s;
	}
}
