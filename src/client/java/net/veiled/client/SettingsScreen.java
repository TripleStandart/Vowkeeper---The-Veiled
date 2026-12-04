package net.veiled.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import net.veiled.Store;
import net.veiled.core.L;

import java.util.List;

/**
 * The Veiled's settings (Mod Menu > The Veiled > settings). Click a value to step through it; right-click steps back.
 * World settings (visits, lowered blocks, language, particles) are this world's config; on a server only the server's
 * own config counts for those.
 */
public class SettingsScreen extends Screen {
	final Screen parent;
	final Ui ui = new Ui();

	public SettingsScreen(Screen parent) {
		super(Component.literal("The Veiled"));
		this.parent = parent;
	}

	record Row(String label, String tip, List<String> values, List<String> names, java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {}

	List<Row> rows() {
		ClientSettings c = ClientSettings.get();
		return List.of(
			new Row("How often the Pilgrim comes", "On his own. The pentagram ritual and the Pilgrim's Compass can call him either way.",
				List.of("never", "rare", "normal", "often", "daily"),
				List.of("never", "rarely (half the chance, at most once a real day)", "normal (at most once a real day)", "often (every third in-game day)", "every in-game day"),
				() -> Store.cfg.pilgrimFrequency, v -> { Store.cfg.pilgrimFrequency = v; Store.saveConfig(); }),
			new Row("Show when the Pilgrim is here", "A small hint in the corner while he visits. Off: only the Pilgrim's Compass tells you.",
				List.of("on", "off"), List.of("on", "off (only with the compass)"),
				() -> c.pilgrimHint ? "on" : "off", v -> { c.pilgrimHint = v.equals("on"); c.save(); }),
			new Row("Cinematic mending", "The Votary's mending as a short scene. Auto: when the Cinematic Interactions mod is installed.",
				List.of("auto", "on", "off"), List.of("auto", "on", "off"),
				() -> c.cinematic, v -> { c.cinematic = v; c.save(); }),
			new Row("Candles sink with lowered blocks", "For mods that draw blocks lower on slabs or chiseled blocks. Auto: when such a mod is known.",
				List.of("auto", "on", "off"), List.of("auto", "on", "off"),
				() -> Store.cfg.followLoweredBlocks, v -> { Store.cfg.followLoweredBlocks = v; Store.saveConfig(); }),
			new Row("Language", "Auto follows Minecraft's language.",
				List.of("auto", "en_us", "de_de"), List.of("auto", "English", "Deutsch"),
				() -> Store.cfg.language, v -> { Store.cfg.language = v; Store.saveConfig(); }),
			new Row("Particles", "Motes and embers around the figures, candle smoke.",
				List.of("on", "off"), List.of("on", "off"),
				() -> Store.cfg.particles ? "on" : "off", v -> { Store.cfg.particles = v.equals("on"); Store.saveConfig(); }));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		Gfx g = new Gfx(graphics);
		ui.begin(mouseX, mouseY);
		int w = Math.min(360, width - 20), x = (width - w) / 2;
		List<Row> rows = rows();
		int h = 40 + rows.size() * 24 + 24, y = Math.max(8, (height - h) / 2);
		g.rect(x - 1, y - 1, w + 2, h + 2, 0xFF6A5030);
		g.rect(x, y, w, h, 0xF01A1420);
		g.textCentered("The Veiled - settings", x + w / 2, y + 8, 0xFFE6C878, true);
		g.textCentered("Click a value to change it.", x + w / 2, y + 20, 0xFF9A8F78, false);
		int ry = y + 36;
		for (Row r : rows) {
			String cur = r.get().get();
			int i = Math.max(0, r.values().indexOf(cur));
			String shown = L.t(r.names().get(i));
			g.text(g.fit(L.t(r.label()), w / 2 - 12), x + 8, ry + 4, 0xFFE8DCC0, false);
			int vx = x + w / 2, vw = w / 2 - 8;
			boolean hov = ui.region(vx, ry, vw, 16,
				() -> r.set().accept(r.values().get((i + 1) % r.values().size())),
				() -> r.set().accept(r.values().get((i + r.values().size() - 1) % r.values().size())),
				r.label(), r.tip());
			g.rect(vx, ry, vw, 16, hov ? 0xFF3A2C44 : 0xFF2A2030);
			g.outline(vx, ry, vw, 16, 0xFF6A5030);
			g.text(g.fit(shown, vw - 8), vx + 4, ry + 4, 0xFFFFD86A, false);
			ry += 24;
		}
		boolean hov = ui.region(x + w / 2 - 40, ry + 2, 80, 16, this::onClose, null, "Done");
		g.rect(x + w / 2 - 40, ry + 2, 80, 16, hov ? 0xFF4A3A20 : 0xFF3A2C18);
		g.textCentered("Done", x + w / 2, ry + 6, 0xFFE6C878, false);
		ui.drawTooltip(g, width, height);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (ui.click(event.x(), event.y(), event.button() == InputConstants.MOUSE_BUTTON_RIGHT)) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void onClose() { net.minecraft.client.Minecraft.getInstance().gui.setScreen(parent); }
}
