package net.veiled.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import net.veiled.Mending;
import net.veiled.Net;
import net.veiled.Store;
import net.veiled.core.Kindle;
import net.veiled.core.L;
import net.veiled.core.Rites;

import java.util.List;

/**
 * The Votary's mending: choose how many emeralds to offer, see the chances, offer. Plain: a small panel.
 * Cinematic: black bars, the camera turns to the altar, and the mending plays out line by line before the outcome.
 */
public class MendScreen extends Screen {
	Mending.Info info, result;
	int emeralds;
	final Ui ui = new Ui();
	final boolean cine = ClientSettings.get().cinematicNow();
	long opened = System.currentTimeMillis(), resultAt;
	boolean sent;
	static MendScreen OPEN;

	MendScreen(Mending.Info info) {
		super(Component.literal("Mending"));
		this.info = info;
		OPEN = this;
		this.emeralds = Math.min(info.emeralds, info.bond < 0 ? 10 : 20);
	}

	/** a mending packet: open the screen, or show the outcome in it */
	static void receive(String json) {
		Mending.Info in = Store.GSON.fromJson(json, Mending.Info.class);
		if (in == null) return;
		Minecraft mc = Minecraft.getInstance();
		if ("result".equals(in.phase)) {
			if (OPEN != null) { MendScreen ms = OPEN; ms.result = in; ms.resultAt = System.currentTimeMillis(); }
			else mc.gui.setScreen(new MendScreen(in) {{ result = in; resultAt = System.currentTimeMillis(); }});
			Sfx.play(in.repaired || in.improved ? "chime" : "snuff", 0.8f, 1f);
			return;
		}
		mc.gui.setScreen(new MendScreen(in));
	}

	@Override public boolean isPauseScreen() { return false; }

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		if (!cine) super.extractRenderState(graphics, mouseX, mouseY, delta);
		Gfx g = new Gfx(graphics);
		ui.begin(mouseX, mouseY);
		if (cine) cinematic(g); else plain(g);
		ui.drawTooltip(g, width, height);
	}

	int[] chances() { return Kindle.mendChances(info.rank, emeralds, info.level, info.bond); }

	/** emerald counter, chances and the offer button, at (x, y) in a box w wide */
	void offerControls(Gfx g, int x, int y, int w) {
		int[] c = chances();
		g.text(L.f("Offer: %s emeralds (you carry %s)", emeralds, info.emeralds), x, y, 0xFFE8DCC0, false);
		int bx = x + w - 60;
		boolean m = ui.region(bx, y - 2, 14, 12, () -> emeralds = Math.max(0, emeralds - (shift() ? 10 : 1)), null, "Fewer", "Shift: 10 at a time.");
		boolean p = ui.region(bx + 16, y - 2, 14, 12, () -> emeralds = Math.min(Math.min(64, info.emeralds), emeralds + (shift() ? 10 : 1)), null, "More", "Shift: 10 at a time. From 20 he may also strengthen the candle.");
		g.rect(bx, y - 2, 14, 12, m ? 0xFF4A3A20 : 0xFF2A2030); g.textCentered("-", bx + 7, y, 0xFFFFD86A, false);
		g.rect(bx + 16, y - 2, 14, 12, p ? 0xFF4A3A20 : 0xFF2A2030); g.textCentered("+", bx + 23, y, 0xFFFFD86A, false);
		y += 14;
		g.text(info.bond < 0 ? L.f("Lift the bad bond (%s %%): %s %% chance", info.bond, c[0]) : L.t("Its bond isn't bad: nothing to lift."), x, y, info.bond < 0 ? 0xFF8FD27A : 0xFF9A8F78, false);
		y += 11;
		g.text(c[1] > 0 ? L.f("Strengthen it by +%s %%: %s %% chance", c[2], c[1]) : L.t("From 20 emeralds he may also strengthen it."), x, y, c[1] > 0 ? 0xFFC9A2FF : 0xFF9A8F78, false);
		y += 15;
		boolean can = (c[0] > 0 || c[1] > 0) && !sent;
		boolean hov = ui.region(x, y, w, 16, () -> { if (can) { sent = true; send("mend", emeralds); } }, null,
			"Offer", "The emeralds are his whatever comes of it.");
		g.rect(x, y, w, 16, !can ? 0xFF2A2420 : hov ? 0xFF5A4420 : 0xFF3A2C18);
		g.textCentered(sent ? L.t("He takes the candle...") : can ? L.t("Offer the emeralds") : L.t("Nothing to mend for this offering"), x + w / 2, y + 4, can ? 0xFFFFD86A : 0xFF7A6F5A, false);
	}

	List<String> outcome() {
		Mending.Info r = result;
		java.util.ArrayList<String> out = new java.util.ArrayList<>();
		if (r.repaired) out.add(L.t("The bad bond is lifted."));
		if (r.improved) out.add(L.f("The candle is strengthened: its bond is now +%s %%.", r.newBond));
		if (!r.repaired && !r.improved) out.add(L.t("The flame gutters. Nothing changes; the emeralds are spent."));
		return out;
	}

	void plain(Gfx g) {
		int w = Math.min(300, width - 20), h = 132, x = (width - w) / 2, y = (height - h) / 2;
		g.rect(x - 1, y - 1, w + 2, h + 2, 0xFF6A5030);
		g.rect(x, y, w, h, 0xF01A1420);
		g.textCentered("Mending at the Altar", x + w / 2, y + 6, 0xFFE6C878, true);
		g.text(g.fit(L.f("%s - %s, level %s, bond %s%s %%", info.candleName == null ? "" : info.candleName, info.votaryName == null ? "" : info.votaryName + " (" + Rites.title(info.rank) + ")", Kindle.roman(info.level), info.bond >= 0 ? "+" : "", info.bond), w - 12), x + 6, y + 20, 0xFF9A8F78, false);
		if (result == null) offerControls(g, x + 6, y + 40, w - 12);
		else {
			int yy = y + 44;
			for (String s : outcome()) { g.textCentered(s, x + w / 2, yy, result.repaired || result.improved ? 0xFF8FD27A : 0xFFEF7A68, false); yy += 12; }
			g.textCentered("Click anywhere to close.", x + w / 2, y + h - 14, 0xFF9A8F78, false);
		}
	}

	/** black bars, the camera turns toward the altar, lines appear one by one */
	void cinematic(Gfx g) {
		Minecraft mc = Minecraft.getInstance();
		long t = System.currentTimeMillis() - opened;
		int bar = (int) (height * 0.16 * Math.min(1, t / 500.0));
		g.rect(0, 0, width, bar, 0xFF000000);
		g.rect(0, height - bar - 70, width, bar + 70, 0xFF000000);
		// turn the view to the point between the Votary and the altar
		if (mc.player != null) {
			double tx = (info.ax * 2 + info.vx) / 3, ty = (info.ay * 2 + info.vy) / 3, tz = (info.az * 2 + info.vz) / 3;
			double dx = tx - mc.player.getX(), dy = ty - mc.player.getEyeY(), dz = tz - mc.player.getZ();
			float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
			float cy = mc.player.getYRot(), cp = mc.player.getXRot();
			float dyaw = ((yaw - cy) % 360 + 540) % 360 - 180;
			mc.player.setYRot(cy + dyaw * 0.08f);
			mc.player.setXRot(cp + (pitch - cp) * 0.08f);
		}
		int x = width / 2 - 150, y = height - 66;
		g.textCentered(L.f("%s, %s, waits beside the Altar.", info.votaryName == null ? "" : info.votaryName, Rites.title(info.rank)), width / 2, bar / 2 - 4, 0xFFE6C878, false);
		if (result == null) { offerControls(g, x, y, 300); return; }
		long rt = System.currentTimeMillis() - resultAt;
		String[] scene = {L.t("He lifts the candle above the Altar."), L.t("Runes gather around its wick."), L.t("The flame listens.")};
		int yy = height / 2 - 30;
		for (int i = 0; i < scene.length; i++) {
			if (rt < i * 900L) break;
			int a = (int) Math.min(255, (rt - i * 900L) / 3);
			g.textCentered(scene[i], width / 2, yy, (a << 24) | 0xE8DCC0, true);
			yy += 13;
		}
		if (rt > 2900) {
			yy += 8;
			for (String s : outcome()) { g.textCentered(s, width / 2, yy, result.repaired || result.improved ? 0xFF8FD27A : 0xFFEF7A68, true); yy += 13; }
			g.textCentered("Click anywhere to close.", width / 2, height - 20, 0xFF9A8F78, false);
		}
	}

	static boolean shift() {
		return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputConstants.KEY_LSHIFT);
	}

	static void send(String action, int num) {
		if (ClientPlayNetworking.canSend(Net.Act.TYPE)) ClientPlayNetworking.send(new Net.Act(action, "", num));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (result != null && (!cine || System.currentTimeMillis() - resultAt > 2900)) { onClose(); return true; }
		if (ui.click(event.x(), event.y(), event.button() == InputConstants.MOUSE_BUTTON_RIGHT)) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void onClose() {
		if (result == null) send("mend_cancel", 0);
		if (OPEN == this) OPEN = null;
		super.onClose();
	}
}
