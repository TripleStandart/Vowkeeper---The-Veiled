package net.vowkeeper.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import net.vowkeeper.core.Ledger;
import net.vowkeeper.core.Pomodoro;

/**
 * The lock: while a Potato Timer session runs with "lock me out" chosen, this screen covers the game.
 * It is a pause screen, so a singleplayer world stands still. If it gets closed (Esc), the client tick puts it
 * straight back. The only way out is the end of the session, or "Stop the flow".
 */
public class PotatoLockScreen extends Screen {
	/** when this screen last drew a frame (the client tick reopens it when that stops) */
	public static long lastDrawn = 0;
	/** set when the player stops the flow here, so a state packet still on its way can't lock again */
	public static long stoppedAt = 0;

	final Ui ui = new Ui();
	long confirmUntil = 0;
	boolean closing = false;

	public PotatoLockScreen() { super(Component.literal("Potato Timer")); }

	/** should the game be locked right now? */
	public static boolean locked() {
		Ledger L = ClientState.ledger();
		if (L == null || L.pomo == null) return false;
		Ledger.Pomo p = L.pomo;
		if (!Pomodoro.working(p) || !p.lock) return false;
		if (System.currentTimeMillis() - stoppedAt < 5000) return false;
		return p.phaseEnd - ClientState.now() > 0;
	}

	@Override
	public boolean isPauseScreen() { return true; }

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		lastDrawn = System.currentTimeMillis();
		if (!locked()) {
			// session over (or stopped): back to the game
			if (!closing) { closing = true; Minecraft.getInstance().execute(this::onClose); }
			return;
		}
		Ledger.Pomo p = ClientState.ledger().pomo;
		Gfx g = new Gfx(graphics);
		ui.begin(mouseX, mouseY);
		g.rect(0, 0, width, height, 0xF00C0906);
		Hud.vignette(g, 0, 0, width, height, 0x3A2A10, 120);
		int cx = width / 2, cy = height / 2;
		long left = p.phaseEnd - ClientState.now();
		long total = Math.max(1, p.phaseEnd - p.phaseStart);

		g.item("vowkeeper:potato_timer", cx - 16f, cy - 92f, 32);
		g.textCentered("POTATO SESSION " + (p.done + 1) + " OF " + p.planned, cx, cy - 52, 0xFFFFD86A, true);
		g.textScaledCentered(Pomodoro.clock(left), cx, cy - 36, 4f, 0xFFF0E6CC, true);
		int bw = Math.min(260, width - 60);
		g.bar(cx - bw / 2, cy + 8, bw, 8, 1 - left / (double) total, 0xFF8FD27A, 0xFF203020);
		// one pip per planned session
		int pips = p.planned, px = cx - (pips * 12 - 4) / 2;
		for (int i = 0; i < pips; i++) {
			g.rect(px + i * 12, cy + 22, 8, 8, i < p.done ? 0xFF8FD27A : i == p.done ? 0xFFFFD86A : 0xFF3A3028);
		}
		g.textCentered("The game is locked until this session ends. Go do the thing.", cx, cy + 40, 0xFFC8B88A, false);
		g.textCentered("Then: a " + ((p.done + 1) % Pomodoro.LONG_EVERY == 0 ? p.longMin + "-minute long" : p.shortMin + "-minute") + " break, and your reward.",
			cx, cy + 51, 0xFF9A8F74, false);

		boolean confirm = System.currentTimeMillis() < confirmUntil;
		ui.button(g, cx - 70, cy + 72, 140, confirm ? "Click again to stop" : "Stop the flow", true, () -> {
			if (System.currentTimeMillis() < confirmUntil) {
				stoppedAt = System.currentTimeMillis();
				p.phase = null;
				ClientState.action("pomo_stop");
			} else confirmUntil = System.currentTimeMillis() + 5000;
		}, "Ends the whole flow. The session you're in pays nothing.", "Asks twice.");
		ui.drawTooltip(g, width, height);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (ui.click(event.x(), event.y(), false)) return true;
		return super.mouseClicked(event, doubleClick);
	}
}
