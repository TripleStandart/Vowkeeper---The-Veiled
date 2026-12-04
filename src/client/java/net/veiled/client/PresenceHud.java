package net.veiled.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A quiet line at the top of the screen while the Hooded Pilgrim is near (setting "presence hint"). */
public final class PresenceHud {
	static volatile boolean present;

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!present || !ClientSettings.get().pilgrimHint || mc.player == null || mc.options.hideGui) return;
		Gfx g = new Gfx(graphics);
		int a = 150 + (int) (60 * Math.sin(System.currentTimeMillis() / 600.0));
		g.textCentered("The Hooded Pilgrim is near.", mc.getWindow().getGuiScaledWidth() / 2, 4, (a << 24) | 0xC9A2FF, true);
	}
}
