package net.veiled;

import net.minecraft.server.level.ServerPlayer;

import net.fabricmc.loader.api.FabricLoader;

import net.veiled.api.VowSource;
import net.veiled.core.Model;

import java.util.ArrayList;
import java.util.List;

/** The installed vow sources: Vowkeeper (if present) and any mod that lists a "vowkeeper_veiled:vow_source" entrypoint. */
public final class Sources {
	private Sources() {}

	static final List<VowSource> ALL = new ArrayList<>();

	static void discover() {
		ALL.clear();
		if (FabricLoader.getInstance().isModLoaded("vowkeeper")) {
			try {
				ALL.add(VowkeeperHook.make());
				Veiled.LOG.info("Vowkeeper found: Super Productivity vows can be bound");
			} catch (Throwable t) {
				Veiled.LOG.error("Vowkeeper is installed but the bridge couldn't load (version mismatch?)", t);
			}
		}
		for (VowSource s : FabricLoader.getInstance().getEntrypoints("vowkeeper_veiled:vow_source", VowSource.class)) {
			ALL.add(s);
			Veiled.LOG.info("Vow source found: {}", s.id());
		}
	}

	/** kept in its own class so the bridge is only loaded when Vowkeeper is there */
	static final class VowkeeperHook {
		static VowSource make() { return new net.vowkeeper.VeiledBridge(); }
	}

	public static VowSource get(String id) {
		for (VowSource s : ALL) if (s.id().equals(id)) return s;
		return null;
	}

	public static boolean any() { return !ALL.isEmpty(); }

	public static boolean canCreate() {
		for (VowSource s : ALL) if (s.canCreate()) return true;
		return false;
	}

	public static VowSource maker() {
		for (VowSource s : ALL) if (s.canCreate()) return s;
		return null;
	}

	public static List<Model.Vow> vows(ServerPlayer p) {
		List<Model.Vow> out = new ArrayList<>();
		for (VowSource s : ALL) {
			try { out.addAll(s.vows(p)); }
			catch (Exception e) { Veiled.LOG.error("Vow source {} failed", s.id(), e); }
		}
		return out;
	}

	public static Model.Vow find(ServerPlayer p, String source, String id) {
		VowSource s = get(source);
		if (s == null) return null;
		for (Model.Vow v : s.vows(p)) if (v.id.equals(id)) return v;
		return null;
	}

	public static boolean fresh(ServerPlayer p, String source) {
		VowSource s = get(source);
		return s != null && s.fresh(p);
	}

	public static List<String> altarBlocks(List<String> configured) {
		List<String> out = new ArrayList<>(configured);
		for (VowSource s : ALL) for (String b : s.altarBlocks()) if (!out.contains(b)) out.add(b);
		return out;
	}

	/** the source that holds the vault, Debt and trials (the first one that has them) */
	public static VowSource ledger() { return ALL.isEmpty() ? null : ALL.get(0); }
}
