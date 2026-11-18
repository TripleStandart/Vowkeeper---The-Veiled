package net.veiled;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.veiled.core.L;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Vowkeeper: The Veiled. Two faceless, hooded figures give your vows a ritual: the Votary (a villager who works at a
 * Vow Altar) and the Hooded Pilgrim (who visits at most once per real day). Bind vows with your mantra, light
 * candles on the Altar, pledge items to make vows worth more. Works with Vowkeeper (read-only toward Super
 * Productivity) and with any mod that provides a "vowkeeper_veiled:vow_source".
 */
public class Veiled implements ModInitializer {
	public static final String MOD_ID = "vowkeeper_veiled";
	public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		Store.loadConfig();
		L.forced = Store.cfg.language;
		Sources.discover();
		Content.register(Sources.altarBlocks(Store.cfg.altarBlocks));
		Net.register();

		ServerPlayNetworking.registerGlobalReceiver(Net.Act.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> Server.act(ctx.player(), payload)));

		// right-clicking a Votary opens the rite screen instead of trading (on both sides, so the client doesn't try to trade)
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !Compat.isVotary(entity)) return InteractionResult.PASS;
			if (!level.isClientSide() && player instanceof ServerPlayer sp) Server.openVotary(sp, (Villager) entity);
			return InteractionResult.SUCCESS;
		});

		// test commands (singleplayer, or with "testCommands": true in the config)
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(Commands.literal("veiled")
			.then(Commands.literal("pilgrim").executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				if (!testAllowed(p)) return 0;
				L.use(Compat.lang(p));
				boolean ok;
				try { ok = Upkeep.forceVisit(p); } finally { L.clear(); }
				Compat.message(p, ok ? "The Pilgrim is on his way." : "No open spot near you (stand outside, on the surface).", 0xE8DCC0);
				return ok ? 1 : 0;
			}))
			.then(Commands.literal("devotion").then(Commands.argument("amount", IntegerArgumentType.integer(1, 200)).executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				if (!testAllowed(p)) return 0;
				var near = Compat.votariesNear(Compat.level(p), p.getX(), p.getY(), p.getZ(), 8);
				if (near.isEmpty()) { Compat.message(p, "Stand next to a Votary.", 0xE8DCC0); return 0; }
				L.use(Compat.lang(p));
				try { Server.addDevotion(p, near.get(0).getUUID().toString(), IntegerArgumentType.getInteger(c, "amount")); } finally { L.clear(); }
				return 1;
			})))
			// re-reads the story, candles and Vesper files (after editing them)
			.then(Commands.literal("reload").executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				if (!testAllowed(p)) return 0;
				String problem = Store.loadWords();
				Compat.message(p, problem == null ? "The Veiled re-read its story, candles and Vesper files." : "Couldn't read " + problem, problem == null ? 0x8FD27A : 0xEF7A68);
				return problem == null ? 1 : 0;
			}))
			// Vesper comes now, as if for a candle of this level
			.then(Commands.literal("vesper").executes(c -> vesperCmd(c.getSource().getPlayerOrException(), 3))
				.then(Commands.argument("level", IntegerArgumentType.integer(1, 5)).executes(c -> vesperCmd(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "level")))))
			// tries a boon or toll: /veiled boon <1-5 difficulty> <1-5 level> [altar|elsewhere|missed|lost]
			.then(Commands.literal("boon").then(Commands.argument("difficulty", IntegerArgumentType.integer(1, 5)).then(Commands.argument("level", IntegerArgumentType.integer(1, 5))
				.executes(c -> boonCmd(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "difficulty"), IntegerArgumentType.getInteger(c, "level"), "altar"))
				.then(Commands.argument("how", StringArgumentType.word()).suggests((c, b) -> { for (String h : new String[]{"altar", "elsewhere", "missed", "lost"}) b.suggest(h); return b.buildFuture(); })
					.executes(c -> boonCmd(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "difficulty"), IntegerArgumentType.getInteger(c, "level"), StringArgumentType.getString(c, "how")))))))));

		ServerLifecycleEvents.SERVER_STARTED.register(s -> Store.server = s);
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> { Server.SESSIONS.clear(); Store.stop(); });
		ServerTickEvents.END_SERVER_TICK.register(Upkeep::onTick);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> Upkeep.onJoin(handler.getPlayer()));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> Upkeep.onLeave(handler.getPlayer()));

		LOG.info("The Veiled loaded ({} vow source{})", Sources.ALL.size(), Sources.ALL.size() == 1 ? "" : "s");
	}

	static int vesperCmd(ServerPlayer p, int level) {
		if (!testAllowed(p)) return 0;
		L.use(Compat.lang(p));
		try {
			boolean ok = Vesper.summon(p, level, "test", true);
			if (!ok) Compat.message(p, "No open spot near you for Vesper.", 0xEF7A68);
			return ok ? 1 : 0;
		} finally { L.clear(); }
	}

	static int boonCmd(ServerPlayer p, int grade, int level, String how) {
		if (!testAllowed(p)) return 0;
		L.use(Compat.lang(p));
		try { BoonGiver.test(p, grade, level, how); } finally { L.clear(); }
		return 1;
	}

	static boolean testAllowed(ServerPlayer p) {
		var server = p.level().getServer();
		if ((server != null && server.isSingleplayer()) || Store.cfg.testCommands) return true;
		Compat.message(p, "Test commands are off on this server (\"testCommands\" in config/vowkeeper_veiled.json).", 0xEF7A68);
		return false;
	}
}
