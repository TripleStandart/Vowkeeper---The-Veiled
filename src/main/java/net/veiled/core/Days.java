package net.veiled.core;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;

/** Real-life days with a rollover hour (a day ends at 04:00 by default, so a late night still counts as "today"). */
public final class Days {
	private Days() {}

	public static final long MIN = 60_000L, HOUR = 60 * MIN, DAY = 24 * HOUR;

	/** "2026-11-13" */
	public static String dayKey(long ms, int rolloverHour, ZoneId zone) {
		ZonedDateTime t = Instant.ofEpochMilli(ms).atZone(zone).minusHours(rolloverHour);
		return t.toLocalDate().toString();
	}

	/** the moment the given day ends (the next rollover) */
	public static long endOfDay(String day, int rolloverHour, ZoneId zone) {
		return LocalDate.parse(day).plusDays(1).atStartOfDay(zone).plusHours(rolloverHour).toInstant().toEpochMilli();
	}

	public static String addDays(String day, int n) { return LocalDate.parse(day).plusDays(n).toString(); }

	/** whole days from a to b (b later = positive); a null a counts as "long ago" */
	public static int between(String a, String b) {
		if (a == null || b == null) return 999;
		return (int) ChronoUnit.DAYS.between(LocalDate.parse(a), LocalDate.parse(b));
	}

	/** Monday-based week, "2026-W46" */
	public static String weekKey(String day) {
		LocalDate d = LocalDate.parse(day);
		return d.get(IsoFields.WEEK_BASED_YEAR) + "-W" + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
	}

	/** "2 h 05 min", "3 d 4 h", "now" */
	public static String span(long ms) {
		if (ms <= 0) return L.t("now");
		long m = ms / MIN;
		if (m < 60) return L.f("%s min", Math.max(1, m));
		long h = m / 60;
		if (h < 48) return L.f("%s h %s min", h, String.format("%02d", m % 60));
		return L.f("%s d %s h", h / 24, h % 24);
	}
}
