package net.veiled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;

import net.veiled.core.Days;
import net.veiled.core.Model;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Vow Candles: one small candle per bound vow on a Vow Altar, visible to every player (never with its title).
 * Lit while open (the flame leans and smokes when the deadline is less than a day away), an unlit stub once
 * kept (until the closing words), a red, smoking stub when broken (cleared the next day).
 */
public final class Candles {
	private Candles() {}

	/** five places on the altar's top, centre first */
	static final double[][] SLOTS = {{0.5, 0.5}, {0.28, 0.28}, {0.72, 0.28}, {0.28, 0.72}, {0.72, 0.72}};
	/** the top of the Vow Altar (14/16 of a block) */
	static final double TOP = 14 / 16.0;

	static String altarKey(String dim, int x, int y, int z) { return dim + "|" + x + "|" + y + "|" + z; }

	static String color(int grade) {
		return switch (grade) {
			case 1 -> "minecraft:white_candle";
			case 2 -> "minecraft:yellow_candle";
			case 3 -> "minecraft:orange_candle";
			case 4 -> "minecraft:light_blue_candle";
			case 5 -> "minecraft:purple_candle";
			default -> "minecraft:candle";
		};
	}

	/** gives a new bind a candle on this altar, if there's room (5 per altar) */
	static Model.Candle place(String dim, BlockPos altar, String vowKey) {
		if (!Store.cfg.candles || altar == null) return null;
		Model.World w = Store.world();
		String k = altarKey(dim, altar.getX(), altar.getY(), altar.getZ());
		List<String> slots = w.altars.computeIfAbsent(k, x -> new ArrayList<>(java.util.Arrays.asList(null, null, null, null, null)));
		while (slots.size() < 5) slots.add(null);
		for (int i = 0; i < 5; i++) {
			if (slots.get(i) != null) continue;
			Model.Candle c = new Model.Candle();
			c.dim = dim; c.x = altar.getX(); c.y = altar.getY(); c.z = altar.getZ(); c.slot = i;
			c.key = "vc_" + Long.toString(System.currentTimeMillis(), 36) + ThreadLocalRandom.current().nextInt(100, 999) + "_" + vowKey.hashCode() % 1000;
			c.key = c.key.replace('-', 'm');
			slots.set(i, c.key);
			Store.worldDirty();
			return c;
		}
		return null;
	}

	static void free(Model.Candle c) {
		List<String> slots = Store.world().altars.get(altarKey(c.dim, c.x, c.y, c.z));
		if (slots == null) return;
		for (int i = 0; i < slots.size(); i++) if (c.key.equals(slots.get(i))) slots.set(i, null);
		if (slots.stream().allMatch(java.util.Objects::isNull)) Store.world().altars.remove(altarKey(c.dim, c.x, c.y, c.z));
		Store.worldDirty();
	}

	/** what the candle of this bind should look like now */
	static String wanted(Model.Bind b, long now) {
		if (b.candle == null) return "";
		return switch (b.state) {
			case "open" -> "lit";
			case "kept", "redeemed" -> b.closed ? "" : "stub";
			case "missed" -> now - b.settledAt < Days.DAY ? "broken" : "";
			default -> "";
		};
	}

	static double[] pos(Model.Candle c) {
		double[] s = SLOTS[Math.max(0, Math.min(4, c.slot))];
		return new double[]{c.x + s[0], c.y + TOP, c.z + s[1]};
	}

	/**
	 * Brings the world in line with a bind. Returns true when the bind's candle record changed.
	 * Only acts when the altar's chunk is loaded; otherwise it tries again later.
	 */
	static boolean sync(MinecraftServer server, Model.Bind b, long now) {
		Model.Candle c = b.candle;
		if (c == null) return false;
		ServerLevel level = Compat.levelById(server, c.dim);
		if (level == null) return false;
		BlockPos altar = new BlockPos(c.x, c.y, c.z);
		if (!Compat.loaded(level, altar)) return false;
		String want = wanted(b, now);
		// the altar was broken: the candle goes out with it (the binding stays)
		if (!want.isEmpty() && !Content.isAltarBlock(level.getBlockState(altar))) want = "";
		if (want.equals(c.shown)) return false;
		double[] p = pos(c);
		Compat.killTag(level, c.key);
		switch (want) {
			case "lit" -> Compat.summonCandle(level, p[0], p[1], p[2], color(b.grade), true, c.key);
			case "stub" -> {
				Compat.summonCandle(level, p[0], p[1], p[2], color(b.grade), false, c.key);
				if ("lit".equals(c.shown)) {
					Compat.particles(level, ParticleTypes.SMOKE, p[0], p[1] + 0.45, p[2], 12, 0.04, 0.02);
					Compat.sound(level, p[0], p[1], p[2], SoundEvents.CANDLE_EXTINGUISH, 1f, 1f);
				}
			}
			case "broken" -> {
				Compat.summonCandle(level, p[0], p[1], p[2], "minecraft:red_candle", false, c.key);
				Compat.particles(level, ParticleTypes.LARGE_SMOKE, p[0], p[1] + 0.4, p[2], 6, 0.05, 0.01);
				Compat.sound(level, p[0], p[1], p[2], SoundEvents.FIRE_EXTINGUISH, 0.6f, 0.7f);
			}
			default -> {
				if ("stub".equals(c.shown)) Compat.particles(level, ParticleTypes.WHITE_ASH, p[0], p[1] + 0.2, p[2], 8, 0.05, 0.01);
			}
		}
		c.shown = want;
		if (want.isEmpty() && !"open".equals(b.state)) { free(c); b.candle = null; }
		return true;
	}

	/** flames and smoke, every couple of seconds, for candles someone can see */
	static void flames(MinecraftServer server, Model.Bind b, long now) {
		Model.Candle c = b.candle;
		if (c == null || c.shown.isEmpty()) return;
		ServerLevel level = Compat.levelById(server, c.dim);
		if (level == null) return;
		double[] p = pos(c);
		if (!Compat.loaded(level, new BlockPos(c.x, c.y, c.z)) || !Compat.anyPlayerNear(level, p[0], p[1], p[2], 24)) return;
		double fy = p[1] + 0.42;
		switch (c.shown) {
			case "lit" -> {
				var flame = b.grade == 4 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SMALL_FLAME;
				Compat.particles(level, flame, p[0], fy, p[2], 1, 0.005, 0.0);
				if (b.grade >= 5) Compat.particles(level, ParticleTypes.WITCH, p[0], fy + 0.05, p[2], 1, 0.02, 0.0);
				boolean close = b.deadline != null && b.deadline - now < Days.DAY;
				if (close) {
					Compat.particles(level, ParticleTypes.SMOKE, p[0] + 0.03, fy + 0.1, p[2], 2, 0.02, 0.01);
					Compat.particles(level, ParticleTypes.DRIPPING_HONEY, p[0] + 0.06, p[1] + 0.2, p[2] + 0.04, 1, 0.0, 0.0);
				}
			}
			case "broken" -> Compat.particles(level, ParticleTypes.SMOKE, p[0], fy - 0.1, p[2], 1, 0.02, 0.005);
			default -> { }
		}
	}

	/** removes a bind's candle at once (vow deleted, closing words spoken) */
	static void remove(MinecraftServer server, Model.Bind b) {
		if (b.candle == null) return;
		ServerLevel level = Compat.levelById(server, b.candle.dim);
		if (level != null && Compat.loaded(level, new BlockPos(b.candle.x, b.candle.y, b.candle.z))) {
			double[] p = pos(b.candle);
			Compat.killTag(level, b.candle.key);
			Compat.particles(level, ParticleTypes.WHITE_ASH, p[0], p[1] + 0.2, p[2], 10, 0.05, 0.01);
			free(b.candle);
			b.candle = null;
		} else {
			b.closed = true; // sync() will take it away when the chunk loads
		}
	}
}
