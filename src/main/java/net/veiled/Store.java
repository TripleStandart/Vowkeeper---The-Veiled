package net.veiled;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.minecraft.server.MinecraftServer;

import net.fabricmc.loader.api.FabricLoader;

import net.veiled.core.Model;

import java.nio.file.Files;

import net.veiled.core.Boons;
import net.veiled.core.Story;
import net.veiled.core.VesperDeals;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Saving and loading: config/vowkeeper_veiled.json and world/vowkeeper_veiled/(uuid).json, world.json. */
public final class Store {
	private Store() {}

	public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	public static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

	public static Config cfg = new Config();
	static MinecraftServer server;
	static Model.World world;
	static final Map<UUID, Model.PlayerRites> PLAYERS = new HashMap<>();
	static final Set<UUID> DIRTY = new HashSet<>();
	static boolean worldDirty;

	/** writes config/vowkeeper_veiled.json (the settings screen changes it) */
	public static void saveConfig() {
		try { Files.writeString(FabricLoader.getInstance().getConfigDir().resolve("vowkeeper_veiled.json"), PRETTY.toJson(cfg)); }
		catch (Exception e) { Veiled.LOG.error("Couldn't save the settings", e); }
	}

	public static void loadConfig() {
		Path p = FabricLoader.getInstance().getConfigDir().resolve("vowkeeper_veiled.json");
		try {
			if (Files.exists(p)) {
				Config c = GSON.fromJson(Files.readString(p), Config.class);
				if (c != null) cfg = c;
			}
			cfg.upgrade();
			Files.writeString(p, PRETTY.toJson(cfg));
		} catch (Exception e) {
			Veiled.LOG.error("Couldn't read {}; using defaults", p, e);
		}
		loadWords();
	}

	/**
	 * The three files meant for editing: the story (every word of the rites), the candles (boons and tolls) and Vesper's
	 * wares. Missing parts are filled in with the built-in ones and written back, so new settings appear after updates.
	 * @return null if all three were read, or the first problem (shown to whoever typed /veiled reload)
	 */
	/** goes up each time the words files are read, so clients get them again */
	public static volatile int wordsVersion = 0;

	public static String loadWords() {
		wordsVersion++;
		String problem = null;
		Path dir = FabricLoader.getInstance().getConfigDir();
		try {
			Story s = read(dir.resolve("vowkeeper_veiled_story.json"), Story.class);
			if (s == null) s = Story.defaults();
			s.fill().complete(net.veiled.core.Rites.allRiteTexts());
			Story.use(s);
			Files.writeString(dir.resolve("vowkeeper_veiled_story.json"), PRETTY.toJson(s));
		} catch (Exception e) { problem = "vowkeeper_veiled_story.json: " + e.getMessage(); Veiled.LOG.error("Couldn't read the story file", e); }
		try {
			Boons.Table t = read(dir.resolve("vowkeeper_veiled_candles.json"), Boons.Table.class);
			if (t == null) t = Boons.defaults();
			Boons.use(t);
			Files.writeString(dir.resolve("vowkeeper_veiled_candles.json"), PRETTY.toJson(Boons.get()));
		} catch (Exception e) { if (problem == null) problem = "vowkeeper_veiled_candles.json: " + e.getMessage(); Veiled.LOG.error("Couldn't read the candles file", e); }
		try {
			VesperDeals.Table v = read(dir.resolve("vowkeeper_veiled_vesper.json"), VesperDeals.Table.class);
			if (v == null) v = VesperDeals.defaults();
			VesperDeals.use(v);
			Files.writeString(dir.resolve("vowkeeper_veiled_vesper.json"), PRETTY.toJson(VesperDeals.get()));
		} catch (Exception e) { if (problem == null) problem = "vowkeeper_veiled_vesper.json: " + e.getMessage(); Veiled.LOG.error("Couldn't read Vesper's file", e); }
		return problem;
	}

	/** reads a JSON file; a file with a mistake is kept as it is (next to a .broken copy) and the built-in words are used */
	private static <T> T read(Path f, Class<T> type) throws java.io.IOException {
		if (!Files.exists(f)) return null;
		String text = Files.readString(f);
		try {
			return GSON.fromJson(text, type);
		} catch (com.google.gson.JsonParseException e) {
			Files.writeString(f.resolveSibling(f.getFileName() + ".broken"), text);
			throw new java.io.IOException("a mistake in the file (" + e.getMessage() + "); your version is saved as " + f.getFileName() + ".broken", e);
		}
	}

	static Path dir() { return Compat.worldDir(server).resolve("vowkeeper_veiled"); }

	public static Model.PlayerRites rites(UUID u) {
		return PLAYERS.computeIfAbsent(u, k -> {
			try {
				Path f = dir().resolve(k + ".json");
				if (Files.exists(f)) {
					Model.PlayerRites r = GSON.fromJson(Files.readString(f), Model.PlayerRites.class);
					if (r != null) return r.upgrade();
				}
			} catch (Exception e) {
				Veiled.LOG.error("Couldn't read the rites of {}", k, e);
			}
			return new Model.PlayerRites().upgrade();
		});
	}

	public static Model.World world() {
		if (world == null) {
			try {
				Path f = dir().resolve("world.json");
				if (Files.exists(f)) world = GSON.fromJson(Files.readString(f), Model.World.class);
			} catch (Exception e) {
				Veiled.LOG.error("Couldn't read world.json", e);
			}
			if (world == null) world = new Model.World();
			world.upgrade();
		}
		return world;
	}

	public static void dirty(UUID u) { DIRTY.add(u); }

	public static void worldDirty() { worldDirty = true; }

	static void write(Path f, Object o) throws Exception {
		Files.createDirectories(f.getParent());
		Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
		Files.writeString(tmp, GSON.toJson(o));
		Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	public static void save(UUID u) {
		Model.PlayerRites r = PLAYERS.get(u);
		if (r == null || server == null) return;
		try { write(dir().resolve(u + ".json"), r); DIRTY.remove(u); }
		catch (Exception e) { Veiled.LOG.error("Couldn't save the rites of {}", u, e); }
	}

	public static void saveAll() {
		if (server == null) return;
		for (UUID u : new HashSet<>(DIRTY)) save(u);
		if (worldDirty && world != null) {
			try { write(dir().resolve("world.json"), world); worldDirty = false; }
			catch (Exception e) { Veiled.LOG.error("Couldn't save world.json", e); }
		}
	}

	public static void unload(UUID u) {
		save(u);
		PLAYERS.remove(u);
	}

	public static void stop() {
		saveAll();
		PLAYERS.clear();
		DIRTY.clear();
		world = null;
		server = null;
	}
}
