package net.veiled;

import com.google.gson.Gson;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.veiled.core.Kindle;
import net.veiled.core.L;
import net.veiled.core.Rites;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A high-ranking Votary mends Vow Candles at his altar: right-click the altar holding a blank candle, offer emeralds,
 * and he may lift a bad name-bond, and from 20 emeralds strengthen it (Kindle.mendChances). Shown as a plain screen,
 * or as a short cinematic scene (client settings: auto / on / off).
 */
public final class Mending {
	private Mending() {}

	static final Gson GSON = new Gson();

	/** what the screen shows (server -> client) */
	public static class Info {
		public String phase = "open"; // open | result
		public int level, bond, renames, emeralds, rank, minRank;
		public String candleName, votaryName;
		public double ax, ay, az, vx, vy, vz;
		public int votaryId;
		// result
		public int offered, newBond;
		public boolean repaired, improved;
	}

	/** who is mending where: player -> {altar, votary uuid} */
	static final Map<UUID, Object[]> OPEN = new HashMap<>();

	/** the Votary who works at this altar and is near, with his rank; null if none */
	static Villager votaryAt(ServerLevel level, BlockPos altar) {
		Villager best = null;
		for (Villager v : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(altar).inflate(16))) {
			if (!Compat.isVotary(v)) continue;
			var job = v.getBrain().getMemory(MemoryModuleType.JOB_SITE);
			if (job.isEmpty() || !job.get().pos().equals(altar)) continue;
			if (best == null || rank(v) > rank(best)) best = v;
		}
		if (best != null) return best;
		// no Votary has claimed this altar yet: a nearby Votary without a workplace takes it now
		for (Villager v : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(altar).inflate(8))) {
			if (!Compat.isVotary(v) || v.getBrain().getMemory(MemoryModuleType.JOB_SITE).isPresent()) continue;
			if (best == null || rank(v) > rank(best)) best = v;
		}
		if (best != null) bind(level, best, altar);
		return best;
	}

	/** makes the Votary work at this altar */
	public static void bind(ServerLevel level, Villager v, BlockPos altar) {
		v.getBrain().setMemory(MemoryModuleType.JOB_SITE, net.minecraft.core.GlobalPos.of(level.dimension(), altar));
	}

	/** the nearest Vow Altar within r blocks, or null */
	public static BlockPos altarNear(ServerLevel level, BlockPos at, int r) {
		BlockPos best = null;
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-r, -3, -r), at.offset(r, 3, r)))
			if (Content.isAltarBlock(level.getBlockState(q)) && (best == null || q.distSqr(at) < best.distSqr(at))) best = q.immutable();
		return best;
	}

	static int rank(Villager v) { return Rites.level(Server.votary(v.getStringUUID()).devotion); }

	/** a blank candle was used on a Vow Altar */
	public static void start(ServerPlayer p, BlockPos altar) {
		L.use(Compat.lang(p));
		try {
			ServerLevel level = Compat.level(p);
			Villager v = votaryAt(level, altar);
			if (v == null || rank(v) < Store.cfg.mendMinRank) {
				Compat.actionBar(p, L.f("To mend a candle, a Votary of rank %s or higher who works at this Altar must be near.", Rites.title(Store.cfg.mendMinRank)), 0xC58CFF);
				return;
			}
			ItemStack st = p.getMainHandItem();
			CandleData d = CandleLedger.data(st);
			Info in = new Info();
			in.level = d.level(); in.bond = d.bond(); in.renames = d.renames();
			in.emeralds = count(p); in.rank = rank(v); in.minRank = Store.cfg.mendMinRank;
			in.candleName = st.getHoverName().getString();
			in.votaryName = v.getDisplayName().getString();
			in.ax = altar.getX() + 0.5; in.ay = altar.getY() + 1.1; in.az = altar.getZ() + 0.5;
			in.vx = v.getX(); in.vy = v.getEyeY(); in.vz = v.getZ(); in.votaryId = v.getId();
			OPEN.put(p.getUUID(), new Object[]{altar, v.getUUID()});
			v.getNavigation().stop();
			v.getLookControl().setLookAt(p);
			ServerPlayNetworking.send(p, new Net.Mend(GSON.toJson(in)));
		} finally { L.clear(); }
	}

	/** the player offered this many emeralds */
	public static void offer(ServerPlayer p, int emeralds) {
		Object[] o = OPEN.remove(p.getUUID());
		if (o == null) return;
		L.use(Compat.lang(p));
		try {
			ServerLevel level = Compat.level(p);
			BlockPos altar = (BlockPos) o[0];
			Villager v = votaryAt(level, altar);
			ItemStack st = p.getMainHandItem();
			if (v == null || !CandleLedger.isCandle(st) || CandleLedger.data(st).kindled() || p.distanceToSqr(altar.getX() + 0.5, altar.getY() + 0.5, altar.getZ() + 0.5) > 10 * 10) {
				Compat.actionBar(p, "The mending was broken off.", 0xEF7A68);
				return;
			}
			CandleData d = CandleLedger.data(st);
			int em = Math.max(0, Math.min(64, Math.min(emeralds, count(p))));
			int[] c = Kindle.mendChances(rank(v), em, d.level(), d.bond());
			if (c[0] == 0 && c[1] == 0) { Compat.actionBar(p, "There's nothing he can mend for that offering.", 0xC58CFF); return; }
			take(p, em);
			int[] r = Kindle.mend(rank(v), em, d.level(), d.bond(), ThreadLocalRandom.current().nextDouble(), ThreadLocalRandom.current().nextDouble());
			ItemStack out = st.copy();
			if (st.getCount() > 1) {
				// only one candle of a stack is mended
				st.shrink(1);
				out.setCount(1);
				CandleLedger.write(out, d.withBond(d.renames(), r[0], d.named()));
				if (!p.getInventory().add(out)) net.minecraft.world.level.block.Block.popResource(level, p.blockPosition(), out);
			} else {
				CandleLedger.write(out, d.withBond(d.renames(), r[0], d.named()));
				p.setItemInHand(InteractionHand.MAIN_HAND, out);
			}
			// the scene in the world: runes rise from the altar, the Votary answers
			Compat.particles(level, ParticleTypes.ENCHANT, altar.getX() + 0.5, altar.getY() + 1.6, altar.getZ() + 0.5, 60, 0.5, 0.6);
			Compat.particles(level, r[1] == 1 || r[2] == 1 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.SMOKE, v.getX(), v.getEyeY() + 0.3, v.getZ(), 10, 0.3, 0.02);
			Compat.sound(level, altar.getX() + 0.5, altar.getY() + 1, altar.getZ() + 0.5, r[1] == 1 || r[2] == 1 ? SoundEvents.AMETHYST_BLOCK_RESONATE : SoundEvents.VILLAGER_NO, 1f, 1f);
			if (r[1] == 1 || r[2] == 1) Server.addDevotion(p, v.getStringUUID(), 1);
			Info in = new Info();
			in.phase = "result"; in.offered = em; in.newBond = r[0]; in.repaired = r[1] == 1; in.improved = r[2] == 1;
			in.level = d.level(); in.bond = d.bond(); in.rank = rank(v); in.votaryName = v.getDisplayName().getString();
			in.ax = altar.getX() + 0.5; in.ay = altar.getY() + 1.1; in.az = altar.getZ() + 0.5; in.votaryId = v.getId();
			in.vx = v.getX(); in.vy = v.getEyeY(); in.vz = v.getZ();
			ServerPlayNetworking.send(p, new Net.Mend(GSON.toJson(in)));
		} finally { L.clear(); }
	}

	static int count(ServerPlayer p) {
		int n = 0;
		var inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.EMERALD)) n += inv.getItem(i).getCount();
		return n;
	}

	static void take(ServerPlayer p, int n) {
		var inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
			ItemStack s = inv.getItem(i);
			if (!s.is(Items.EMERALD)) continue;
			int t = Math.min(n, s.getCount());
			s.shrink(t);
			n -= t;
		}
	}
}
