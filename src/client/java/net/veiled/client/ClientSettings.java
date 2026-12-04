package net.veiled.client;

import net.fabricmc.loader.api.FabricLoader;

import net.veiled.Store;

import java.nio.file.Files;
import java.nio.file.Path;

/** Settings that belong to this player's game: config/vowkeeper_veiled_client.json */
public class ClientSettings {
	/** show a hint in the corner while the Hooded Pilgrim is here (otherwise only the Pilgrim's Compass tells) */
	public boolean pilgrimHint = true;
	/** the Votary's mending as a short cinematic scene: "auto" (when Cinematic Interactions is installed), "on", "off" */
	public String cinematic = "auto";

	static ClientSettings current;

	public static ClientSettings get() {
		if (current == null) {
			try {
				Path f = file();
				if (Files.exists(f)) current = Store.GSON.fromJson(Files.readString(f), ClientSettings.class);
			} catch (Exception ignored) { }
			if (current == null) current = new ClientSettings();
			if (!"on".equals(current.cinematic) && !"off".equals(current.cinematic)) current.cinematic = "auto";
		}
		return current;
	}

	public void save() {
		try { Files.writeString(file(), Store.PRETTY.toJson(this)); } catch (Exception ignored) { }
	}

	static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("vowkeeper_veiled_client.json"); }

	/** whether scenes play cinematically now */
	public boolean cinematicNow() {
		if ("on".equals(cinematic)) return true;
		if ("off".equals(cinematic)) return false;
		var fl = FabricLoader.getInstance();
		for (String id : new String[]{"cinematic_interactions", "cinematicinteractions", "cinematic-interactions", "cinematic_interaction"})
			if (fl.isModLoaded(id)) return true;
		return false;
	}
}
