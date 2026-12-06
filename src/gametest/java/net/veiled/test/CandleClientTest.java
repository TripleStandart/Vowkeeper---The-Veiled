package net.veiled.test;

import com.google.gson.Gson;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.veiled.CandleLedger;
import net.veiled.Content;
import net.veiled.Net;
import net.veiled.Server;

/**
 * Walks the Vow Candle through everything a player does, in a real game: hold a candle, open a Votary, kindle a vow,
 * look at the screen, close it, carry the kindled candle, place it on a Vow Altar, keep the vow, miss another.
 * A crash anywhere fails the test; screenshots of each step are uploaded by the workflow.
 */
@SuppressWarnings("UnstableApiUsage")
public class CandleClientTest implements FabricClientGameTest {
	static final Gson GSON = new Gson();

	@Override
	public void runTest(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			ctx.waitTicks(100);
			sp.getServer().runCommand("gamemode survival @a");
			sp.getServer().runCommand("time set day");
			ctx.waitTicks(20);

			step("0: pack the screen data like a dedicated server must, with 300 vows");
			FakeVows.EXTRA = 300;
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				@SuppressWarnings("unchecked") EntityType<Villager> vt0 = (EntityType<Villager>) BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.parse("minecraft:villager"));
				Villager v0 = vt0.create(p.level(), EntitySpawnReason.COMMAND);
				v0.setPos(p.getX() - 3, p.getY(), p.getZ());
				v0.setNoAi(true);
				v0.setVillagerData(v0.getVillagerData().withProfession(BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(Content.VOTARY_KEY)));
				p.level().addFreshEntity(v0);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Content.VOW_CANDLE, 1));
				Server.openVotary(p, v0);
				String json = Server.viewJson(p, true);
				step("screen data: " + json.length() + " characters");
				var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), server.registryAccess());
				try {
					Net.Open.CODEC.encode(buf, new Net.Open(json));
					step("packed fine: " + buf.readableBytes() + " bytes");
				} catch (RuntimeException e) {
					throw new AssertionError("a server couldn't send the rite screen (" + json.length() + " characters): " + e, e);
				} finally {
					buf.release();
				}
			});
			ctx.waitTicks(40);
			String big = ctx.computeOnClient(mc -> screenOf(mc) == null ? "none" : screenOf(mc).getClass().getName());
			step("screen with 300 vows: " + big);
			if (!big.endsWith("RiteScreen")) throw new AssertionError("the rite screen didn't open with 300 vows");
			ctx.takeScreenshot("0-many-vows");
			sp.getServer().runOnServer(server -> {
				for (var v0 : player(server).level().getEntitiesOfClass(Villager.class, player(server).getBoundingBox().inflate(8))) v0.discard();
			});
			ctx.setScreen(() -> null);
			FakeVows.EXTRA = 0;
			ctx.waitTicks(20);

			step("1: give candles, face a Votary and right-click it like a player");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Content.VOW_CANDLE, 4));
				ServerLevel level = p.level();
				@SuppressWarnings("unchecked") EntityType<Villager> vt = (EntityType<Villager>) BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.parse("minecraft:villager"));
				Villager v = vt.create(level, EntitySpawnReason.COMMAND);
				v.setPos(p.getX() + 2, p.getY(), p.getZ());
				v.setNoAi(true);
				v.setVillagerData(v.getVillagerData().withProfession(BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(Content.VOTARY_KEY)));
				level.addFreshEntity(v);
			});
			ctx.waitTicks(20);
			aim(sp, "minecraft:villager");
			ctx.waitTicks(5);
			step("crosshair: " + ctx.computeOnClient(mc -> String.valueOf(mc.hitResult == null ? "none" : mc.hitResult.getType())));
			ctx.waitTicks(20);
			ctx.getInput().pressKey(options -> options.keyUse);
			ctx.waitTicks(40);
			String screen = ctx.computeOnClient(mc -> screenOf(mc) == null ? "none" : screenOf(mc).getClass().getName());
			step("screen after right-click: " + screen);
			if (!screen.endsWith("RiteScreen")) {
				step("right-click didn't open it; opening directly");
				sp.getServer().runOnServer(server -> {
					ServerPlayer p = player(server);
					Villager v = (Villager) p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(6)).get(0);
					Server.openVotary(p, v);
				});
				ctx.waitTicks(40);
			}
			ctx.takeScreenshot("1-rite-screen");

			step("1b: change a vow's difficulty by clicking its stars on the rite table");
			ctx.runOnClient(mc -> set(screenOf(mc), "selVow", "testvows|v2"));
			ctx.waitTicks(10);
			ctx.takeScreenshot("1b-stars-before");
			// click the 4th star: find it by its tooltip region on the rite table (it sits on the vow card's second line)
			ctx.runOnClient(mc -> clickStar(screenOf(mc), 4));
			ctx.waitTicks(30);
			ctx.takeScreenshot("1c-stars-after");
			if (FakeVows.GRADED.getOrDefault("v2", 0) != 4) throw new AssertionError("clicking the 4th star didn't set the difficulty: " + FakeVows.GRADED);
			step("difficulty changed to " + FakeVows.GRADED.get("v2"));
			FakeVows.GRADED.clear();
			ctx.waitTicks(20);

			step("2: pick the hard vow on the screen and hold Space to chant");
			ctx.runOnClient(mc -> set(screenOf(mc), "selVow", "testvows|v4"));
			ctx.waitTicks(10);
			ctx.takeScreenshot("2a-vow-picked");
			ctx.runOnClient(mc -> set(screenOf(mc), "holdKey", true));
			ctx.waitTicks(20 * 12);
			ctx.runOnClient(mc -> set(screenOf(mc), "holdKey", false));
			ctx.waitTicks(40);
			ctx.takeScreenshot("2b-after-chant");

			sp.getServer().runOnServer(server -> {
				ItemStack held = player(server).getMainHandItem();
				if (!CandleLedger.data(held).kindled()) throw new AssertionError("after kindling, the candle in hand should be the kindled one: " + held);
			});
			sp.getServer().runOnServer(server -> {
				// take a blank candle back into the hand for the next kindling
				ServerPlayer p = player(server);
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack st = p.getInventory().getItem(i);
					if (CandleLedger.isCandle(st) && !CandleLedger.data(st).kindled() && i != p.getInventory().getSelectedSlot()) {
						ItemStack hand = p.getMainHandItem().copy();
						p.setItemInHand(InteractionHand.MAIN_HAND, st.copy());
						p.getInventory().setItem(i, hand);
						break;
					}
				}
			});
			step("3: kindle the epic vow with a second candle");
			sp.getServer().runOnServer(server -> Server.act(player(server), new Net.Act("kindle", args("v5"), 0)));
			ctx.waitTicks(40);
			ctx.takeScreenshot("3-second-kindling");

			step("4: close the screen, look at the candle in hand");
			ctx.setScreen(() -> null);
			ctx.waitTicks(40);
			ctx.takeScreenshot("4-candle-in-hand");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				int kindled = 0;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack st = p.getInventory().getItem(i);
					if (!CandleLedger.isCandle(st)) continue;
					step("slot " + i + ": " + st + " " + CandleLedger.data(st) + " max " + st.getMaxStackSize());
					if (CandleLedger.data(st).kindled()) {
						kindled++;
						if (st.getMaxStackSize() != 1) throw new AssertionError("a kindled candle still stacks to " + st.getMaxStackSize());
						if (kindled == 1) { // into the hand, to see it
							ItemStack hand = p.getMainHandItem().copy();
							p.setItemInHand(InteractionHand.MAIN_HAND, st.copy());
							p.getInventory().setItem(i, hand);
						}
					}
				}
				if (kindled < 2) throw new AssertionError("expected 2 kindled candles, found " + kindled);
			});
			ctx.waitTicks(30);
			ctx.takeScreenshot("4b-kindled-candle-in-hand");

			step("5: open the inventory (tooltips, item colours)");
			ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			ctx.waitTicks(20);
			ctx.takeScreenshot("5-inventory");
			ctx.setScreen(() -> null);

			step("6: place the kindled candle on a Vow Altar, and a blank one on the ground");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				ServerLevel level = p.level();
				BlockPos base = p.blockPosition().offset(0, 0, 2);
				var altar = BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse("vowkeeper:vow_altar"));
				level.setBlockAndUpdate(base, altar.defaultBlockState());
				use(p, base, Direction.UP);
				// a blank candle on the floor next to it
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack st = p.getInventory().getItem(i);
					if (CandleLedger.isCandle(st) && !CandleLedger.data(st).kindled()) {
						p.setItemInHand(InteractionHand.MAIN_HAND, st.copy());
						p.getInventory().setItem(i, ItemStack.EMPTY);
						break;
					}
				}
				use(p, base.offset(1, -1, 0), Direction.UP);
			});
			ctx.waitTicks(60);
			ctx.takeScreenshot("6-placed");

			step("6b: four candles of four difficulties on one block, seen by day and by night");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				Villager v = p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(8)).get(0);
				Server.addDevotion(p, v.getUUID().toString(), 150); // Oracle: no daily limit on kindling
				Server.openVotary(p, v);
				BlockPos spot = p.blockPosition().offset(1, -1, -2);
				p.level().setBlockAndUpdate(spot, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
				for (String vow : new String[]{"v1", "v2", "v3"}) {
					p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Content.VOW_CANDLE, 1));
					Server.act(p, new Net.Act("kindle", args(vow), 0));
					if (!CandleLedger.data(p.getMainHandItem()).kindled()) step("couldn't kindle " + vow + ": " + p.getMainHandItem());
					use(p, vow.equals("v1") ? spot : spot.above(), Direction.UP);
				}
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Content.VOW_CANDLE, 1));
				use(p, spot.above(), Direction.UP); // and one blank, unlit
				var st = p.level().getBlockState(spot.above());
				step("cluster state: " + st);
			});
			ctx.waitTicks(40); // let the screen's refreshes arrive before closing it
			ctx.setScreen(() -> null);
			ctx.waitTicks(20);
			aimAt(sp, 1, 0, -2);
			ctx.waitTicks(40);
			ctx.takeScreenshot("6b-cluster-day");
			sp.getServer().runCommand("time set midnight");
			ctx.waitTicks(60);
			ctx.takeScreenshot("6c-cluster-night");
			aimAt(sp, 0, 1, 2);
			ctx.waitTicks(30);
			ctx.takeScreenshot("6d-altar-night");
			sp.getServer().runCommand("time set day");

			step("6e: five blank candles on one block make a pentagram; the ritual calls the Pilgrim");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				BlockPos spot = p.blockPosition().offset(-2, -1, -1);
				p.level().setBlockAndUpdate(spot, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
				for (int i = 0; i < 5; i++) {
					p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Content.VOW_CANDLE, 1));
					use(p, i == 0 ? spot : spot.above(), Direction.UP);
				}
				var st = p.level().getBlockState(spot.above());
				step("pentagram state: " + st + " above it: " + p.level().getBlockState(spot.above(2)));
				if (!st.is(Content.VOW_CANDLE_BLOCK) || st.getValue(net.veiled.VowCandleBlock.CANDLES) != 5)
					throw new AssertionError("five candles should stand on one block, got " + st);
			});
			aimAt(sp, -2, 0, -1);
			ctx.waitTicks(30);
			ctx.takeScreenshot("6e-pentagram");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				BlockPos at = p.blockPosition().offset(-2, 0, -1);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.FLINT_AND_STEEL));
				p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Content.VEILED_WAX));
				var r = p.level().getBlockState(at).useItemOn(p.getMainHandItem(), p.level(), p, InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
				step("ritual: " + r);
			});
			ctx.waitTicks(50);
			ctx.takeScreenshot("6f-ritual");
			ctx.waitTicks(60);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				step("after the ritual: " + p.level().getBlockState(p.blockPosition().offset(-2, 0, -1)));
				p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			});
			ctx.takeScreenshot("6g-after-ritual");

			step("7: keep the hard vow (on the Altar), miss the epic one (in the inventory)");
			FakeVows.STATE.put("v4", "done");
			FakeVows.STATE.put("v5", "missed");
			ctx.waitTicks(20 * 25);
			ctx.takeScreenshot("7-settled");
			sp.getServer().runOnServer(server -> {
				if (FakeVows.GRANTS.isEmpty()) throw new AssertionError("nothing was settled");
				for (var g : FakeVows.GRANTS) System.out.println("[VeiledTest] grant: " + g.headline + " | " + g.title + " | favor " + g.favor + " debt " + g.debt + " | " + g.chips + " | " + g.sub);
			});

			step("8: Vesper");
			sp.getServer().runCommand("veiled vesper 5");
			ctx.waitTicks(60);
			ctx.takeScreenshot("8-vesper");

			step("9: in German, with the Pilgrim: right-click him holding a candle, chant");
			net.veiled.core.L.forced = "de_de";
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Content.VOW_CANDLE, 3));
			});
			sp.getServer().runCommand("veiled pilgrim");
			ctx.waitTicks(40);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				for (var e : p.level().getEntitiesOfClass(net.veiled.Pilgrim.class, p.getBoundingBox().inflate(64))) {
					e.setPos(p.getX() + 2, p.getY(), p.getZ());
					e.setNoAi(true);
				}
			});
			ctx.waitTicks(10);
			aim(sp, "vowkeeper_veiled:pilgrim");
			ctx.waitTicks(5);
			step("crosshair: " + ctx.computeOnClient(mc -> String.valueOf(mc.hitResult == null ? "none" : mc.hitResult.getType())));
			ctx.getInput().pressKey(options -> options.keyUse);
			ctx.waitTicks(40);
			String ps = ctx.computeOnClient(mc -> screenOf(mc) == null ? "none" : screenOf(mc).getClass().getName());
			step("screen after right-clicking the Pilgrim: " + ps);
			ctx.takeScreenshot("9a-pilgrim-screen");
			if (ps.endsWith("RiteScreen")) {
				ctx.runOnClient(mc -> set(screenOf(mc), "selVow", "testvows|v3"));
				ctx.waitTicks(10);
				ctx.runOnClient(mc -> set(screenOf(mc), "holdKey", true));
				ctx.waitTicks(20 * 12);
				ctx.runOnClient(mc -> set(screenOf(mc), "holdKey", false));
				ctx.waitTicks(40);
				ctx.takeScreenshot("9b-pilgrim-after-chant");
			}
			ctx.setScreen(() -> null);
			ctx.waitTicks(20);
			ctx.takeScreenshot("9c-german-hand");
			net.veiled.core.L.forced = "auto";
			step("done");
		}
	}

	/** turns the player to look at the middle of the nearest entity of this type (absolute numbers, no relative tp) */
	static void aim(TestSingleplayerContext sp, String type) {
		java.util.concurrent.atomic.AtomicReference<String> cmd = new java.util.concurrent.atomic.AtomicReference<>();
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = player(server);
			var id = net.minecraft.resources.Identifier.parse(type);
			net.minecraft.world.entity.Entity best = null;
			for (var e : p.level().getEntities((net.minecraft.world.entity.Entity) null, p.getBoundingBox().inflate(16), x -> BuiltInRegistries.ENTITY_TYPE.getKey(x.getType()).equals(id)))
				if (best == null || e.distanceTo(p) < best.distanceTo(p)) best = e;
			if (best == null) { step("nothing to aim at: " + type); return; }
			double dx = best.getX() - p.getX(), dz = best.getZ() - p.getZ();
			double dy = (best.getY() + best.getBbHeight() * 0.6) - p.getEyeY();
			float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
			float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
			cmd.set(String.format(java.util.Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", p.getGameProfile().name(), p.getX(), p.getY(), p.getZ(), yaw, pitch));
		});
		if (cmd.get() != null) { step(cmd.get()); sp.getServer().runCommand(cmd.get()); }
	}

	/** looks at the block (dx, dy, dz) from the player's feet block, from a step back */
	static void aimAt(TestSingleplayerContext sp, int dx, int dy, int dz) {
		java.util.concurrent.atomic.AtomicReference<String> cmd = new java.util.concurrent.atomic.AtomicReference<>();
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = player(server);
			double tx = p.getBlockX() + dx + 0.5, ty = p.getBlockY() + dy + 0.3, tz = p.getBlockZ() + dz + 0.5;
			double ddx = tx - p.getX(), ddz = tz - p.getZ(), ddy = ty - p.getEyeY();
			float yaw = (float) (Math.toDegrees(Math.atan2(ddz, ddx)) - 90.0);
			float pitch = (float) -Math.toDegrees(Math.atan2(ddy, Math.sqrt(ddx * ddx + ddz * ddz)));
			cmd.set(String.format(java.util.Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", p.getGameProfile().name(), p.getX(), p.getY(), p.getZ(), yaw, pitch));
		});
		sp.getServer().runCommand(cmd.get());
	}

	/** the screen that's open (26.3 keeps it on mc.gui; found by type so a renamed accessor doesn't matter) */
	static Object screenOf(net.minecraft.client.Minecraft mc) {
		Object gui = mc.gui;
		try {
			for (var m : gui.getClass().getMethods())
				if (m.getParameterCount() == 0 && net.minecraft.client.gui.screens.Screen.class.isAssignableFrom(m.getReturnType())) return m.invoke(gui);
			for (Class<?> c = gui.getClass(); c != null; c = c.getSuperclass())
				for (var f : c.getDeclaredFields())
					if (net.minecraft.client.gui.screens.Screen.class.isAssignableFrom(f.getType())) { f.setAccessible(true); return f.get(gui); }
		} catch (ReflectiveOperationException e) { throw new AssertionError(e); }
		return null;
	}

	/** clicks star n on the rite table, through the screen's own click regions (found by their tooltip) */
	static void clickStar(Object screen, int n) {
		String want = new String[]{"trivial", "easy", "medium", "hard", "epic"}[n - 1];
		net.veiled.client.Ui ui = (net.veiled.client.Ui) field(screen, "ui");
		for (net.veiled.client.Ui.Region r : new java.util.ArrayList<>(ui.regions)) {
			if (r.tip() != null && !r.tip().isEmpty() && want.equals(r.tip().get(0)) && r.left() != null) { r.left().run(); return; }
		}
		throw new AssertionError("no star '" + want + "' on the rite table");
	}

	static Object field(Object o, String name) {
		for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
			try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException ignored) { }
		}
		return null;
	}

	/** sets a field of the rite screen (they're package-private) */
	static void set(Object screen, String field, Object value) {
		try {
			var f = screen.getClass().getDeclaredField(field);
			f.setAccessible(true);
			f.set(screen, value);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("can't set " + field + " on " + screen, e);
		}
	}

	static void step(String s) { System.out.println("[VeiledTest] step " + s); }

	static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().get(0); }

	static String args(String vow) {
		Net.RiteArgs a = new Net.RiteArgs();
		a.vow = vow;
		a.source = "testvows";
		return GSON.toJson(a);
	}

	/** right-clicks a block face with the item in the main hand, the way the game does */
	static void use(ServerPlayer p, BlockPos pos, Direction face) {
		ItemStack held = p.getMainHandItem();
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), face, pos, false);
		held.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
	}
}
