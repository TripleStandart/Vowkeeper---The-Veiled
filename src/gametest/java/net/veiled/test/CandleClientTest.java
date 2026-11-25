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

			step("1: give candles and open a Votary");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = player(server);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Content.VOW_CANDLE, 4));
				ServerLevel level = p.level();
				@SuppressWarnings("unchecked") EntityType<Villager> vt = (EntityType<Villager>) BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.parse("minecraft:villager"));
				Villager v = vt.create(level, EntitySpawnReason.COMMAND);
				v.setPos(p.getX() + 2, p.getY(), p.getZ());
				v.setVillagerData(v.getVillagerData().withProfession(BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(Content.VOTARY_KEY)));
				level.addFreshEntity(v);
				Server.openVotary(p, v);
			});
			ctx.waitTicks(40);
			ctx.takeScreenshot("1-rite-screen");

			step("2: kindle the hard vow");
			sp.getServer().runOnServer(server -> Server.act(player(server), new Net.Act("kindle", args("v4"), 0)));
			ctx.waitTicks(40);
			ctx.takeScreenshot("2-after-kindling");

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
				ItemStack held = p.getMainHandItem();
				if (!CandleLedger.isCandle(held) || !CandleLedger.data(held).kindled())
					throw new AssertionError("the candle in hand isn't kindled: " + held + " " + CandleLedger.data(held));
				if (held.getMaxStackSize() != 1) throw new AssertionError("a kindled candle still stacks to " + held.getMaxStackSize());
			});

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
			step("done");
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
