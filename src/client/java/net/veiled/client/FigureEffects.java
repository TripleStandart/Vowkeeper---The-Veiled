package net.veiled.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import net.veiled.Pilgrim;
import net.veiled.Store;
import net.veiled.Vesper;

/**
 * The Pilgrim's two soul lanterns and dripping robe, and Vesper's crown of seven flames, drawn by the client every
 * tick so they move smoothly (the server only sends the bursts when they arrive and leave).
 */
final class FigureEffects {
	private FigureEffects() {}

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(FigureEffects::tick);
	}

	private static void tick(Minecraft mc) {
		Level level = mc.level;
		if (level == null || mc.player == null || mc.isPaused()) return;
		if (!Store.cfg.particles) return;
		long t = level.getGameTime();
		RandomSource r = level.getRandom();
		var box = mc.player.getBoundingBox().inflate(48);
		for (Pilgrim pg : level.getEntitiesOfClass(Pilgrim.class, box)) pilgrim(level, pg, t, r);
		for (Vesper v : level.getEntitiesOfClass(Vesper.class, box)) vesper(level, v, t, r);
	}

	/** two soul-fire lanterns circling his hood, rain dripping from his robe, ash at his feet */
	private static void pilgrim(Level level, Entity e, long t, RandomSource r) {
		double a0 = t * 0.06;
		for (int i = 0; i < 2; i++) {
			double a = a0 + i * Math.PI;
			double x = e.getX() + Math.cos(a) * 0.9, z = e.getZ() + Math.sin(a) * 0.9;
			double y = e.getY() + 1.85 + 0.12 * Math.sin(t * 0.08 + i * 2);
			level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 0, 0.002, 0);
		}
		if (t % 3 == 0) {
			double a = r.nextDouble() * Math.PI * 2, d = 0.15 + r.nextDouble() * 0.2;
			level.addParticle(ParticleTypes.FALLING_WATER, e.getX() + Math.cos(a) * d, e.getY() + 0.9 + r.nextDouble() * 0.8, e.getZ() + Math.sin(a) * d, 0, 0, 0);
		}
		if (r.nextFloat() < 0.15f)
			level.addParticle(ParticleTypes.WHITE_ASH, e.getX() + (r.nextDouble() - 0.5) * 0.6, e.getY() + 0.1, e.getZ() + (r.nextDouble() - 0.5) * 0.6, 0, 0.01, 0);
	}

	/** seven small flames turning slowly over her veil, a violet shimmer, a drop of wax now and then */
	private static void vesper(Level level, Entity e, long t, RandomSource r) {
		if (t % 2 == 0) {
			double a0 = t * 0.02;
			for (int i = 0; i < 7; i++) {
				double a = a0 + i * (Math.PI * 2 / 7);
				level.addParticle(ParticleTypes.SMALL_FLAME, e.getX() + Math.cos(a) * 0.3, e.getY() + 2.12, e.getZ() + Math.sin(a) * 0.3, 0, 0.001, 0);
			}
		}
		if (r.nextFloat() < 0.12f)
			level.addParticle(ParticleTypes.WITCH, e.getX() + (r.nextDouble() - 0.5) * 0.5, e.getY() + 2.2, e.getZ() + (r.nextDouble() - 0.5) * 0.5, 0, 0, 0);
		if (r.nextFloat() < 0.04f)
			level.addParticle(ParticleTypes.DRIPPING_HONEY, e.getX() + (r.nextDouble() - 0.5) * 0.4, e.getY() + 1.7, e.getZ() + (r.nextDouble() - 0.5) * 0.4, 0, 0, 0);
	}
}
