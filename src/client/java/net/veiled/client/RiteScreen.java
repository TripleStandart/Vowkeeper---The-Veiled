package net.veiled.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

import net.veiled.Net;
import net.veiled.core.Days;
import net.veiled.core.Kindle;
import net.veiled.core.L;
import net.veiled.core.Litany;
import net.veiled.core.Model;
import net.veiled.core.Rites;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * The rite screen, for the Votary and the Hooded Pilgrim: between a trader's screen and the Vowbook.
 * Left: the rites (like trade offers). Middle: the rite table (vow + offering -> what keeping and breaking do) and the
 * mantra you chant by holding the button or Space, or type yourself. Right: your vows, grouped like the Vowbook.
 * Nothing here opens on its own; the server only answers what the player does.
 */
public class RiteScreen extends Screen {
	static final Gson GSON = new Gson();

	static final int GOLD = 0xFFFFD86A, PARCH = 0xFFF0E6CC, DIM = 0xFFB3A787, FAINT = 0xFF6A6052, RED = 0xFFEF7A68,
		GREEN = 0xFF8FD27A, BLUE = 0xFF6FB0FF, VIOLET = 0xFFC58CFF, INK = 0xFF2A1C1A;

	Model.View view;
	long receivedAt = System.currentTimeMillis();
	final Ui ui = new Ui();
	int px, py, pw, ph;

	String tab = "rites";
	String rite = Rites.KINDLE;
	/** the selected vow: "source|id" */
	String selVow;
	String offerItem;
	int offerCount = 1, ember = 0, waxCount = 1;
	String target;
	/** typing the mantra instead of chanting */
	boolean typing;
	String typed = "";
	float chant;
	boolean holdMouse, holdKey;
	int chantBx, chantBy, chantBw;
	String makeTitle = "";
	int makeGrade = 2, makeDeadline = 0;
	/**
	 * Minecraft 26.x reads the keyboard through SDL, which only delivers typed letters while one of Minecraft's own
	 * text boxes has the focus. So both text fields are real EditBoxes, drawn by this screen where they belong.
	 */
	EditBox mantraInput, nameInput;
	/** where each box is drawn this frame (x, y, w), or null when it isn't shown */
	int[] mantraRect, nameRect;
	String litanyKind = "o";
	int vowScroll, vowMax;
	long lastRefresh, lastNanos;
	long flashUntil;
	int lastWord = -1;

	/** the rite screen that is open right now (null when none) */
	static RiteScreen OPEN;

	public RiteScreen(Model.View v) {
		super(Component.literal("Rites"));
		this.view = v;
	}

	/** a view arrived from the server: refresh the open screen, or open it */
	public static void receive(String json) {
		Model.View v = GSON.fromJson(json, Model.View.class);
		if (v == null) return;
		if (v.story != null) net.veiled.core.Story.use(v.story);
		if (v.boons != null) net.veiled.core.Boons.use(v.boons);
		RiteScreen r = OPEN;
		if (r != null && r.view.entity == v.entity) {
			r.view = v;
			r.receivedAt = System.currentTimeMillis();
			return;
		}
		if (v.open) Minecraft.getInstance().gui.setScreen(new RiteScreen(v));
	}

	static void send(String action, String arg, int num) {
		if (ClientPlayNetworking.canSend(Net.Act.TYPE)) ClientPlayNetworking.send(new Net.Act(action, arg == null ? "" : arg, num));
	}

	boolean pilgrim() { return "pilgrim".equals(view.mode); }

	long now() { return view.now + (System.currentTimeMillis() - receivedAt); }

	ZoneId zone() { return ZoneId.systemDefault(); }

	// colours of each figure
	int bg() { return pilgrim() ? 0xF2141312 : 0xF21A1420; }
	int panel() { return pilgrim() ? 0xFF1E1C1B : 0xFF231828; }
	int border() { return pilgrim() ? 0xFF5A5046 : 0xFF6B5536; }
	int accent() { return pilgrim() ? 0xFFB48CFF : GOLD; }

	@Override
	protected void init() {
		pw = Math.min(width - 12, 476);
		ph = Math.min(height - 12, 292);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		OPEN = this;
		setLang();
		mantraInput = new EditBox(font, 0, 0, 200, 10, Component.literal("Mantra"));
		mantraInput.setMaxLength(600);
		mantraInput.setBordered(false);
		mantraInput.setVisible(false);
		mantraInput.setValue(typed);
		mantraInput.setHint(Component.literal(L.t("Type the mantra above...")).withColor(FAINT & 0xFFFFFF));
		mantraInput.setResponder(v -> {
			if (v.length() > typed.length()) Sfx.play("type", 0.15f, 0.9f + (float) Math.random() * 0.2f);
			typed = v;
		});
		addWidget(mantraInput);
		nameInput = new EditBox(font, 0, 0, 200, 10, Component.literal("Name"));
		nameInput.setMaxLength(60);
		nameInput.setBordered(false);
		nameInput.setVisible(false);
		nameInput.setValue(makeTitle);
		nameInput.setTextColor(PARCH);
		nameInput.setHint(Component.literal("...").withColor(FAINT & 0xFFFFFF));
		nameInput.setResponder(v -> makeTitle = v);
		addWidget(nameInput);
		if (FabricLoader.getInstance().isModLoaded("vowkeeper")) VkHook.sync();
		Sfx.play(pilgrim() ? "bell" : "chime", 0.6f, pilgrim() ? 0.8f : 0.7f);
	}

	/** the text follows Minecraft's language (German for any de_xx) */
	static void setLang() {
		try { L.clientLang = Minecraft.getInstance().options.languageCode; } catch (Throwable ignored) { }
	}

	@Override
	public boolean isPauseScreen() { return false; }

	// ------------------------------------------------------------------ the rite list

	record Entry(String id, String label, String sub, boolean locked, String flow, String tip, boolean used) {}

	List<Entry> entries() {
		List<Entry> out = new ArrayList<>();
		int left = view.bindsLeft;
		String binds = left < 0 ? L.t("no limit today") : L.f(pilgrim() ? "%s left this visit" : "%s left today", left);
		if (!pilgrim()) {
			for (Rites.Def d : Rites.VOTARY_RITES) {
				if (d.id().equals(Rites.MAKE) && !view.canCreate) continue;
				boolean locked = view.level < d.rank();
				String flow = switch (d.id()) {
					case Rites.KINDLE -> "kindle";
					case Rites.MAKE -> "make";
					case Rites.ABSOLUTION, Rites.OMEN -> "rite";
					default -> "pledge";
				};
				String sub = locked ? L.f("unlocks at %s", Rites.title(d.rank()))
					: d.id().equals(Rites.KINDLE) ? binds
					: !shortCost(d.id()).isEmpty() ? shortCost(d.id())
					: d.id().equals(Rites.VOTIVE) || d.id().equals(Rites.VIGIL) ? "an offering" : "";
				out.add(new Entry(d.id(), d.label(), sub, locked, flow, d.blurb(), false));
			}
		} else {
			out.add(new Entry(Rites.KINDLE, L.t("Kindling"), binds, false, "kindle", Rites.VOTARY_RITES.get(0).blurb(), false));
			for (String o : view.offers) {
				Rites.PilgrimRite r = Rites.pilgrimRite(o);
				if (r == null) continue;
				boolean used = view.used.contains(o) && !o.equals(Rites.WAXASH);
				String flow = switch (o) {
					case Rites.TWIN, Rites.ECHO, Rites.HASTE -> "pledge";
					case Rites.RAINVOW -> "make";
					default -> "rite";
				};
				String sub = used ? L.t("done this visit") : shortCost(o).isEmpty() ? r.rarity() : L.t(shortCost(o));
				out.add(new Entry(o, r.label(), sub, used, flow, r.blurb(), used));
			}
		}
		return out;
	}

	/** a cost short enough for the rite list ("1 Echo Shard or 3 Veiled Wax" doesn't fit) */
	static String shortCost(String kind) {
		return switch (kind) {
			case Rites.WEIGHTED -> "1 Candle";
			case Rites.HASTE -> "1 Wax";
			case Rites.ABSOLUTION -> "1 Wax, 2 Candles";
			case Rites.ECHO -> "Echo Shard or 3 Wax";
			case Rites.TWIN -> "items + 1 Wax";
			case Rites.OMEN -> "2 Wax";
			case Rites.VOTIVE, Rites.VIGIL -> "an offering";
			default -> "";
		};
	}

	Entry current() {
		for (Entry e : entries()) if (e.id.equals(rite)) return e;
		List<Entry> all = entries();
		if (!all.isEmpty()) { rite = all.get(0).id; return all.get(0); }
		return null;
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		long nanos = System.nanoTime();
		float dt = lastNanos == 0 ? 0 : Math.min(0.1f, (nanos - lastNanos) / 1e9f);
		lastNanos = nanos;
		if (System.currentTimeMillis() - lastRefresh > 3000) { lastRefresh = System.currentTimeMillis(); send("refresh", "", 0); }
		Gfx g = new Gfx(graphics);
		ui.begin(mouseX, mouseY);
		mantraRect = null;
		nameRect = null;

		g.rect(px - 2, py - 2, pw + 4, ph + 4, 0xFF000000);
		g.rect(px - 1, py - 1, pw + 2, ph + 2, border());
		g.rect(px, py, pw, ph, bg());
		if (pilgrim()) {
			// rain on the frame
			long t = System.currentTimeMillis() / 40;
			for (int i = 0; i < 18; i++) {
				int rx = px + (int) ((i * 53 + t * 3) % pw);
				int ry = py + (int) ((i * 97 + t * 7) % Math.max(1, ph - 8));
				g.rect(rx, ry, 1, 6, 0x22B4C8DC);
			}
		}
		header(g);
		tabs(g);
		switch (tab) {
			case "wares" -> wares(g);
			case "litany" -> litany(g);
			default -> rites(g, dt);
		}
		if (System.currentTimeMillis() < flashUntil) {
			float a = (flashUntil - System.currentTimeMillis()) / 600f;
			g.rect(px, py, pw, ph, Gfx.withAlpha(pilgrim() ? 0xB48CFF : 0xFFD86A, (int) (90 * a)));
		}
		placeInputs(graphics, mouseX, mouseY, delta);
		ui.drawTooltip(g, width, height);
	}

	/** shows, moves and focuses the text boxes that were drawn this frame; hides the others */
	void placeInputs(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		place(mantraInput, mantraRect);
		place(nameInput, nameRect);
		// typing the mantra: its box takes the keyboard at once
		if (mantraRect != null && getFocused() != mantraInput) { setFocused(mantraInput); mantraInput.setFocused(true); }
		if (mantraInput.isVisible()) mantraInput.extractRenderState(graphics, mouseX, mouseY, delta);
		if (nameInput.isVisible()) nameInput.extractRenderState(graphics, mouseX, mouseY, delta);
	}

	void place(EditBox box, int[] r) {
		if (r == null) {
			if (box.isVisible()) {
				box.setVisible(false);
				box.setFocused(false);
				if (getFocused() == box) setFocused(null);
			}
			return;
		}
		box.setVisible(true);
		box.setX(r[0]);
		box.setY(r[1]);
		box.setWidth(r[2]);
	}

	boolean typingInBox() {
		return (mantraInput != null && mantraInput.isVisible() && mantraInput.isFocused())
			|| (nameInput != null && nameInput.isVisible() && nameInput.isFocused());
	}

	void header(Gfx g) {
		int x = px + 8, y = py + 6;
		hood(g, x, y);
		int tx = x + 30;
		g.textScaled(pilgrim() ? "THE HOODED PILGRIM" : "THE VOTARY", tx, y + 1, 1.25f, pilgrim() ? PARCH : GOLD, true);
		String sub;
		if (pilgrim()) {
			long left = view.leaveAt - now();
			sub = view.departing ? "A vow is made. He leaves when you step away.  \"Finish what you came for.\""
				: L.f("Leaves in %s at most.  \"Choose while the rain falls.\"", Days.span(left));
		} else {
			sub = view.nextAt > 0 ? L.f("%s  -  %s / %s Devotion to %s", Rites.title(view.level), view.devotion, view.nextAt, Rites.title(view.level + 1))
				: L.f("%s  -  the highest rank", Rites.title(view.level));
		}
		g.text(g.fit(sub, pw - 180), tx, y + 15, DIM, false);
		if (!pilgrim() && view.nextAt > 0) {
			int prev = Rites.DEVOTION[view.level - 1];
			g.bar(tx, y + 25, 150, 4, (view.devotion - prev) / (double) Math.max(1, view.nextAt - prev), GOLD, 0xFF120C14);
			ui.tip(tx, y + 23, 150, 8, "Devotion", "Grows with every rite done with this Votary: kindling 1, a vow kept on the Altar 3 (hard 5, epic 7), kept elsewhere 1, a kept pledge 3, a kept Vigil 5.");
		}
		// right side: binds, Debt
		int rx = px + pw - 8;
		String b = view.bindsLeft < 0 ? L.t("Kindling: no limit") : L.f("Kindlings left: %s", view.bindsLeft);
		g.textRight(b, rx, y + 2, PARCH, false);
		ui.tip(rx - g.width(b), y, g.width(b), 10, "Kindling", pilgrim() ? "The Pilgrim kindles 3 vows per visit." : "Acolyte 2 a day, Cantor 3, Celebrant 4, Hierophant 5, Oracle no limit.");
		if (view.debt > 0) g.textRight(L.f("Debt %s", view.debt), rx, y + 13, RED, false);
		if (pilgrim()) {
			int bw = 66;
			ui.button(g, rx - bw, y + 24, bw, "Farewell", true, () -> send("farewell", "", 0),
				"Say farewell", "He leaves now, and leaves you a new line for your Litany.");
		}
	}

	/** a little faceless hood: the figure's portrait */
	void hood(Gfx g, int x, int y) {
		int robe = pilgrim() ? 0xFF0C0C0E : 0xFF1C2A4A, trim = pilgrim() ? 0xFF3A3A40 : 0xFFC9A24A;
		g.plate(x + 12, y + 12, 12, pilgrim() ? 0xFF8A8F98 : 0xFFB8925A, pilgrim() ? 0xFF3A3F47 : 0xFF0F0B14);
		for (int dy = 0; dy < 18; dy++) {
			int half = Math.min(9, 3 + dy / 2);
			g.rect(x + 12 - half, y + 3 + dy, half * 2, 1, robe);
		}
		g.rect(x + 7, y + 8, 1, 10, trim);
		g.rect(x + 16, y + 8, 1, 10, trim);
		g.rect(x + 9, y + 9, 6, 8, 0xFF000000);
		if (pilgrim()) g.rect(x + 20, y + 4, 2, 3, 0xFF7FE8F0);
	}

	void tabs(Gfx g) {
		int x = px + 8, y = py + 36;
		String[][] t = {{"rites", "Rites", "Kindle vows and seal pledges"}, {"wares", "Wares", "Candles, wax and scrolls for emeralds"}, {"litany", "Litany", "Choose the lines of your mantra"}};
		for (String[] tt : t) {
			int w = g.width(tt[1]) + 14;
			boolean on = tab.equals(tt[0]);
			boolean hov = ui.region(x, y, w, 12, () -> { tab = tt[0]; Sfx.play("page", 0.5f, 1f); }, null, tt[1], tt[2]);
			g.rect(x, y, w, 12, on ? border() : 0xFF120C10);
			g.rect(x + 1, y + 1, w - 2, 11, on ? panel() : hov ? 0xFF2A2026 : 0xFF181216);
			g.textCentered(tt[1], x + w / 2, y + 3, on ? accent() : DIM, false);
			x += w + 3;
		}
		g.rect(px + 6, y + 12, pw - 12, 1, border());
	}

	// ------------------------------------------------------------------ the Rites tab

	void rites(Gfx g, float dt) {
		int top = py + 52, bottom = py + ph - 6;
		int lx = px + 6, lw = 108;
		int rw = 134, rx = px + pw - 6 - rw;
		int mx = lx + lw + 6, mw = rx - 6 - mx;
		if (!view.sources) {
			g.wrapText("No vows to kindle here. Install Vowkeeper (Super Productivity) or the stand-alone vow mod, and the figures will take your vows. Their wares still work.", mx, top + 10, mw, DIM, false);
		}
		// left: rites
		int y = top;
		for (Entry e : entries()) {
			boolean sel = e.id.equals(rite);
			boolean hov = ui.region(lx, y, lw, 21, () -> { if (!rite.equals(e.id)) { rite = e.id; resetChant(); offerItem = null; target = null; } Sfx.play("click", 0.4f, 1.1f); },
				null, e.label, e.tip, e.locked ? (e.used ? "He does each rite once a visit." : L.f("Locked: the Votary %s.", e.sub)) : e.sub.isEmpty() ? "" : L.f("Costs / needs: %s", e.sub));
			g.rect(lx, y, lw, 21, sel ? accent() : 0xFF2E2230);
			g.rect(lx + 1, y + 1, lw - 2, 19, sel ? 0xFF33233A : hov ? 0xFF2A1E2C : panel());
			g.text(g.fit(e.label, lw - 8), lx + 5, y + 3, e.locked ? FAINT : sel ? accent() : PARCH, false);
			g.textScaled(g.fit(e.sub, (int) ((lw - 8) / 0.75f)), lx + 5, y + 12.5f, 0.75f, e.locked ? FAINT : DIM, false);
			y += 23;
		}
		// right: vows
		vowList(g, rx, top, rw, bottom - top);
		// middle: the table
		g.rect(mx, top, mw, bottom - top, panel());
		g.outline(mx, top, mw, bottom - top, 0xFF3A2A3C);
		Entry e = current();
		if (e == null) return;
		int x = mx + 6, w = mw - 12;
		y = top + 5;
		g.text(g.fit(L.f("THE RITE TABLE  -  %s", e.label.toUpperCase()), w), x, y, DIM, false);
		y += 11;
		// the rite's description gets only the room the table below leaves (vow card, candle line, mantra box);
		// cut short, it ends in "..." and the whole text shows when you point at it
		int need = e.flow.equals("kindle") ? 34 + 16 + 64 : e.flow.equals("pledge") ? 34 + 64 : 0;
		int maxLines = Math.max(1, Math.min(6, need == 0 ? 6 : (bottom - need - 3 - y) / 8));
		List<String> lines0 = g.wrap(e.tip, w);
		int y0 = y;
		for (int i = 0; i < lines0.size() && i < maxLines; i++) {
			String line = lines0.get(i);
			if (i == maxLines - 1 && lines0.size() > maxLines) line = g.fit(line + " ...", w);
			g.textScaled(line, x, y, 0.85f, FAINT, false);
			y += 8;
		}
		if (lines0.size() > maxLines) ui.tip(x, y0, w, y - y0, e.label, e.tip);
		y += 3;
		switch (e.flow) {
			case "kindle", "pledge" -> table(g, e, x, y, w, bottom, dt);
			case "make" -> makeTable(g, e, x, y, w, bottom, dt);
			default -> riteTable(g, e, x, y, w, bottom);
		}
	}

	Model.Vow selected() {
		if (selVow == null) return null;
		for (Model.Vow v : view.vows) if (selVow.equals(v.source + "|" + v.id)) return v;
		return null;
	}

	boolean wantsHabit() { return rite.equals(Rites.VIGIL); }

	/** a candle carries a vow or one round of a habit; the Vigil takes only habits; other pledges only vows */
	boolean fits(Model.Vow v) { return rite.equals(Rites.KINDLE) || v.habit == wantsHabit(); }

	void vowList(Gfx g, int x, int y, int w, int h) {
		g.rect(x, y, w, h, panel());
		g.outline(x, y, w, h, 0xFF3A2A3C);
		g.text("YOUR VOWS", x + 5, y + 4, DIM, false);
		int top = y + 15, bot = y + h - 2;
		String[][] groups = {{"overdue", "DEADLINE PASSED"}, {"today", "DUE TODAY"}, {"week", "THIS WEEK"}, {"later", "LATER"}, {"open", "NO DEADLINE"}, {"habit", "HABITS"}};
		List<Object[]> rows = new ArrayList<>();
		for (String[] gr : groups) {
			List<Model.Vow> in = new ArrayList<>();
			for (Model.Vow v : view.vows) if (gr[0].equals(v.group == null ? "open" : v.group)) in.add(v);
			if (in.isEmpty()) continue;
			rows.add(new Object[]{gr[1] + " (" + in.size() + ")", null});
			for (Model.Vow v : in) rows.add(new Object[]{null, v});
		}
		if (rows.isEmpty()) { g.wrapText(view.sources ? "No open vows. Add some in Super Productivity (or your vow book)." : "No vow source installed.", x + 5, top + 2, w - 10, FAINT, false); return; }
		int rowH = 11;
		vowMax = Math.max(0, rows.size() * rowH - (bot - top));
		vowScroll = Math.max(0, Math.min(vowScroll, vowMax));
		g.scissor(x + 1, top, x + w - 1, bot);
		ui.clip = new int[]{x + 1, top, x + w - 1, bot};
		int yy = top - vowScroll;
		for (Object[] r : rows) {
			if (yy + rowH >= top && yy <= bot) {
				if (r[0] != null) {
					g.text((String) r[0], x + 5, yy + 2, ((String) r[0]).startsWith("DEADLINE") ? RED : ((String) r[0]).startsWith("DUE") ? 0xFFF0B860 : DIM, false);
				} else {
					Model.Vow v = (Model.Vow) r[1];
					String k = v.source + "|" + v.id;
					boolean sel = k.equals(selVow);
					boolean fits = fits(v);
					List<String> tip = new ArrayList<>();
					tip.add(Litany.clean(v.title));
					tip.add(v.grade > 0 ? L.f("Difficulty %s of 5", v.grade) : L.t("No difficulty yet"));
					if (v.deadline != null) tip.add(L.f("Deadline in %s", Days.span(v.deadline - now())));
					if (v.reward > 0) tip.add(v.penalty > 0 ? L.f("Pays %s Favor, a miss costs %s Debt", v.reward, v.penalty) : L.f("Pays %s Favor", v.reward));
					if (v.bound) tip.add("Kindled: a Vow Candle carries it");
					tip.add("Pick it to change how hard it is: click the stars on the rite table.");
					if (v.pledged) tip.add("Carries a pledge");
					if (!fits) tip.add(v.habit ? "Habits take a candle or a Vigil, not this pledge." : "A Vigil is kept over a habit.");
					boolean hov = ui.region(x + 1, yy, w - 2, rowH, () -> { selVow = k; resetChant(); offerItem = null; Sfx.play("click", 0.4f, 1.2f); }, null, tip.toArray(new String[0]));
					if (sel) g.rect(x + 2, yy, w - 4, rowH, 0xFF3A2840);
					else if (hov) g.rect(x + 2, yy, w - 4, rowH, 0xFF2A2030);
					int mx = x + 5;
					if (v.bound) { g.rect(mx + 1, yy + 2, 2, 2, 0xFFFFB347); g.rect(mx, yy + 4, 4, 5, 0xFFE8DCC0); }
					if (v.pledged) { g.rect(mx + 5, yy + 3, 5, 5, 0xFF8E2A2A); g.rect(mx + 6, yy + 4, 3, 3, 0xFFC94A3A); }
					String stars = v.grade > 0 ? "★".repeat(v.grade) : "?";
					int sw = g.width(stars);
					g.text(g.fit(Litany.clean(v.title), w - 22 - sw), x + 17, yy + 2, fits ? PARCH : FAINT, false);
					g.text(stars, x + w - 5 - sw, yy + 2, v.grade > 0 ? GOLD : RED, false);
				}
			}
			yy += rowH;
		}
		ui.clip = null;
		g.noScissor();
	}

	/** what the player could seal right now (for the client-side check) */
	Model.PlayerRites mirror() {
		Model.PlayerRites pr = new Model.PlayerRites();
		for (String k : view.pledges.keySet()) pr.pledges.put(k, view.pledges.get(k));
		for (String k : view.kindled.keySet()) pr.kindled.put(k, view.kindled.get(k));
		pr.twinDay = view.twinDay;
		pr.echoWeek = view.echoWeek;
		return pr;
	}

	int have(String item) { Integer n = view.have.get(item); return n == null ? 0 : n; }

	/** the first way of paying the player can afford, or null */
	boolean canPay(String kind, String offer, int offerN) {
		for (List<Rites.Cost> way : Rites.costs(kind)) {
			boolean ok = true;
			for (Rites.Cost c : way) {
				int need = c.count() + (c.item().equals(offer) ? offerN : 0);
				if (have(c.item()) < need) ok = false;
			}
			if (ok) return true;
		}
		return false;
	}

	void table(Gfx g, Entry e, int x, int y, int w, int bottom, float dt) {
		Model.Vow v = selected();
		if (v != null && !fits(v)) v = null;
		boolean kindle = e.flow.equals("kindle");
		// the vow card
		if (v == null) {
			g.rect(x, y, w, 30, 0xFF3A3028);
			g.textCentered(wantsHabit() ? "Pick a habit on the right." : "Pick a vow on the right.", x + w / 2, y + 11, DIM, false);
		} else {
			g.rect(x, y, w, 30, PARCH);
			g.text(g.fit(Litany.clean(v.title), w - 8), x + 4, y + 3, INK, false);
			if (v.grade <= 0) {
				g.text("How hard is it?", x + 4, y + 13, 0xFF7A3A2A, false);
				int sx = x + 4 + g.width("How hard is it? ");
				for (int i = 1; i <= 5; i++) {
					final int gr = i;
					final Model.Vow vv = v;
					ui.region(sx, y + 12, 8, 10, () -> { send("grade", vv.source + "|" + vv.id, gr); Sfx.play("pop", 0.5f, 1f + gr * 0.08f); }, null,
						new String[]{"trivial", "easy", "medium", "hard", "epic"}[gr - 1], "Set how hard this is (the same stars as in your book).");
					g.text("☆", sx, y + 13, 0xFF7A6040, false);
					sx += 8;
				}
			} else {
				// five stars you can click to change how hard it is (the same in-game grade as the stars in your book)
				int sx = x + 4;
				for (int i = 1; i <= 5; i++) {
					final int gr = i;
					final Model.Vow vv = v;
					boolean hov = ui.region(sx, y + 11, 8, 10, () -> { if (gr != vv.grade) { send("grade", vv.source + "|" + vv.id, gr); Sfx.play("pop", 0.5f, 1f + gr * 0.08f); } }, null,
						new String[]{"trivial", "easy", "medium", "hard", "epic"}[gr - 1], "Click to change how hard this is (the same stars as in your book). It changes what it pays and costs.");
					g.text(i <= v.grade ? "★" : "☆", sx, y + 12, hov ? 0xFFB07A10 : i <= v.grade ? 0xFF8A6420 : 0xFF9A8A70, false);
					sx += 8;
				}
				String l2 = (v.habit ? (v.period == null ? L.t("daily") : v.period) : v.deadline != null ? L.f("deadline in %s", Days.span(v.deadline - now())) : L.t("no deadline"));
				g.text(g.fit(l2, w - 8 - (sx - x)), sx + 4, y + 12, 0xFF5A4A36, false);
				String l3 = v.reward > 0 ? (v.penalty > 0 ? L.f("Pays %s Favor,  miss: %s Debt", v.reward, v.penalty) : L.f("Pays %s Favor,  can't be missed", v.reward)) : "";
				g.text(g.fit(l3, w - 8), x + 4, y + 21, 0xFF5A4A36, false);
			}
		}
		y += 34;
		String kind = e.id;
		// the candle in hand
		if (kindle) {
			int lv = view.heldLevel;
			g.rect(x, y, w, 13, lv > 0 && !view.heldKindled ? 0xFF2C2418 : 0xFF2A1A1A);
			g.item("vowkeeper_veiled:vow_candle", x + 1, y - 2);
			String c = lv <= 0 ? L.t("Hold a Vow Candle in your hand to kindle a vow.")
				: view.heldKindled ? L.t("This candle already carries a vow.")
				: (view.heldName != null ? L.f("\"%s\"  -  level %s, power +%s %%", view.heldName, Kindle.roman(lv), Kindle.power(lv))
					: L.f("Vow Candle %s  -  power +%s %%", Kindle.roman(lv), Kindle.power(lv)));
			g.text(g.fit(c, w - 22), x + 19, y + 3, lv > 0 && !view.heldKindled ? GOLD : RED, false);
			ui.tip(x, y, w, 13, "The candle in your hand", "Kindling speaks the vow into this candle. Close the screen to take a different one: renamed and higher-level candles are kept apart.");
			y += 16;
		}
		// the offering
		if (!kindle && v != null && (kind.equals(Rites.VOTIVE) || kind.equals(Rites.VIGIL) || kind.equals(Rites.TWIN))) {
			int tier = Rites.tier(v.weight);
			List<Rites.Offer> opts = kind.equals(Rites.TWIN) ? Rites.twinCaps(tier) : Rites.votiveOptions(tier);
			g.text(kind.equals(Rites.TWIN) ? "Seal (up to):" : "It asks for:", x, y + 5, DIM, false);
			int ox = x + g.width("Seal (up to): ") + 2;
			if (opts.isEmpty()) g.text("too small a vow", ox, y + 5, FAINT, false);
			for (Rites.Offer o : opts) {
				boolean sel = o.item().equals(offerItem);
				int n = kind.equals(Rites.TWIN) ? (sel ? offerCount : o.count()) : o.count();
				boolean enough = have(o.item()) >= (kind.equals(Rites.TWIN) ? 1 : o.count());
				ui.region(ox, y, 34, 18, () -> { offerItem = o.item(); offerCount = kind.equals(Rites.TWIN) ? Math.max(1, Math.min(o.count(), have(o.item()))) : o.count(); Sfx.play("click", 0.4f, 1f); },
					null, o.count() + " " + Rites.itemLabel(o.item(), o.count()), L.f("You carry %s.", have(o.item())),
					Rites.offerClass(o.item()) == null ? "" : L.f("A %s offering", L.t(Rites.offerClass(o.item()))));
				g.rect(ox, y, 34, 18, sel ? accent() : 0xFF3A2A3C);
				g.rect(ox + 1, y + 1, 32, 16, 0xFF120C14);
				g.item(o.item(), ox + 2, y + 1);
				g.text("" + n, ox + 19, y + 5, enough ? PARCH : RED, false);
				ox += 37;
			}
			if (kind.equals(Rites.TWIN) && offerItem != null) {
				Rites.Offer cap = Rites.findOffer(opts, offerItem);
				if (cap != null) {
					ui.button(g, ox + 2, y + 2, 14, "-", offerCount > 1, () -> offerCount--);
					ui.button(g, ox + 18, y + 2, 14, "+", offerCount < Math.min(cap.count(), have(offerItem)), () -> offerCount++);
				}
			}
			y += 22;
		}
		if (kind.equals(Rites.HASTE) && v != null) {
			g.text("Done by:", x, y + 3, DIM, false);
			int bx = x + g.width("Done by: ") + 2;
			String[] names = {"Tonight", "Tomorrow", "In 3 days"};
			for (int i = 0; i < 3; i++) {
				final int c = i;
				boolean ok = Rites.emberUntil(i, now(), zone(), view.rollover, v.deadline) > 0;
				int bw = g.width(names[i]) + 10;
				ui.button(g, bx, y, bw, (ember == i ? "> " : "") + names[i], ok, () -> ember = c, "Ember of Haste", ok ? "Promise to finish it by the end of that day." : "That's not before the deadline.");
				bx += bw + 3;
			}
			y += 18;
		}
		// what keeping and breaking do
		if (v != null && v.grade > 0) {
			int limit = bottom - 76;
			List<String> lines = kindle ? Rites.kindlePreview(v, Math.max(1, view.heldLevel), Litany.power(view.opening, view.closing), typing, false)
				: Rites.preview(kind, v, offerItem, offerCount, typing, true, 0, 1);
			for (String line : lines) {
				boolean good = line.startsWith("+");
				String body = line.substring(2);
				if (body.startsWith("Nothing more")) body = "No extra loss if broken";
				if (good && body.startsWith("+")) body = body.substring(1);
				g.text(good ? "+" : "-", x, y, good ? GREEN : RED, false);
				// two lines when needed, so nothing important is cut off
				List<String> parts = g.wrap(body, w - 10);
				boolean two = parts.size() > 1 && y + 19 <= limit;
				if (y + 10 > limit) break;
				if (!two) parts = List.of(g.fit(body, w - 10));
				for (int i = 0; i < parts.size() && i < 2; i++) {
					g.text(i == 1 && parts.size() > 2 ? g.fit(parts.get(1) + " " + parts.get(2), w - 10) : parts.get(i), x + 7, y, good ? GREEN : RED, false);
					if (i == 0 && parts.size() > 1) y += 9;
				}
				y += 10;
			}
		}
		// may it be done?
		String why = reason(e, v);
		String text = v == null || v.grade <= 0 ? null
			: Litany.mantra(view.opening, view.closing, v.title, v.grade, Litany.deadlinePhrase(v.deadline, now(), zone(), view.rollover, v.habit, v.period));
		mantraBox(g, x, bottom - 62, w, text, why, dt, true);
	}

	/** null when the rite can be done; else the reason, in plain words */
	String reason(Entry e, Model.Vow v) {
		if (e.locked) return e.used ? "He does each rite once a visit." : L.f("The Votary %s.", e.sub);
		if (v == null) return null;
		Model.PlayerRites pr = mirror();
		if (e.flow.equals("kindle")) return Rites.checkKindle(v, pr, view.bindsLeft < 0 ? 99 : view.bindsLeft, view.heldLevel, view.heldKindled);
		boolean fresh = !"vowkeeper".equals(v.source) || view.fresh;
		String why = Rites.check(e.id, v, view.level, now(), fresh, pr, view.today, view.week);
		if (why != null) return why;
		boolean needsOffer = e.id.equals(Rites.VOTIVE) || e.id.equals(Rites.VIGIL) || e.id.equals(Rites.TWIN);
		if (needsOffer && offerItem == null) return "Choose an offering.";
		int n = needsOffer ? offerCount : 0;
		if (needsOffer && have(offerItem) < n) return L.f("You don't carry %s %s.", n, Rites.itemLabel(offerItem, n));
		if (!canPay(e.id, needsOffer ? offerItem : null, n)) return L.f("It costs %s.", Rites.costText(e.id));
		if (e.id.equals(Rites.HASTE) && Rites.emberUntil(ember, now(), zone(), view.rollover, v.deadline) == 0) return "Pick a date before the deadline.";
		return null;
	}

	void makeTable(Gfx g, Entry e, int x, int y, int w, int bottom, float dt) {
		g.text("Name the vow:", x, y + 3, DIM, false);
		int bx = x + g.width("Name the vow: ") + 2, bw = w - (bx - x);
		boolean focused = nameInput != null && nameInput.isFocused();
		boolean hov = ui.tip(bx, y, bw, 13, "The vow's name", "Click and type. Enter when done.");
		g.rect(bx, y, bw, 13, focused ? accent() : hov ? 0xFF6A5A46 : 0xFF3A2A3C);
		g.rect(bx + 1, y + 1, bw - 2, 11, 0xFF120C14);
		nameRect = new int[]{bx + 3, y + 3, bw - 6};
		y += 17;
		g.text("How hard:", x, y + 2, DIM, false);
		int sx = x + g.width("How hard: ") + 2;
		for (int i = 1; i <= 5; i++) {
			final int gr = i;
			ui.region(sx, y, 9, 11, () -> { makeGrade = gr; Sfx.play("pop", 0.5f, 1f + gr * 0.08f); }, null, new String[]{"trivial", "easy", "medium", "hard", "epic"}[gr - 1]);
			g.text(i <= makeGrade ? "★" : "☆", sx, y + 2, i <= makeGrade ? GOLD : FAINT, false);
			sx += 9;
		}
		y += 14;
		g.text("Deadline:", x, y + 3, DIM, false);
		int dx = x + g.width("Deadline: ") + 2;
		String[] dl = {"None", "Today", "Tomorrow", "3 days", "A week"};
		for (int i = 0; i < dl.length; i++) {
			final int c = i;
			int bw2 = g.width(dl[i]) + 8;
			if (dx + bw2 > x + w) break;
			ui.button(g, dx, y, bw2, dl[i], true, () -> makeDeadline = c, "Deadline", i == 0 ? "No deadline: it can't be missed." : "By the end of that day.");
			if (makeDeadline == i) g.rect(dx, y + 14, bw2, 1, accent());
			dx += bw2 + 2;
		}
		y += 20;
		if (pilgrim()) g.text("Made with him and kept: +20 %.", x, y, GREEN, false);
		Long deadline = switch (makeDeadline) {
			case 1 -> Days.endOfDay(view.today, view.rollover, zone());
			case 2 -> Days.endOfDay(Days.addDays(view.today, 1), view.rollover, zone());
			case 3 -> Days.endOfDay(Days.addDays(view.today, 3), view.rollover, zone());
			case 4 -> Days.endOfDay(Days.addDays(view.today, 7), view.rollover, zone());
			default -> null;
		};
		String why = e.locked ? "He does each rite once a visit." : makeTitle.trim().length() < 2 ? "Give the vow a name first." : null;
		String text = Litany.mantra(view.opening, view.closing, makeTitle.isEmpty() ? "..." : makeTitle, makeGrade, Litany.deadlinePhrase(deadline, now(), zone(), view.rollover, false, null));
		mantraBox(g, x, bottom - 62, w, text, why, dt, true);
	}

	void riteTable(Gfx g, Entry e, int x, int y, int w, int bottom) {
		String kind = e.id;
		switch (kind) {
			case Rites.BURDEN, Rites.ABSOLUTION -> {
				g.text(kind.equals(Rites.BURDEN) ? "What the Collector holds:" : "Broken vows with items in the vault:", x, y, DIM, false);
				y += 11;
				int n = 0;
				for (Model.VaultInfo vi : view.vault) {
					if (kind.equals(Rites.ABSOLUTION) && vi.vow == null) continue;
					boolean done = kind.equals(Rites.ABSOLUTION) && view.absolution.containsKey("vowkeeper|" + vi.vow);
					boolean sel = vi.id.equals(target) || (vi.vow != null && vi.vow.equals(target));
					String key = kind.equals(Rites.ABSOLUTION) ? vi.vow : vi.id;
					boolean hov = ui.region(x, y, w, 11, () -> target = key, null, Litany.clean(vi.title), String.join(", ", vi.labels),
						L.f("Ransom %s Favor; lost in %s", vi.ransom, Days.span(vi.forfeit - now())));
					if (sel) g.rect(x, y, w, 11, 0xFF3A2840); else if (hov) g.rect(x, y, w, 11, 0xFF2A2030);
					g.text(g.fit((done ? L.t("(absolved) ") : "") + Litany.clean(vi.title) + ": " + String.join(", ", vi.labels), w - 50), x + 3, y + 2, done ? FAINT : PARCH, false);
					g.textRight(vi.ransom + " F", x + w - 3, y + 2, GOLD, false);
					y += 12;
					if (++n >= 7) break;
				}
				if (n == 0) g.text("Nothing.", x + 3, y, FAINT, false);
			}
			case Rites.OMEN -> {
				g.text("This week's unfinished trials:", x, y, DIM, false);
				y += 11;
				for (Model.TrialInfo t : view.trials) {
					boolean sel = t.id.equals(target);
					boolean hov = ui.region(x, y, w, 11, () -> target = t.id, null, t.text, L.f("%s of %s", t.progress, t.goal));
					if (sel) g.rect(x, y, w, 11, 0xFF3A2840); else if (hov) g.rect(x, y, w, 11, 0xFF2A2030);
					g.text(g.fit(t.text + "  (" + t.progress + "/" + t.goal + ")", w - 6), x + 3, y + 2, PARCH, false);
					y += 12;
				}
				if (view.trials.isEmpty()) g.text("None.", x + 3, y, FAINT, false);
			}
			case Rites.WAXASH -> {
				int maxWax = Rites.waxForAsh(3, view.debt, 0);
				g.text(L.f("Your Debt: %s.  Wax: %s.", view.debt, have(Rites.WAX)), x, y, DIM, false);
				y += 13;
				g.text(L.f("Burn %s Veiled Wax for %s Debt", waxCount, waxCount * 10), x, y + 3, PARCH, false);
				int bx = x + g.width(L.f("Burn %s Veiled Wax for %s Debt", 3, 30)) + 8;
				ui.button(g, bx, y, 14, "-", waxCount > 1, () -> waxCount--);
				ui.button(g, bx + 16, y, 14, "+", waxCount < Math.max(1, maxWax), () -> waxCount++);
			}
			case Rites.FRAGMENT -> g.wrapText("He whispers a line you haven't heard before. It becomes part of your Litany.", x, y, w, DIM, false);
			case Rites.GIFT -> g.wrapText("If you kept a vow today, he leaves an Uncommon Cache in your book.", x, y, w, DIM, false);
			default -> { }
		}
		boolean needsTarget = kind.equals(Rites.BURDEN) || kind.equals(Rites.ABSOLUTION) || kind.equals(Rites.OMEN);
		String why = e.locked ? "He does each rite once a visit." : needsTarget && target == null ? "Pick one first." : null;
		if (kind.equals(Rites.OMEN) && have(Rites.WAX) < 2) why = "An Omen costs 2 Veiled Wax.";
		if (kind.equals(Rites.ABSOLUTION) && (have(Rites.WAX) < 1 || have(Rites.CANDLE) < 2)) why = L.f("It costs %s.", Rites.costText(Rites.ABSOLUTION));
		if (kind.equals(Rites.WAXASH) && have(Rites.WAX) < waxCount) why = L.f("You need %s Veiled Wax.", waxCount);
		if (why != null) g.text(g.fit(why, w), x, bottom - 34, RED, false);
		final String fwhy = why;
		ui.button(g, x, bottom - 20, 80, "Perform", why == null, () -> {
			Net.RiteArgs a = new Net.RiteArgs();
			a.kind = kind; a.target = target; a.count = waxCount;
			send("rite", GSON.toJson(a), 0);
			flash();
		}, e.label, fwhy == null ? "Do it now." : fwhy);
	}

	// ------------------------------------------------------------------ the mantra

	void resetChant() {
		chant = 0;
		typed = "";
		lastWord = -1;
		if (mantraInput != null) mantraInput.setValue("");
	}

	boolean canType() { return pilgrim() || view.level >= 2; }

	/**
	 * The mantra: words light up as you chant (hold the button or Space, about four words a second; letting go
	 * pauses) or as you type it yourself (case and punctuation don't matter).
	 */
	void mantraBox(Gfx g, int x, int y, int w, String text, String why, float dt, boolean allowTyping) {
		int tier = Math.max(Litany.tier(view.opening), Litany.tier(view.closing));
		int power = Litany.power(view.opening, view.closing);
		int glow = TIER_COL[tier] == 0 ? accent() : TIER_COL[tier];
		g.rect(x, y, w, 58, 0xFF140E16);
		g.outline(x, y, w, 58, tier >= 3 ? Gfx.withAlpha(glow & 0xFFFFFF, 150) : 0xFF3A2A3C);
		// one line above the box, used by exactly one message at a time (so nothing overlaps)
		String note = why != null ? why : power > 0 ? L.f("%s lines: +%s %% on top of the candle", Litany.tierName(tier), power) : null;
		if (note != null) {
			g.rect(x, y - 11, w, 10, 0xFF1A1420);
			g.text(g.fit(note, w - 4), x + 2, y - 10, why != null ? RED : glow, false);
		}
		if (text == null) { g.text("YOUR MANTRA", x + 4, y + 4, FAINT, false); return; }
		List<String> words = Litany.words(text);
		boolean typingNow = typing && allowTyping && canType();
		float progress;
		int matched = 0;
		if (typingNow) {
			int total = Math.max(1, Litany.normalize(text).length());
			matched = Litany.typedProgress(typed, text);
			progress = matched / (float) total;
		} else {
			boolean held = (holdMouse || holdKey) && why == null;
			if (held) chant = Math.min(1f, chant + dt * 4f / Math.max(1, words.size()));
			progress = chant;
		}
		// how many words are lit: by time when chanting, by matched letters when typing
		int lit;
		if (typingNow) {
			lit = 0;
			int sum = 0;
			for (String wd : words) {
				int n = Litany.normalize(wd).length();
				if (sum + n <= matched) { lit++; sum += n; } else break;
			}
		} else lit = (int) Math.floor(progress * words.size() + 1e-4);
		if (lit != lastWord && lit > 0 && lit <= words.size()) {
			lastWord = lit;
			// heavier lines sound deeper and louder
			Sfx.play("chant", 0.25f + 0.08f * tier, 0.8f + 0.5f * progress - 0.09f * tier);
			if (tier >= 3 && lit % 4 == 0) Sfx.play("bell", 0.15f + 0.1f * (tier - 3), 0.6f);
		}
		// the whole mantra must fit in the box: shrink the text until it does
		int areaW = w - 8, areaH = 36;
		float sc = 1f;
		for (float tryS : new float[]{1f, 0.85f, 0.75f, 0.66f, 0.58f, 0.5f}) {
			sc = tryS;
			float tx = 0;
			int lines = 1;
			for (String wd : words) {
				float ww = g.width(wd) * sc, sp = g.width(" ") * sc;
				if (tx > 0 && tx + ww > areaW) { lines++; tx = 0; }
				tx += ww + sp;
			}
			if (lines * 10 * sc <= areaH) break;
		}
		float tx = x + 4, ty = y + 4;
		for (int i = 0; i < words.size(); i++) {
			String wd = words.get(i);
			float ww = g.width(wd) * sc;
			if (tx > x + 4 && tx + ww > x + 4 + areaW) { tx = x + 4; ty += 10 * sc; }
			int col = i < lit ? glow : i == lit && progress > 0 ? PARCH : FAINT;
			// the word being spoken trembles under Graven and Dread lines
			float jx = 0, jy = 0;
			if (tier >= 3 && progress > 0 && progress < 1 && (i == lit || (tier >= 4 && i == lit - 1))) {
				long t = System.currentTimeMillis() / 45;
				jx = ((t * 7 + i * 13) % 3 - 1) * 0.5f * (tier - 2);
				jy = ((t * 5 + i * 11) % 3 - 1) * 0.5f * (tier - 2);
			}
			g.textScaled(wd, tx + jx, ty + jy, sc, col, false);
			tx += ww + g.width(" ") * sc;
		}
		int by = y + 42;
		chantBx = x + 4; chantBy = by; chantBw = 74;
		boolean canTypeHere = allowTyping && canType();
		if (typingNow) {
			// what you've typed, with a caret; red from the first wrong letter
			int boxX = x + 4, boxW = w - 8 - (canTypeHere ? 62 : 0);
			g.rect(boxX, by, boxW, 13, 0xFF0C080E);
			g.outline(boxX, by, boxW, 13, accent());
			boolean wrong = Litany.normalize(typed).length() > matched;
			mantraInput.setTextColor(wrong ? RED : PARCH);
			mantraRect = new int[]{boxX + 3, by + 3, boxW - 6};
			if (wrong) {
				g.rect(x, y - 11, w, 10, 0xFF1A1420);
				g.text(g.fit("Wrong letter: press Backspace", w - 4), x + 2, y - 10, RED, false);
			}
			ui.tip(boxX, by, boxW, 13, "Speak it yourself", "Type the mantra exactly as it stands above, from the first word. Case, spaces and punctuation don't matter.",
				"Backspace fixes a wrong letter. When the last word lights up, the rite is done.");
		} else {
			boolean enabled = why == null;
			boolean hov = ui.region(chantBx, by, chantBw, 13, null, null, "Chant", "Hold this (or Space) to chant. Letting go pauses.");
			boolean down = (holdMouse || holdKey) && enabled;
			g.rect(chantBx, by, chantBw, 13, enabled ? accent() : 0xFF4A4038);
			g.rect(chantBx + 1, by + 1, chantBw - 2, 11, down ? 0xFF4A3A20 : hov && enabled ? 0xFF3A3020 : 0xFF241C14);
			g.textCentered("HOLD TO CHANT", chantBx + chantBw / 2, by + 3, enabled ? accent() : FAINT, false);
			int barX = chantBx + chantBw + 6, barW = w - (barX - x) - (canTypeHere ? 62 : 6);
			g.bar(barX, by + 4, barW, 6, progress, accent(), 0xFF0C080E);
		}
		if (canTypeHere) {
			ui.button(g, x + w - 58, by, 54, typing ? "Chant" : "Type it", true, () -> { typing = !typing; resetChant(); },
				typing ? "Chant instead" : "Speak it yourself", "Type the mantra yourself. If the vow is kept, it pays 5 % more. Case, spaces and punctuation don't matter.");
		} else if (allowTyping) {
			ui.tip(x + w - 58, by, 54, 13, "Speak it yourself", "From Cantor on, you can type the mantra yourself (+5 % if the vow is kept).");
		}
		if (progress >= 1f && why == null) fire(typingNow);
	}

	void fire(boolean typedIt) {
		Entry e = current();
		Model.Vow v = selected();
		if (e != null) {
			Net.RiteArgs a = new Net.RiteArgs();
			a.kind = e.id; a.typed = typedIt;
			switch (e.flow) {
				case "kindle" -> { if (v == null) { resetChant(); return; } a.vow = v.id; a.source = v.source; send("kindle", GSON.toJson(a), 0); }
				case "pledge" -> {
					if (v == null) { resetChant(); return; }
					a.vow = v.id; a.source = v.source; a.item = offerItem; a.count = offerCount; a.ember = ember;
					send("pledge", GSON.toJson(a), 0);
				}
				case "make" -> {
					a.title = makeTitle; a.grade = makeGrade; a.deadline = makeDeadline;
					send("make", GSON.toJson(a), 0);
					makeTitle = "";
					if (nameInput != null) nameInput.setValue("");
				}
				default -> { }
			}
			Sfx.play("seal", 0.8f, 1f);
		}
		Sfx.play("bell", 0.6f, pilgrim() ? 0.8f : 1.2f);
		flash();
		resetChant();
		holdMouse = false;
		holdKey = false;
		typing = false;
	}

	void flash() { flashUntil = System.currentTimeMillis() + 600 + 250L * Math.max(Litany.tier(view.opening), Litany.tier(view.closing)); }

	/** the colour of lit words per Litany tier (0 = the figure's own accent) */
	static final int[] TIER_COL = {0, 0xFFFFE9A8, 0xFFFFA040, 0xFF7FE8F0, 0xFFFF5A7A};

	// ------------------------------------------------------------------ the Wares tab

	void wares(Gfx g) {
		int x = px + 12, y = py + 54, w = pw - 24;
		g.text(L.f("Emeralds: %s", have(Rites.EMERALD)), x, y, PARCH, false);
		y += 14;
		for (Model.Ware wr : view.wares) {
			boolean locked = !pilgrim() && view.level < wr.level;
			g.rect(x, y, w, 22, panel());
			g.item(wr.item, x + 3, y + 3);
			g.text(wr.count + " " + L.t(wr.label), x + 24, y + 3, locked ? FAINT : PARCH, false);
			g.text(locked ? L.f("from %s", Rites.title(wr.level)) : L.f(wr.price == 1 ? "%s emerald" : "%s emeralds", wr.price), x + 24, y + 12, locked ? FAINT : DIM, false);
			ui.button(g, x + w - 52, y + 4, 48, "Buy", !locked && have(Rites.EMERALD) >= wr.price, () -> send("buy", wr.id, 0),
				L.f("Buy %s %s", wr.count, L.t(wr.label)), locked ? L.f("He sells it from %s on.", Rites.title(wr.level)) : L.f(wr.price == 1 ? "For %s emerald." : "For %s emeralds.", wr.price));
			y += 25;
			if (y > py + ph - 28) break;
		}
	}

	// ------------------------------------------------------------------ the Litany tab

	void litany(Gfx g) {
		int x = px + 12, y = py + 54, w = pw - 24;
		String[][] kinds = {{"o", "Openings"}, {"c", "Closings"}};
		int bx = x;
		for (String[] k : kinds) {
			int bw = g.width(k[1]) + 12;
			ui.button(g, bx, y, bw, (litanyKind.equals(k[0]) ? "> " : "") + k[1], true, () -> litanyKind = k[0], k[1], "The first and the last line of your mantra.");
			bx += bw + 4;
		}
		g.textRight(L.f("%s of 48 lines", view.fragments.size()), x + w, y + 3, DIM, false);
		y += 18;
		var all = litanyKind.equals("o") ? Litany.OPENINGS : Litany.CLOSINGS;
		String cur = litanyKind.equals("o") ? view.opening : view.closing;
		int col = 0, row = 0, cw = (w - 6) / 2;
		for (var en : all.entrySet()) {
			boolean owned = view.fragments.contains(en.getKey());
			boolean sel = en.getKey().equals(cur);
			int tier = Litany.tier(en.getKey()), bonus = Litany.bonus(en.getKey());
			int tcol = TIER_COL[tier] == 0 ? PARCH : TIER_COL[tier];
			String rank = bonus > 0 ? L.f("%s line: +%s %% on a kept, kindled vow", Litany.tierName(tier), bonus) : L.f("%s line: no extra bonus", Litany.tierName(tier));
			int cx = x + col * (cw + 6), cy = y + row * 11;
			boolean hov = ui.region(cx, cy, cw, 11, owned ? () -> { send("litany", en.getKey(), 0); Sfx.play("page", 0.5f, 1.1f); } : null, null,
				owned ? Litany.text(en.getKey()) : "Not known yet", rank,
				owned ? (sel ? "In use" : "Click to use it") : "Lines come in this order, one by one: 2 with each Votary rank, 1 with each visit of the Pilgrim.");
			if (sel) g.rect(cx, cy, cw, 11, 0xFF3A2840); else if (hov && owned) g.rect(cx, cy, cw, 11, 0xFF2A2030);
			String tag = bonus > 0 ? "+" + bonus + "%" : "";
			int tw = tag.isEmpty() ? 0 : g.width(tag) + 4;
			g.text(g.fit(owned ? Litany.text(en.getKey()) : ". . .  " + Litany.tierName(tier), cw - 6 - tw), cx + 3, cy + 2, sel ? accent() : owned ? tcol : FAINT, false);
			if (!tag.isEmpty()) g.textRight(tag, cx + cw - 2, cy + 2, owned ? tcol : FAINT, false);
			if (++row >= 12) { row = 0; col++; }
		}
		y += 12 * 11 + 6;
		int power = Litany.power(view.opening, view.closing);
		g.text("YOUR MANTRA", x, y, DIM, false);
		g.textRight(L.f("Your lines add +%s %% to every kindled vow", power), x + w, y, power > 0 ? GOLD : DIM, false);
		y += 11;
		List<String> lines = g.wrap(Litany.mantra(view.opening, view.closing, L.t("your vow"), 3, net.veiled.core.Story.get().lang().when.getOrDefault("tomorrow", "")), w);
		for (int i = 0; i < lines.size() && y + 9 <= py + ph - 4; i++) { g.text(lines.get(i), x, y, accent(), false); y += 9; }
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		if ("rites".equals(tab) && mx >= chantBx && mx < chantBx + chantBw && my >= chantBy && my < chantBy + 13) {
			holdMouse = true;
			return true;
		}
		boolean right = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
		if (ui.click(mx, my, right)) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		holdMouse = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		vowScroll = Math.max(0, Math.min(vowMax, vowScroll - (int) Math.round(scrollY * 11)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE) return super.keyPressed(event);
		if (typingInBox()) {
			// Enter leaves the name box; everything else goes to the focused text box
			if (key == InputConstants.KEY_RETURN && nameInput.isFocused()) { nameInput.setFocused(false); setFocused(null); return true; }
			super.keyPressed(event);
			return true;
		}
		if (key == InputConstants.KEY_SPACE) { holdKey = true; return true; }
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (event.key() == InputConstants.KEY_SPACE) holdKey = false;
		return super.keyReleased(event);
	}

	@Override
	public void removed() {
		if (OPEN == this) OPEN = null;
		super.removed();
	}

	@Override
	public void onClose() {
		send("close_screen", "", 0);
		Sfx.play("page", 0.5f, 0.8f);
		super.onClose();
	}
}
