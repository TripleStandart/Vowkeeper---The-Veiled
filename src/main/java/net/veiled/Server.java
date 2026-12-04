package net.veiled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.veiled.api.VowSource;
import net.veiled.core.Days;
import net.veiled.core.L;
import net.veiled.core.Litany;
import net.veiled.core.Model;
import net.veiled.core.Rites;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Opening the rite screen and everything the player does in it. */
public final class Server {
	private Server() {}

	/** an open rite screen: who it's with */
	static final class Session {
		String mode;
		Entity entity;
		/** the Votary's UUID (null with the Pilgrim) */
		String votary;
		/** the altar the Votary works at */
		BlockPos altar;
		String altarDim;
	}

	static final Map<UUID, Session> SESSIONS = new HashMap<>();

	// ------------------------------------------------------------------ the figure stands still while you talk to it

	static final net.minecraft.resources.Identifier STILL = Compat.id("still_for_rite");

	/**
	 * Every tick: each figure someone is talking to stands still and faces them (so a long typed mantra can't end with
	 * the figure wandered off), and a figure nobody talks to any more walks on again.
	 */
	static void holdFigures() {
		java.util.Set<Entity> talking = new java.util.HashSet<>();
		for (var e : SESSIONS.entrySet()) {
			Session s = e.getValue();
			if (s.entity == null || !s.entity.isAlive()) continue;
			talking.add(s.entity);
			if (s.entity instanceof net.minecraft.world.entity.Mob m) {
				m.getNavigation().stop();
				var speed = m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
				if (speed != null && speed.getModifier(STILL) == null)
					speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(STILL, -1.0,
						net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
				ServerPlayer p = m.level().getServer() == null ? null : m.level().getServer().getPlayerList().getPlayer(e.getKey());
				if (p != null) m.getLookControl().setLookAt(p, 30f, 30f);
				HELD.add(m);
			}
		}
		for (var it = HELD.iterator(); it.hasNext(); ) {
			var m = it.next();
			if (talking.contains(m) && m.isAlive()) continue;
			var speed = m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
			if (speed != null) speed.removeModifier(STILL);
			it.remove();
		}
	}

	static final java.util.Set<net.minecraft.world.entity.Mob> HELD = new java.util.HashSet<>();

	static ZoneId zone() { return ZoneId.systemDefault(); }

	static String today() { return Days.dayKey(System.currentTimeMillis(), Store.cfg.dayRolloverHour, zone()); }

	static String key(String source, String id) { return source + "|" + id; }

	// ------------------------------------------------------------------ opening

	public static void openVotary(ServerPlayer p, Villager v) {
		L.use(Compat.lang(p));
		try { openVotary0(p, v); } finally { L.clear(); }
	}

	static void openVotary0(ServerPlayer p, Villager v) {
		Session s = new Session();
		s.mode = "votary";
		s.entity = v;
		s.votary = v.getUUID().toString();
		s.altar = Compat.jobSite(v).orElse(null);
		s.altarDim = Compat.dimId(Compat.level(p));
		// the villager's badge follows his Devotion
		Compat.setVillagerLevel(v, Rites.level(votary(s.votary).devotion));
		SESSIONS.put(p.getUUID(), s);
		send(p, true);
		Compat.sound(Compat.level(p), v.getX(), v.getY(), v.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 0.7f);
	}

	public static void openPilgrim(ServerPlayer p, Pilgrim pg) {
		L.use(Compat.lang(p));
		try { openPilgrim0(p, pg); } finally { L.clear(); }
	}

	static void openPilgrim0(ServerPlayer p, Pilgrim pg) {
		Model.PlayerRites pr = Store.rites(p.getUUID());
		if (pr.visit == null || pr.visit.gone || !pg.getUUID().toString().equals(pr.visit.entity)) {
			Compat.actionBar(p, "The hooded figure does not turn to you. He has come for someone else.", 0x9A8F74);
			return;
		}
		Session s = new Session();
		s.mode = "pilgrim";
		s.entity = pg;
		SESSIONS.put(p.getUUID(), s);
		send(p, true);
		Compat.sound(Compat.level(p), pg.getX(), pg.getY(), pg.getZ(), SoundEvents.BELL_RESONATE, 0.5f, 1.4f);
	}

	static Model.Votary votary(String uuid) {
		return Store.world().votaries.computeIfAbsent(uuid, k -> new Model.Votary());
	}

	static int rank(Session s) {
		if (s == null) return 0;
		return "votary".equals(s.mode) ? Rites.level(votary(s.votary).devotion) : 5;
	}

	public static void send(ServerPlayer p) { send(p, false); }

	static void send(ServerPlayer p, boolean open) {
		String json = viewJson(p, open);
		if (json == null) return;
		if (json.length() > Net.MAX_VIEW) {
			// never send something the connection can't carry (that would throw the player out of the world)
			Veiled.LOG.error("The rite screen for {} is too big to send ({} characters)", p.getName().getString(), json.length());
			deny(p, "Too many vows to show here at once.");
			return;
		}
		ServerPlayNetworking.send(p, new Net.Open(json));
	}

	/** players whose client already has the current story and candle settings (they're only sent once per login and change) */
	static final java.util.Map<java.util.UUID, Integer> WORDS_SENT = new java.util.concurrent.ConcurrentHashMap<>();

	/** what the rite screen is sent (public for the in-game test, which packs it like a server would) */
	public static String viewJson(ServerPlayer p, boolean open) {
		Session s = SESSIONS.get(p.getUUID());
		if (s == null) return null;
		Model.View v = view(p, s);
		v.open = open;
		if (open && !Integer.valueOf(Store.wordsVersion).equals(WORDS_SENT.get(p.getUUID()))) {
			v.story = net.veiled.core.Story.get();
			v.boons = net.veiled.core.Boons.get();
			WORDS_SENT.put(p.getUUID(), Store.wordsVersion);
		}
		return Store.GSON.toJson(v);
	}

	static Model.View view(ServerPlayer p, Session s) {
		Model.PlayerRites pr = Store.rites(p.getUUID());
		Model.View v = new Model.View();
		long now = System.currentTimeMillis();
		String today = today();
		v.mode = s.mode;
		v.entity = s.entity.getId();
		v.now = now;
		v.today = today;
		v.week = Days.weekKey(today);
		v.rollover = Store.cfg.dayRolloverHour;
		v.zoneOffsetMin = zone().getRules().getOffset(java.time.Instant.ofEpochMilli(now)).getTotalSeconds() / 60;
		if ("votary".equals(s.mode)) {
			v.devotion = votary(s.votary).devotion;
			v.level = Rites.level(v.devotion);
			v.nextAt = Rites.nextAt(v.level);
			int lim = Rites.bindLimit(v.level);
			v.bindsLeft = lim == Integer.MAX_VALUE ? -1 : Math.max(0, lim - pr.bindsToday(today));
			v.wares = new ArrayList<>(Rites.VOTARY_WARES);
		} else {
			v.level = 5;
			Model.Visit vis = pr.visit;
			if (vis != null) {
				v.bindsLeft = vis.bindsLeft;
				v.leaveAt = vis.leave;
				v.departing = vis.vowTaken;
				v.offers = new ArrayList<>(vis.offers);
				v.used = new ArrayList<>(vis.used);
				v.wares = new ArrayList<>(Rites.PILGRIM_WARES);
				v.wares.add(Rites.CURIOS.get((int) Math.floorMod(vis.arrive / 1000, Rites.CURIOS.size())));
			}
		}
		for (Model.Vow vow : Sources.vows(p)) {
			String k = key(vow.source, vow.id);
			Model.Kindled kd = pr.kindled.get(k);
			vow.bound = kd != null && "open".equals(kd.state);
			Model.Pledge pl = pr.pledges.get(k);
			vow.pledged = pl != null && "open".equals(pl.state);
			v.vows.add(vow);
		}
		for (var e : pr.kindled.entrySet()) if ("open".equals(e.getValue().state)) v.kindled.put(e.getKey(), e.getValue());
		ItemStack held = p.getMainHandItem();
		if (CandleLedger.isCandle(held)) {
			CandleData d = CandleLedger.data(held);
			v.heldLevel = Math.max(1, d.level());
			v.heldKindled = d.kindled();
			var name = held.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
			v.heldName = name == null ? null : name.getString();
		}
		for (var e : pr.pledges.entrySet()) if ("open".equals(e.getValue().state)) v.pledges.put(e.getKey(), e.getValue());
		v.opening = pr.opening;
		v.closing = pr.closing;
		v.fragments = new ArrayList<>(pr.fragments);
		Set<String> items = new LinkedHashSet<>(List.of(Rites.WAX, Rites.CANDLE, Rites.ECHO_SHARD, Rites.EMERALD));
		for (int t = 0; t <= 3; t++) {
			for (Rites.Offer o : Rites.votiveOptions(t)) items.add(o.item());
			for (Rites.Offer o : Rites.twinCaps(t)) items.add(o.item());
		}
		for (String id : items) v.have.put(id, Compat.count(p, id));
		VowSource led = Sources.ledger();
		if (led != null) {
			v.vault = led.vault(p);
			v.trials = led.trials(p);
			v.debt = led.debt(p);
			v.fresh = led.fresh(p);
		}
		v.sources = Sources.any();
		v.canCreate = Sources.canCreate();
		v.twinDay = pr.twinDay;
		v.echoWeek = pr.echoWeek;
		v.absolution = new java.util.LinkedHashMap<>(pr.absolution);
		return v;
	}

	// ------------------------------------------------------------------ feedback

	static void note(ServerPlayer p, String text, int argb, String icon) {
		text = L.t(text);
		VowSource led = Sources.ledger();
		if (led == null || !led.toast(p, text, argb, icon)) Compat.actionBar(p, text, argb & 0xFFFFFF);
	}

	static void deny(ServerPlayer p, String why) {
		Compat.sound(Compat.level(p), p.getX(), p.getY(), p.getZ(), SoundEvents.VILLAGER_NO, 0.5f, 0.6f);
		if (why != null) Compat.actionBar(p, L.t(why), 0xEF7A68);
	}

	static void ritual(ServerPlayer p, Session s, boolean big) {
		ServerLevel level = Compat.level(p);
		// the heavier the Litany lines, the louder the rite
		Model.PlayerRites lit = Store.rites(p.getUUID());
		int tier = Math.max(Litany.tier(lit.opening), Litany.tier(lit.closing));
		if (tier >= 1) Compat.particles(level, ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.2, p.getZ(), 20 * tier, 0.9, 1.0);
		if (tier >= 2) Compat.particles(level, ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.2, p.getZ(), 6 * tier, 0.7, 0.02);
		if (tier >= 3) {
			Compat.particles(level, ParticleTypes.SOUL, p.getX(), p.getY() + 1.0, p.getZ(), 10, 0.8, 0.04);
			Compat.sound(level, p.getX(), p.getY(), p.getZ(), SoundEvents.BELL_RESONATE, 1.0f, 0.6f);
		}
		if (tier >= 4) {
			Compat.particles(level, ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 0.3, p.getZ(), 24, 1.2, 0.01);
			Compat.particles(level, ParticleTypes.END_ROD, p.getX(), p.getY() + 1.5, p.getZ(), 30, 0.2, 0.25);
			Compat.sound(level, p.getX(), p.getY(), p.getZ(), SoundEvents.BELL_BLOCK, 2.0f, 0.5f);
			Compat.sound(level, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, 0.5f, 0.5f);
		}
		Compat.particles(level, ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.2, p.getZ(), big ? 40 : 20, 0.6, 0.6);
		if (s != null && s.entity != null) {
			Compat.particles(level, "pilgrim".equals(s.mode) ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.WAX_ON,
				s.entity.getX(), s.entity.getY() + 1.6, s.entity.getZ(), big ? 16 : 8, 0.4, 0.02);
		}
		if (s != null && s.altar != null) {
			Compat.particles(level, ParticleTypes.ENCHANT, s.altar.getX() + 0.5, s.altar.getY() + 1.2, s.altar.getZ() + 0.5, 30, 0.3, 0.8);
		}
		Compat.sound(level, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 0.6f);
		if (big) Compat.sound(level, p.getX(), p.getY(), p.getZ(), SoundEvents.BELL_RESONATE, 0.6f, 1.2f);
	}

	// ------------------------------------------------------------------ actions

	public static void act(ServerPlayer p, Net.Act a) {
		L.use(Compat.lang(p));
		try { act0(p, a); } finally { L.clear(); }
	}

	static void act0(ServerPlayer p, Net.Act a) {
		Session s = SESSIONS.get(p.getUUID());
		if (a.action().equals("close_screen")) { SESSIONS.remove(p.getUUID()); return; }
		if (a.action().equals("mend")) { Mending.offer(p, a.num()); return; }
		if (a.action().equals("mend_cancel")) { Mending.OPEN.remove(p.getUUID()); return; }
		if (s == null) return;
		if (s.entity == null || !s.entity.isAlive() || s.entity.level() != p.level() || s.entity.distanceToSqr(p) > 16 * 16) {
			SESSIONS.remove(p.getUUID());
			deny(p, "You've walked too far away.");
			return;
		}
		Model.PlayerRites pr = Store.rites(p.getUUID());
		try {
			switch (a.action()) {
				case "refresh" -> { }
				case "grade" -> {
					String[] sv = a.arg().split("\\|", 2);
					VowSource src = Sources.get(sv[0]);
					if (src != null && sv.length == 2) src.setGrade(p, sv[1], a.num()); // the screen is refreshed below
				}
				case "kindle" -> kindle(p, s, pr, args(a.arg()));
				case "pledge" -> pledge(p, s, pr, args(a.arg()));
				case "litany" -> litany(p, pr, a.arg());
				case "buy" -> buy(p, s, pr, a.arg());
				case "rite" -> rite(p, s, pr, args(a.arg()));
				case "make" -> make(p, s, pr, args(a.arg()));
				case "farewell" -> {
					if ("pilgrim".equals(s.mode) && s.entity instanceof Pilgrim pg) {
						SESSIONS.remove(p.getUUID());
						Upkeep.vanish(pg, false);
						return;
					}
				}
				default -> { }
			}
		} catch (Exception e) {
			Veiled.LOG.error("Rite action {} failed", a.action(), e);
			deny(p, "Something went wrong (details in the log).");
		}
		Store.dirty(p.getUUID());
		send(p);
	}

	static Net.RiteArgs args(String json) {
		Net.RiteArgs r = Store.GSON.fromJson(json, Net.RiteArgs.class);
		return r == null ? new Net.RiteArgs() : r;
	}

	static int bindsLeft(Session s, Model.PlayerRites pr) {
		if ("pilgrim".equals(s.mode)) return pr.visit == null ? 0 : pr.visit.bindsLeft;
		int lim = Rites.bindLimit(rank(s));
		return lim == Integer.MAX_VALUE ? 99 : lim - pr.bindsToday(today());
	}

	/** kindles the vow into the candle in the player's main hand; null when there's no blank candle there */
	static Model.Kindled newKindled(ServerPlayer p, Session s, Model.PlayerRites pr, Model.Vow v, boolean typed, boolean rain) {
		String id = CandleLedger.kindle(p, v);
		if (id == null) return null;
		Model.Kindled k = new Model.Kindled();
		k.candle = id; k.vow = v.id; k.source = v.source; k.title = Litany.clean(v.title); k.grade = v.grade;
		k.habit = v.habit; k.roundStart = v.roundStart; k.roundEnd = v.roundEnd;
		k.level = CandleLedger.state(id).level;
		k.at = System.currentTimeMillis(); k.typed = typed; k.rain = rain; k.deadline = v.deadline;
		k.power = Litany.power(pr.opening, pr.closing);
		k.votary = "votary".equals(s.mode) ? s.votary : null;
		pr.kindled.put(key(v.source, v.id), k);
		return k;
	}

	static void kindle(ServerPlayer p, Session s, Model.PlayerRites pr, Net.RiteArgs r) {
		Model.Vow v = Sources.find(p, r.source, r.vow);
		ItemStack held = p.getMainHandItem();
		boolean candle = CandleLedger.isCandle(held);
		String why = Rites.checkKindle(v, pr, bindsLeft(s, pr), candle ? Math.max(1, CandleLedger.data(held).level()) : 0, candle && CandleLedger.data(held).kindled());
		if (why != null) { deny(p, why); return; }
		Model.Kindled b = newKindled(p, s, pr, v, r.typed, false);
		if (b == null) { deny(p, "Hold a Vow Candle in your hand to kindle a vow."); return; }
		String today = today();
		if (!today.equals(pr.bindDay)) { pr.bindDay = today; pr.bindCount = 0; }
		if ("pilgrim".equals(s.mode)) { pr.visit.bindsLeft--; pr.visit.vowTaken = true; } else pr.bindCount++;
		addDevotion(p, s.votary, Rites.DEV_BIND);
		ritual(p, s, false);
		note(p, L.f("Kindled: %s  -  place the candle on a Vow Altar", b.title), 0xFFFFD86A, "vowkeeper_veiled:vow_candle");
	}

	static void pledge(ServerPlayer p, Session s, Model.PlayerRites pr, Net.RiteArgs r) {
		String kind = r.kind == null ? "" : r.kind;
		boolean fromPilgrim = "pilgrim".equals(s.mode);
		if (fromPilgrim) {
			if (pr.visit == null || !pr.visit.offers.contains(kind)) { deny(p, net.veiled.core.Story.line("pilgrimNoOffer", "He doesn't offer that tonight.")); return; }
			if (pr.visit.used.contains(kind)) { deny(p, "Each of his rites can be done once a visit."); return; }
		}
		Model.Vow v = Sources.find(p, r.source, r.vow);
		String today = today(), week = Days.weekKey(today);
		long now = System.currentTimeMillis();
		String why = Rites.check(kind, v, rank(s), now, Sources.fresh(p, r.source), pr, today, week);
		if (why != null) {
			if (why.startsWith("Waiting")) { VowSource src = Sources.get(r.source); if (src != null) src.wantSync(p); }
			deny(p, why);
			return;
		}
		// the offering
		List<String> items = new ArrayList<>();
		String cls = null;
		int tier = Rites.tier(v.weight);
		switch (kind) {
			case Rites.VOTIVE, Rites.VIGIL -> {
				Rites.Offer o = Rites.findOffer(Rites.votiveOptions(tier), r.item);
				if (o == null) { deny(p, "This vow asks for a different offering."); return; }
				items.add(o.item() + " " + o.count());
				cls = Rites.offerClass(o.item());
			}
			case Rites.TWIN -> {
				Rites.Offer cap = Rites.findOffer(Rites.twinCaps(tier), r.item);
				if (cap == null) { deny(p, "That can't be twinned on this vow."); return; }
				int n = Math.max(1, Math.min(cap.count(), r.count));
				items.add(cap.item() + " " + n);
			}
			default -> { }
		}
		for (String it : items) {
			String[] a = Compat.split(it);
			if (Compat.count(p, a[0]) < Integer.parseInt(a[1])) { deny(p, L.f("You don't carry %s %s.", a[1], Rites.itemLabel(a[0], Integer.parseInt(a[1])))); return; }
		}
		// the cost: the first way the player can afford
		List<Rites.Cost> way = null;
		for (List<Rites.Cost> w : Rites.costs(kind)) {
			boolean ok = true;
			for (Rites.Cost c : w) {
				int need = c.count();
				for (String it : items) { String[] a = Compat.split(it); if (a[0].equals(c.item())) need += Integer.parseInt(a[1]); }
				if (Compat.count(p, c.item()) < need) ok = false;
			}
			if (ok) { way = w; break; }
		}
		if (way == null) { deny(p, L.f("It costs %s.", Rites.costText(kind))); return; }
		long ember = 0;
		if (kind.equals(Rites.HASTE)) {
			ember = Rites.emberUntil(r.ember, now, zone(), Store.cfg.dayRolloverHour, v.deadline);
			if (ember == 0) { deny(p, "That date isn't before the deadline. Pick a sooner one."); return; }
		}
		for (String it : items) { String[] a = Compat.split(it); Compat.take(p, a[0], Integer.parseInt(a[1])); }
		List<String> paid = new ArrayList<>();
		for (Rites.Cost c : way) { Compat.take(p, c.item(), c.count()); paid.add(c.item() + " " + c.count()); }

		Model.Pledge pl = new Model.Pledge();
		pl.vow = v.id; pl.source = v.source; pl.kind = kind; pl.title = Litany.clean(v.title); pl.grade = v.grade;
		pl.at = now; pl.weight = v.weight; pl.penalty = v.penalty; pl.items = items; pl.offerClass = cls; pl.emberUntil = ember;
		pl.paid = paid; pl.fromPilgrim = fromPilgrim; pl.votary = fromPilgrim ? null : s.votary;
		if (kind.equals(Rites.VIGIL)) { pl.startDay = today; pl.habitReward = v.reward; }
		String k = key(v.source, v.id);
		pr.pledges.put(k, pl);
		if (kind.equals(Rites.TWIN)) pr.twinDay = today;
		if (kind.equals(Rites.ECHO)) pr.echoWeek = week;
		if (fromPilgrim) { pr.visit.used.add(kind); pr.visit.vowTaken = true; }
		addDevotion(p, s.votary, Rites.DEV_BIND);
		ritual(p, s, true);
		note(p, L.f("Sealed: %s on %s", Rites.label(kind), pl.title), 0xFFC58CFF, "vowkeeper_veiled:veiled_wax");
	}

	static void litany(ServerPlayer p, Model.PlayerRites pr, String id) {
		if (id == null || !pr.fragments.contains(id)) return;
		if (id.startsWith("o")) pr.opening = id; else pr.closing = id;
		Compat.sound(Compat.level(p), p.getX(), p.getY(), p.getZ(), SoundEvents.BOOK_PAGE_TURN, 0.8f, 1f);
	}

	static void buy(ServerPlayer p, Session s, Model.PlayerRites pr, String id) {
		Model.View v = view(p, s);
		Model.Ware w = null;
		for (Model.Ware x : v.wares) if (x.id.equals(id)) w = x;
		if (w == null) return;
		if ("votary".equals(s.mode) && v.level < w.level) { deny(p, L.f("He sells that from %s on.", Rites.title(w.level))); return; }
		if (!Compat.take(p, Rites.EMERALD, w.price)) { deny(p, L.f(w.price == 1 ? "It costs %s emerald." : "It costs %s emeralds.", w.price)); return; }
		Compat.give(p, w.item, w.count);
		Compat.sound(Compat.level(p), p.getX(), p.getY(), p.getZ(), SoundEvents.VILLAGER_YES, 0.5f, 0.6f);
	}

	static void rite(ServerPlayer p, Session s, Model.PlayerRites pr, Net.RiteArgs r) {
		String kind = r.kind == null ? "" : r.kind;
		boolean fromPilgrim = "pilgrim".equals(s.mode);
		VowSource led = Sources.ledger();
		if (fromPilgrim) {
			if (pr.visit == null || !pr.visit.offers.contains(kind)) { deny(p, net.veiled.core.Story.line("pilgrimNoOffer", "He doesn't offer that tonight.")); return; }
			if (pr.visit.used.contains(kind) && !kind.equals(Rites.WAXASH)) { deny(p, "Each of his rites can be done once a visit."); return; }
		} else {
			Rites.Def d = Rites.def(kind);
			if (d == null || rank(s) < d.rank()) { deny(p, "The Votary isn't ready for that rite yet."); return; }
		}
		switch (kind) {
			case Rites.BURDEN -> {
				if (led == null || !led.halveRansom(p, r.target)) { deny(p, "Pick something the Collector holds."); return; }
				note(p, "The ransom is halved.", 0xFF6FB0FF, "minecraft:feather");
			}
			case Rites.WAXASH -> {
				if (led == null) { deny(p, null); return; }
				int n = Rites.waxForAsh(Math.max(1, r.count), led.debt(p), pr.visit.ashPaid);
				if (n <= 0) { deny(p, "There's no Debt he can take tonight."); return; }
				if (!Compat.take(p, Rites.WAX, n)) { deny(p, L.f("You need %s Veiled Wax.", n)); return; }
				int paid = led.payDebt(p, n * 10);
				pr.visit.ashPaid += paid;
				note(p, L.f("The wax burns to ash: -%s Debt", paid), 0xFF8FD27A, "vowkeeper_veiled:veiled_wax");
			}
			case Rites.FRAGMENT -> {
				String f = Litany.nextFragment(pr.fragments);
				if (f == null) { deny(p, "You know every line already."); return; }
				pr.fragments.add(f);
				note(p, L.f("A new line for your Litany: \"%s\"", Litany.text(f)), 0xFFC58CFF, "vowkeeper_veiled:litany_scroll");
			}
			case Rites.GIFT -> {
				if (led == null || !led.keptToday(p)) { deny(p, "Keep a vow today first; he'll wait."); return; }
				VowSource.Grant g = new VowSource.Grant();
				g.headline = L.t("THE WAYFARER'S GIFT"); g.title = L.t("From the Hooded Pilgrim"); g.cache = "uncommon"; g.sub = L.t("For a vow kept today.");
				led.grant(p, g);
				note(p, "A gift waits in your book", 0xFFFFD86A, "minecraft:chest");
			}
			case Rites.OMEN -> {
				if (led == null) { deny(p, null); return; }
				if (!Compat.take(p, Rites.WAX, 2)) { deny(p, "An Omen costs 2 Veiled Wax."); return; }
				if (!led.rerollTrial(p, r.target)) { Compat.give(p, Rites.WAX, 2); deny(p, "Pick an unfinished trial."); return; }
				note(p, "The omen shifts: a new trial for this week", 0xFF6FB0FF, "minecraft:ender_eye");
			}
			case Rites.ABSOLUTION -> {
				if (led == null) { deny(p, null); return; }
				Model.VaultInfo vi = null;
				for (Model.VaultInfo x : led.vault(p)) if (x.vow != null && x.vow.equals(r.target)) vi = x;
				if (vi == null) { deny(p, "Pick a broken vow whose items the Collector holds."); return; }
				if (pr.absolution.containsKey(key(led.id(), vi.vow))) { deny(p, "It is already absolved."); return; }
				if (Compat.count(p, Rites.WAX) < 1 || Compat.count(p, Rites.CANDLE) < 2) { deny(p, L.f("Absolution costs %s.", Rites.costText(Rites.ABSOLUTION))); return; }
				Compat.take(p, Rites.WAX, 1);
				Compat.take(p, Rites.CANDLE, 2);
				pr.absolution.put(key(led.id(), vi.vow), System.currentTimeMillis() + Rites.ABSOLUTION_WINDOW);
				note(p, L.f("Absolution: finish \"%s\" within 48 h", Litany.clean(vi.title)), 0xFF6FB0FF, "minecraft:recovery_compass");
			}
			default -> { deny(p, null); return; }
		}
		if (fromPilgrim && !kind.equals(Rites.WAXASH)) pr.visit.used.add(kind);
		if (!fromPilgrim) addDevotion(p, s.votary, Rites.DEV_BIND);
		ritual(p, s, true);
	}

	/** "Make a vow": only when a source can make vows (the stand-alone mod) */
	static void make(ServerPlayer p, Session s, Model.PlayerRites pr, Net.RiteArgs r) {
		VowSource src = Sources.maker();
		if (src == null) { deny(p, "Vows can't be made in the game without the stand-alone vow mod."); return; }
		boolean rain = "pilgrim".equals(s.mode);
		if (rain && (pr.visit == null || !pr.visit.offers.contains(Rites.RAINVOW) || pr.visit.used.contains(Rites.RAINVOW))) {
			deny(p, net.veiled.core.Story.line("pilgrimNoOffer", "He doesn't offer that tonight.")); return;
		}
		String title = Litany.clean(r.title);
		if (title.length() < 2) { deny(p, "Give the vow a name."); return; }
		int grade = Math.max(1, Math.min(5, r.grade));
		long now = System.currentTimeMillis();
		Long deadline = switch (r.deadline) {
			case 1 -> Days.endOfDay(today(), Store.cfg.dayRolloverHour, zone());
			case 2 -> Days.endOfDay(Days.addDays(today(), 1), Store.cfg.dayRolloverHour, zone());
			case 3 -> Days.endOfDay(Days.addDays(today(), 3), Store.cfg.dayRolloverHour, zone());
			case 4 -> Days.endOfDay(Days.addDays(today(), 7), Store.cfg.dayRolloverHour, zone());
			default -> null;
		};
		String id = src.createVow(p, title, grade, deadline);
		if (id == null) { deny(p, "The vow couldn't be made."); return; }
		Model.Vow v = new Model.Vow();
		v.id = id; v.source = src.id(); v.title = title; v.grade = grade; v.deadline = deadline; v.createdAt = now;
		// holding a blank candle: the new vow is kindled into it at once
		ItemStack held = p.getMainHandItem();
		if (CandleLedger.isCandle(held) && !CandleLedger.data(held).kindled()) newKindled(p, s, pr, v, r.typed, rain);
		if (rain) { pr.visit.used.add(Rites.RAINVOW); pr.visit.vowTaken = true; }
		addDevotion(p, s.votary, Rites.DEV_BIND);
		ritual(p, s, true);
		note(p, L.f("A vow is made: %s", title), 0xFFFFD86A, "vowkeeper_veiled:vow_candle");
	}

	// ------------------------------------------------------------------ Devotion

	public static void addDevotion(ServerPlayer p, String votaryUuid, int n) {
		if (votaryUuid == null || n <= 0) return;
		Model.Votary vt = votary(votaryUuid);
		int before = Rites.level(vt.devotion);
		vt.devotion += n;
		int after = Rites.level(vt.devotion);
		Store.worldDirty();
		Entity e = Compat.findEntity(p.level().getServer(), votaryUuid);
		if (e instanceof Villager v) Compat.setVillagerLevel(v, after);
		if (after > before && p != null) {
			Model.PlayerRites pr = Store.rites(p.getUUID());
			String giftKey = votaryUuid + ":" + after;
			List<String> got = new ArrayList<>();
			if (pr.levelGifts.add(giftKey)) {
				for (int i = 0; i < 2; i++) {
					String f = Litany.nextFragment(pr.fragments);
					if (f != null) { pr.fragments.add(f); got.add(Litany.text(f)); }
				}
			}
			if (e != null) {
				ServerLevel level = (ServerLevel) e.level();
				Compat.particles(level, ParticleTypes.HAPPY_VILLAGER, e.getX(), e.getY() + 1.4, e.getZ(), 20, 0.5, 0.02);
				Compat.particles(level, ParticleTypes.WAX_ON, e.getX(), e.getY() + 1.8, e.getZ(), 30, 0.5, 0.05);
				Compat.sound(level, e.getX(), e.getY(), e.getZ(), SoundEvents.PLAYER_LEVELUP, 0.7f, 0.8f);
			}
			note(p, got.isEmpty() ? L.f("The Votary is now a %s", Rites.title(after)) : L.f("The Votary is now a %s  -  %s new Litany lines", Rites.title(after), got.size()), 0xFFC58CFF, "minecraft:experience_bottle");
		}
	}

	// ------------------------------------------------------------------ the Litany Scroll

	public static void playScroll(ServerPlayer p) {
		Model.PlayerRites pr = Store.rites(p.getUUID());
		L.use(Compat.lang(p));
		try { Compat.message(p, Litany.mantraShape(pr.opening, pr.closing), 0xE8DCC0); }
		finally { L.clear(); }
		Compat.sound(Compat.level(p), p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 0.6f);
	}
}
