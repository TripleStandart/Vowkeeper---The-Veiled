package net.veiled;

import com.google.common.collect.ImmutableSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

import net.veiled.core.L;

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Every server-side Minecraft call that is likely to change between versions lives here (written for 26.3 +
 * Fabric API 0.165, not yet compiled). After a Minecraft update, build errors should point at this file,
 * Content.java, Pilgrim.java and the client's Gfx.java / PilgrimRenderer.java.
 */
public final class Compat {
	private Compat() {}

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(Veiled.MOD_ID, path); }

	public static Path worldDir(MinecraftServer server) { return server.getWorldPath(LevelResource.ROOT); }

	// ------------------------------------------------------------------ items

	public static Item item(String id) {
		Identifier key = Identifier.tryParse(id);
		if (key == null) return Items.AIR;
		return BuiltInRegistries.ITEM.getValue(key);
	}

	public static String itemId(ItemStack st) { return BuiltInRegistries.ITEM.getKey(st.getItem()).toString(); }

	public static Block block(String id) {
		Identifier key = Identifier.tryParse(id);
		if (key == null || !BuiltInRegistries.BLOCK.containsKey(key)) return null;
		return BuiltInRegistries.BLOCK.getValue(key);
	}

	public static final int MAIN_SLOTS = 36;

	/** how many of an item the main inventory holds (not armor, not the offhand) */
	public static int count(ServerPlayer p, String id) {
		Item it = item(id);
		if (it == Items.AIR) return 0;
		int n = 0;
		var inv = p.getInventory();
		for (int i = 0; i < MAIN_SLOTS; i++) {
			ItemStack st = inv.getItem(i);
			if (!st.isEmpty() && st.is(it) && !kindledCandle(st)) n += st.getCount();
		}
		return n;
	}

	/** takes n of an item from the main inventory; false (and takes nothing) if there aren't enough */
	public static boolean take(ServerPlayer p, String id, int n) {
		if (n <= 0) return true;
		if (count(p, id) < n) return false;
		Item it = item(id);
		var inv = p.getInventory();
		int left = n;
		// Vow Candles: the lowest level is spent first, so a grown candle isn't burned by accident
		int passes = CandleLedger.isCandle(new ItemStack(it)) ? 5 : 1;
		for (int pass = 1; pass <= passes && left > 0; pass++) {
			for (int i = 0; i < MAIN_SLOTS && left > 0; i++) {
				ItemStack st = inv.getItem(i);
				if (st.isEmpty() || !st.is(it) || kindledCandle(st)) continue;
				if (passes > 1 && CandleLedger.data(st).level() != pass) continue;
				int k = Math.min(left, st.getCount());
				st.shrink(k);
				inv.setItem(i, st);
				left -= k;
			}
		}
		inv.setChanged();
		return true;
	}

	/** a Vow Candle that carries (or carried) a vow: never taken as a cost */
	static boolean kindledCandle(ItemStack st) { return CandleLedger.isCandle(st) && CandleLedger.data(st).kindled(); }

	public static ItemStack stack(String id, int n) {
		Item it = item(id);
		return it == Items.AIR ? ItemStack.EMPTY : new ItemStack(it, Math.max(1, n));
	}

	/** gives items; whatever doesn't fit drops at the player's feet */
	public static void give(ServerPlayer p, String id, int n) {
		Item it = item(id);
		if (it == Items.AIR || n <= 0) return;
		int max = Math.max(1, new ItemStack(it).getMaxStackSize());
		while (n > 0) {
			int k = Math.min(n, max);
			ItemStack st = new ItemStack(it, k);
			p.getInventory().add(st);
			if (!st.isEmpty()) Block.popResource(level(p), p.blockPosition(), st);
			n -= k;
		}
	}

	/** "minecraft:iron_ingot 3" */
	public static String[] split(String s) {
		String[] a = s.split(" ");
		return new String[]{a[0], a.length > 1 ? a[1] : "1"};
	}

	public static void give(ServerPlayer p, List<String> items, int factor) {
		for (String s : items) {
			String[] a = split(s);
			give(p, a[0], Integer.parseInt(a[1]) * Math.max(1, factor));
		}
	}

	public static List<ItemStack> stacks(List<String> items) {
		List<ItemStack> out = new ArrayList<>();
		for (String s : items) {
			String[] a = split(s);
			ItemStack st = stack(a[0], Integer.parseInt(a[1]));
			if (!st.isEmpty()) out.add(st);
		}
		return out;
	}

	// ------------------------------------------------------------------ levels, entities

	public static ServerLevel level(ServerPlayer p) { return (ServerLevel) p.level(); }

	public static String dimId(ServerLevel level) { return level.dimension().identifier().toString(); }

	public static ServerLevel levelById(MinecraftServer server, String dim) {
		for (ServerLevel l : server.getAllLevels()) if (dimId(l).equals(dim)) return l;
		return null;
	}

	/**
	 * In-game time in ticks for counting the Pilgrim's stay: the overworld's time of day (which jumps forward when
	 * everyone sleeps), never less than the plain tick counter (so /time set backwards can't keep him longer).
	 */
	public static long worldTicks(MinecraftServer server) {
		ServerLevel o = server.overworld();
		long game = o.getGameTime();
		// 26.x moved the time of day into world clocks; look it up by name so a renamed method can't break the build
		if (DAY_TIME == null) {
			DAY_TIME = java.util.Optional.empty();
			for (String name : new String[]{"getDayTime", "getOverworldClockTime", "dayTime"}) {
				try {
					java.lang.reflect.Method m = o.getClass().getMethod(name);
					if (m.getReturnType() == long.class) { DAY_TIME = java.util.Optional.of(m); break; }
				} catch (Throwable ignored) { }
			}
		}
		if (DAY_TIME.isPresent()) {
			try { return Math.max(game, (long) DAY_TIME.get().invoke(o)); } catch (Throwable ignored) { }
		}
		return game;
	}

	private static java.util.Optional<java.lang.reflect.Method> DAY_TIME;

	/** the language the player's Minecraft is set to ("de_de", "en_us", ...) */
	public static String lang(ServerPlayer p) {
		try { return p.clientInformation().language(); }
		catch (Throwable t) { return L.clientLang; }
	}

	public static boolean isOverworld(ServerPlayer p) { return level(p) == p.level().getServer().overworld(); }

	public static Entity findEntity(MinecraftServer server, String uuid) {
		if (uuid == null) return null;
		UUID u;
		try { u = UUID.fromString(uuid); } catch (Exception e) { return null; }
		for (ServerLevel l : server.getAllLevels()) {
			Entity e = l.getEntity(u);
			if (e != null) return e;
		}
		return null;
	}

	public static boolean loaded(ServerLevel level, BlockPos pos) { return level.isLoaded(pos); }

	public static boolean anyPlayerNear(ServerLevel level, double x, double y, double z, double r) {
		for (ServerPlayer p : level.players()) if (p.distanceToSqr(x, y, z) < r * r) return true;
		return false;
	}

	public static void particles(ServerLevel level, ParticleOptions type, double x, double y, double z, int count, double spread, double speed) {
		level.sendParticles(type, x, y, z, count, spread, spread, spread, speed);
	}

	public static void sound(ServerLevel level, double x, double y, double z, SoundEvent s, float vol, float pitch) {
		level.playSound(null, x, y, z, s, SoundSource.NEUTRAL, vol, pitch);
	}

	public static void message(ServerPlayer p, String text, int rgb) {
		p.sendSystemMessage(Component.literal(L.t("[The Veiled] ")).withColor(0xB48CFF).append(Component.literal(L.t(text)).withColor(rgb)));
	}

	/** a short line above the hotbar */
	public static void actionBar(ServerPlayer p, String text, int rgb) {
		p.sendSystemMessage(Component.literal(L.t(text)).withColor(rgb), true);
	}

	// ------------------------------------------------------------------ villagers

	public static boolean isVotary(Entity e) {
		return e instanceof Villager v && v.getVillagerData().profession().is(Content.VOTARY_KEY);
	}

	public static int villagerLevel(Villager v) { return v.getVillagerData().level(); }

	public static void setVillagerLevel(Villager v, int level) {
		if (v.getVillagerData().level() != level) v.setVillagerData(v.getVillagerData().withLevel(level));
	}

	/** the Altar a Votary works at (same level), if he has one */
	public static Optional<BlockPos> jobSite(Villager v) {
		try {
			Optional<GlobalPos> g = v.getBrain().getMemory(MemoryModuleType.JOB_SITE);
			if (g.isPresent() && g.get().dimension() == v.level().dimension()) return Optional.of(g.get().pos());
		} catch (Throwable ignored) { }
		return Optional.empty();
	}

	public static List<Villager> votariesNear(ServerLevel level, double x, double y, double z, double r) {
		return level.getEntitiesOfClass(Villager.class, new AABB(x - r, y - r, z - r, x + r, y + r, z + r), Compat::isVotary);
	}

	/**
	 * Makes the Votary profession. VillagerProfession is a record whose parts change between versions (26.1 made
	 * trades data-driven), so its parts are filled by type: name, the two job-site checks, two empty sets,
	 * the work sound, and an empty value for anything else.
	 */
	public static VillagerProfession makeProfession(Component name, Predicate<Holder<PoiType>> site, SoundEvent workSound) {
		try {
			RecordComponent[] parts = VillagerProfession.class.getRecordComponents();
			Class<?>[] types = new Class<?>[parts.length];
			Object[] args = new Object[parts.length];
			int predicates = 0;
			for (int i = 0; i < parts.length; i++) {
				Class<?> t = parts[i].getType();
				types[i] = t;
				if (t == Component.class) args[i] = name;
				else if (t == Predicate.class) { args[i] = site; predicates++; }
				else if (t == ImmutableSet.class) args[i] = ImmutableSet.of();
				else if (t == SoundEvent.class) args[i] = workSound;
				else if (t == Optional.class) args[i] = Optional.empty();
				else if (Map.class.isAssignableFrom(t)) args[i] = emptyMap(t);
				else if (List.class.isAssignableFrom(t)) args[i] = List.of();
				else if (t == boolean.class) args[i] = false;
				else if (t == int.class) args[i] = 0;
				else args[i] = null;
			}
			if (predicates < 2) Veiled.LOG.warn("VillagerProfession has {} job-site checks; expected 2", predicates);
			Constructor<VillagerProfession> c = VillagerProfession.class.getDeclaredConstructor(types);
			c.setAccessible(true);
			return c.newInstance(args);
		} catch (Exception e) {
			throw new RuntimeException("Couldn't make the Votary profession (VillagerProfession changed?)", e);
		}
	}

	private static Object emptyMap(Class<?> t) {
		if (t.isInterface() && t.isAssignableFrom(Map.class)) return Map.of();
		try {
			// fastutil maps (e.g. Int2ObjectMap) have an open-hash implementation next to them
			String impl = t.getName().replace("Map", "OpenHashMap");
			return Class.forName(impl).getDeclaredConstructor().newInstance();
		} catch (Exception e) {
			return Map.of();
		}
	}

	// ------------------------------------------------------------------ the Pilgrim

	/** places the Pilgrim 24-40 blocks from the player, on the surface, under open sky; null if no spot was found */
	public static Pilgrim spawnPilgrim(ServerPlayer player, int minDist, int maxDist) {
		Pilgrim pg = spawnNear(player, Content.PILGRIM, minDist, maxDist, false);
		if (pg != null) pg.setDespawnDelay(2 * 24000 + 1200); // a safety net: the visit itself ends him after at most 2 in-game days
		return pg;
	}

	/** puts a figure on open ground between minDist and maxDist blocks from the player (null if there's no spot) */
	public static <T extends net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader> T spawnNear(ServerPlayer player, net.minecraft.world.entity.EntityType<T> type, int minDist, int maxDist, boolean underRoof) {
		ServerLevel level = level(player);
		var rnd = level.getRandom();
		for (int tries = 0; tries < 30; tries++) {
			double ang = rnd.nextDouble() * Math.PI * 2;
			double dist = minDist + rnd.nextDouble() * (maxDist - minDist);
			BlockPos probe = BlockPos.containing(player.getX() + Math.cos(ang) * dist, player.getY(), player.getZ() + Math.sin(ang) * dist);
			if (!level.isLoaded(probe)) continue;
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, probe);
			// under a roof (a cave, a house): try the player's own floor height instead
			if (Math.abs(top.getY() - player.getY()) > 12) {
				if (!underRoof) continue;
				top = BlockPos.containing(probe.getX(), player.getY(), probe.getZ());
				if (!level.getBlockState(top.below()).isFaceSturdy(level, top.below(), net.minecraft.core.Direction.UP)) continue;
			}
			if (!level.getFluidState(top).isEmpty() || !level.getFluidState(top.below()).isEmpty()) continue;
			if (!level.getBlockState(top).isAir() || !level.getBlockState(top.above()).isAir()) continue;
			T e = type.create(level, EntitySpawnReason.EVENT);
			if (e == null) return null;
			e.setPos(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
			level.addFreshEntity(e);
			return e;
		}
		return null;
	}

	// ------------------------------------------------------------------ candles (block display entities, via commands)

	/** runs a command as the server, quietly, in the given level */
	public static void command(ServerLevel level, String cmd) {
		MinecraftServer server = level.getServer();
		try {
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withSuppressedOutput(), cmd);
		} catch (Exception e) {
			Veiled.LOG.warn("Command failed: {}", cmd, e);
		}
	}

	/** a small candle block display standing at (x, y, z), visible to everyone */
	public static void summonCandle(ServerLevel level, double x, double y, double z, String blockId, boolean lit, String tag) {
		String nbt = "{block_state:{Name:\"" + blockId + "\",Properties:{candles:\"1\",lit:\"" + lit + "\"}},"
			+ "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[-0.3f,0f,-0.3f],scale:[0.6f,0.6f,0.6f]},"
			+ "brightness:{sky:15,block:15},Tags:[\"veiled_candle\",\"" + tag + "\"]}";
		command(level, String.format(java.util.Locale.ROOT, "summon minecraft:block_display %.3f %.3f %.3f %s", x, y, z, nbt));
	}

	public static void killTag(ServerLevel level, String tag) {
		command(level, "kill @e[type=minecraft:block_display,tag=" + tag + "]");
	}

	public static boolean isBlock(ServerLevel level, BlockPos pos, Block b) {
		return b != null && level.getBlockState(pos).is(b);
	}
}
