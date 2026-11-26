package net.veiled.test;

import net.minecraft.server.level.ServerPlayer;

import net.veiled.api.VowSource;
import net.veiled.core.Model;

import java.util.ArrayList;
import java.util.List;

/** A vow source for the automated test: one vow of each difficulty, kept or missed on command. */
public class FakeVows implements VowSource {
	/** vow id -> "open" | "done" | "missed" */
	public static final java.util.Map<String, String> STATE = new java.util.concurrent.ConcurrentHashMap<>();
	/** extra ordinary vows, like a long Super Productivity list */
	public static volatile int EXTRA = 0;
	public static final List<VowSource.Grant> GRANTS = new java.util.concurrent.CopyOnWriteArrayList<>();

	@Override public String id() { return "testvows"; }

	@Override public String label() { return "Test vows"; }

	@Override
	public List<Model.Vow> vows(ServerPlayer p) {
		List<Model.Vow> out = new ArrayList<>();
		String[] names = {"", "Water the plants", "Answer the letters", "Write the report", "Clean the cellar", "Finish the novel"};
		for (int g = 1; g <= 5; g++) {
			String id = "v" + g;
			if (!"open".equals(STATE.getOrDefault(id, "open"))) continue;
			Model.Vow v = new Model.Vow();
			v.id = id; v.source = id(); v.title = names[g]; v.group = "today"; v.grade = GRADED.getOrDefault(id, g);
			v.weight = g; v.reward = 10 * g; v.penalty = 6 * g;
			v.deadline = System.currentTimeMillis() + 6 * 3600_000L;
			out.add(v);
		}
		for (int i = 0; i < EXTRA; i++) {
			Model.Vow v = new Model.Vow();
			v.id = "x" + i; v.source = id(); v.title = "Ein ganz gewöhnliches Gelübde mit einem längeren Namen Nr. " + i; v.group = i % 3 == 0 ? "later" : "week";
			v.grade = 1 + i % 5; v.weight = v.grade; v.reward = 10 * v.grade; v.penalty = 6 * v.grade;
			v.deadline = System.currentTimeMillis() + (2 + i) * 86_400_000L;
			out.add(v);
		}
		return out;
	}

	@Override
	public Status status(ServerPlayer p, String vowId) {
		String s = STATE.getOrDefault(vowId, "open");
		int g = vowId.startsWith("x") ? 1 + Integer.parseInt(vowId.substring(1)) % 5 : Integer.parseInt(vowId.substring(1));
		return switch (s) {
			case "done" -> new Status("kept", 10 * g, 6 * g, System.currentTimeMillis());
			case "missed" -> new Status("missed", 10 * g, 6 * g, 0);
			default -> new Status("open", 10 * g, 6 * g, 0);
		};
	}

	/** in-game grades set from the rite screen */
	public static final java.util.Map<String, Integer> GRADED = new java.util.concurrent.ConcurrentHashMap<>();

	@Override public void setGrade(ServerPlayer p, String vowId, int grade) { GRADED.put(vowId, grade); }

	@Override public void grant(ServerPlayer p, Grant g) { GRANTS.add(g); }

	/** pop-ups go through Vowkeeper's own toast, like in the real game */
	@Override
	public boolean toast(ServerPlayer p, String text, int argb, String icon) {
		return new net.vowkeeper.VeiledBridge().toast(p, text, argb, icon);
	}
}
