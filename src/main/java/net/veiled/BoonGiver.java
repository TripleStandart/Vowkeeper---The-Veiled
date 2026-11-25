package net.veiled;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import net.veiled.api.VowSource;
import net.veiled.core.Boons;
import net.veiled.core.Days;
import net.veiled.core.L;
import net.veiled.core.Model;
import net.veiled.core.Story;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Hands out a kindled candle's boon (vow kept) or toll (vow missed), by the vow's difficulty and the candle's level,
 * and returns the lines for the reveal. Tolls never hurt: only the effects Boons allows, experience points, and
 * Vesper staying away.
 */
public final class BoonGiver {
	private BoonGiver() {}

	/** what was given: chips for the reveal, a cache to roll (or null), and whether Vesper comes */
	public static final class Given {
		public final List<String> chips = new ArrayList<>();
		public String cache;
		public int vesperLevel;
		public String name, flavour;

		/** "Forge Ember: Haste I 6 min, Fire Resistance 3 min, 3 Emerald" */
		public String line() {
			List<String> parts = new ArrayList<>(chips);
			String s = name + (parts.isEmpty() ? "" : ": " + String.join(", ", parts));
			return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
		}
	}

	/** a kept vow: the boon of its difficulty; scale 1 on the Altar, 0.5 elsewhere */
	public static Given boon(ServerPlayer p, int grade, int level, double scale, String title) {
		Boons.Rite rite = Boons.get().boons.get(Boons.gradeKey(grade));
		Given g = new Given();
		if (rite == null) return g;
		g.name = rite.name();
		g.flavour = rite.flavour();
		ThreadLocalRandom rnd = ThreadLocalRandom.current();
		var outcomes = Boons.resolve(rite, level, scale, false, rnd::nextDouble);
		Model.PlayerRites pr = Store.rites(p.getUUID());
		for (Boons.Outcome o : outcomes) {
			try {
				switch (o.type()) {
					case "effect" -> Wonders.effect(o.id()).ifPresent(h -> {
						p.addEffect(new MobEffectInstance(h, o.ticks(), o.amplifier(), false, true, true));
						g.chips.add(Wonders.effectName(o.id(), o.amplifier()) + " " + Wonders.time(o.ticks()));
					});
					case "xp" -> { p.giveExperiencePoints(o.amount()); g.chips.add("+" + o.amount() + " XP"); }
					case "item" -> {
						ItemStack st = Compat.stack(o.id(), 1);
						if (!st.isEmpty()) { Compat.give(p, o.id(), o.amount()); g.chips.add(o.amount() + " " + st.getHoverName().getString()); }
					}
					case "book" -> {
						for (int i = 0; i < o.amount(); i++) {
							int cap = o.bookLevel() != null && o.bookLevel().startsWith("level:") ? Integer.parseInt(o.bookLevel().substring(6)) : 0;
							ItemStack book = Wonders.book(Compat.level(p), p.getRandom(), cap);
							if (book.isEmpty()) continue;
							String what = describeBook(book);
							giveStack(p, book);
							g.chips.add(what);
						}
					}
					case "cache" -> g.cache = o.id();
					case "vesper" -> {
						String today = Server.today();
						if (pr.shunUntil > System.currentTimeMillis()) g.chips.add(L.t("Vesper still shuns you"));
						else if (net.veiled.core.VesperDeals.get().oncePerDay && today.equals(pr.vesperDay)) g.chips.add(L.t("Vesper came already today"));
						else {
							g.vesperLevel = o.amount();
							g.chips.add(L.t("Vesper is coming"));
							if (!"test".equals(title)) {
								pr.vesperDay = today;
								pr.vesperVisits++;
								pr.vesperOwed = o.amount();
								pr.vesperOwedUntil = System.currentTimeMillis() + 30 * Days.MIN;
								pr.vesperOwedFor = title;
								Store.dirty(p.getUUID());
							}
						}
					}
					default -> { }
				}
			} catch (Exception e) {
				Veiled.LOG.warn("A boon part failed: {}", o, e);
			}
		}
		ServerLevel level0 = Compat.level(p);
		Compat.particles(level0, ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1.0, p.getZ(), 12, 0.5, 0.05);
		Compat.particles(level0, ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.4, p.getZ(), 30, 0.6, 0.6);
		return g;
	}

	/** a missed vow: the toll of its difficulty; scale 1 on the Altar, 2 when the candle was lost */
	public static Given toll(ServerPlayer p, int grade, int level, double scale) {
		Boons.Rite rite = Boons.get().tolls.get(Boons.gradeKey(grade));
		Given g = new Given();
		if (rite == null) return g;
		g.name = rite.name();
		g.flavour = rite.flavour();
		var outcomes = Boons.resolve(rite, level, scale, true, () -> 0.0);
		Model.PlayerRites pr = Store.rites(p.getUUID());
		for (Boons.Outcome o : outcomes) {
			try {
				switch (o.type()) {
					case "effect" -> Wonders.effect(o.id()).ifPresent(h -> {
						p.addEffect(new MobEffectInstance(h, o.ticks(), o.amplifier(), false, true, true));
						g.chips.add(Wonders.effectName(o.id(), o.amplifier()) + " " + Wonders.time(o.ticks()));
					});
					case "xpdrain" -> {
						int take = Math.min(o.amount(), Math.max(0, p.totalExperience));
						if (take > 0) { p.giveExperiencePoints(-take); g.chips.add("-" + take + " XP"); }
					}
					case "shun" -> {
						pr.shunUntil = Math.max(pr.shunUntil, System.currentTimeMillis() + o.amount() * Days.DAY);
						Store.dirty(p.getUUID());
						g.chips.add(o.amount() == 1 ? Story.line("vesperShunsDay", "Vesper turns her veil away from you for a day.")
							: String.format(Story.line("vesperShuns", "Vesper turns her veil away from you for %s days."), o.amount()));
					}
					default -> { }
				}
			} catch (Exception e) {
				Veiled.LOG.warn("A toll part failed: {}", o, e);
			}
		}
		Compat.sound(Compat.level(p), p.getX(), p.getY(), p.getZ(), SoundEvents.CANDLE_EXTINGUISH, 1f, 0.6f);
		return g;
	}

	static String describeBook(ItemStack book) {
		try {
			var stored = book.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
			if (stored != null) for (var e : stored.entrySet()) {
				String n = net.minecraft.world.item.enchantment.Enchantment.getFullname(e.getKey(), e.getIntValue()).getString();
				return L.f("Book: %s", n);
			}
		} catch (Exception ignored) { }
		return book.getHoverName().getString();
	}

	static void giveStack(ServerPlayer p, ItemStack st) {
		p.getInventory().add(st);
		if (!st.isEmpty()) Block.popResource(Compat.level(p), p.blockPosition(), st);
	}

	/** for the test command: what a boon or toll would do, without the vow */
	public static void test(ServerPlayer p, int grade, int level, String how) {
		boolean kept = !how.startsWith("miss") && !how.equals("lost");
		Given g = kept ? boon(p, grade, level, how.equals("elsewhere") ? 0.5 : 1.0, "test")
			: toll(p, grade, level, how.equals("lost") ? 2.0 : 1.0);
		Compat.message(p, g.line(), kept ? 0x8FD27A : 0xEF7A68);
		if (g.flavour != null) Compat.message(p, g.flavour, 0xB3A787);
		VowSource src = Sources.ledger();
		if (kept && g.cache != null && src != null) {
			VowSource.Grant gr = new VowSource.Grant();
			gr.headline = L.t("A TEST BOON"); gr.title = g.name; gr.cache = g.cache; gr.chips = g.chips; gr.grade = grade;
			src.grant(p, gr);
		}
		if (g.vesperLevel > 0) Vesper.summon(p, g.vesperLevel, "test", true);
	}
}
