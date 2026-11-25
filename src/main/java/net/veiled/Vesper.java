package net.veiled;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;

import net.veiled.core.Days;
import net.veiled.core.L;
import net.veiled.core.Model;
import net.veiled.core.Story;
import net.veiled.core.VesperDeals;

import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Vesper, the Veiled Trader. She comes for a kept epic vow that burned in a Vow Candle: a tall figure in violet velvet
 * and bone-white lace, a black lace veil where a face should be, and a crown of seven violet flames. She trades the
 * vanilla way (emeralds), but only with the one she came for, and only wonders: enchanted books, enchanted gear,
 * totems, templates, discs and rarer things, better and cheaper the higher the candle's level was.
 * She can't be hurt; a blow makes her vanish. She leaves after stayMinutes, or soon after everything is sold.
 */
public class Vesper extends WanderingTrader {
	/** the candle level she came for (decides her wares; set before her wares are first drawn) */
	int dealLevel = 1;

	public Vesper(EntityType<? extends Vesper> type, Level level) {
		super(type, level);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new TradeWithPlayerGoal(this));
		this.goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this));
		this.goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 10.0F));
		this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.25));
		this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
	}

	/** her wares: drawn from config/vowkeeper_veiled_vesper.json for the candle's level */
	@Override
	protected void updateTrades(ServerLevel level) {
		var picks = VesperDeals.draw(VesperDeals.get(), dealLevel, () -> ThreadLocalRandom.current().nextDouble());
		for (VesperDeals.Pick pk : picks) {
			try {
				ItemStack result = Wonders.make(level, this.getRandom(), pk.deal());
				if (result.isEmpty()) continue;
				Optional<ItemCost> extra = Optional.empty();
				if (pk.deal().extraCost != null && !pk.deal().extraCost.isBlank()) {
					String[] a = Compat.split(pk.deal().extraCost.trim());
					var it = Compat.item(a[0]);
					if (it != Items.AIR) extra = Optional.of(new ItemCost(it, Math.max(1, Integer.parseInt(a[1]))));
				}
				this.offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, pk.price()), extra, result, Math.max(1, pk.deal().uses), 0, 0.0f));
			} catch (Exception e) {
				Veiled.LOG.warn("Vesper couldn't make a deal from {}", pk.deal().id, e);
			}
		}
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && player instanceof ServerPlayer sp) {
			Model.VesperVisit v = Store.world().vespers.get(getStringUUID());
			if (v != null && v.owner != null && !v.owner.equals(sp.getStringUUID())) {
				L.use(Compat.lang(sp));
				try { Compat.actionBar(sp, Story.line("vesperNotYours", "\"I did not come for you, little flame.\""), 0xC58CFF); } finally { L.clear(); }
				return InteractionResult.SUCCESS;
			}
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() instanceof Player) leave(this, true);
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) { return false; }

	@Override
	protected SoundEvent getAmbientSound() { return null; }

	@Override
	protected SoundEvent getHurtSound(DamageSource source) { return null; }

	@Override
	protected SoundEvent getDeathSound() { return null; }

	@Override
	public SoundEvent getNotifyTradeSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }

	@Override
	protected SoundEvent getTradeUpdatedSound(boolean yes) { return yes ? SoundEvents.AMETHYST_BLOCK_RESONATE : SoundEvents.CANDLE_EXTINGUISH; }

	// ------------------------------------------------------------------ her visits

	/**
	 * Calls Vesper to the player for a kept epic vow (or the test command).
	 * @return true if she came
	 */
	public static boolean summon(ServerPlayer p, int level, String title, boolean test) {
		Model.PlayerRites pr = Store.rites(p.getUUID());
		long now = System.currentTimeMillis();
		String today = Server.today();
		if (!test) {
			if (pr.shunUntil > now) return false;
			if (VesperDeals.get().oncePerDay && today.equals(pr.vesperDay)) return false;
		}
		// one Vesper per player at a time
		for (var e : Store.world().vespers.entrySet()) {
			if (p.getStringUUID().equals(e.getValue().owner) && Compat.findEntity(p.level().getServer(), e.getKey()) instanceof Vesper old) leave(old, false);
		}
		Vesper v = Compat.spawnNear(p, Content.VESPER, 4, 10, true);
		if (v == null) return false;
		v.dealLevel = Math.max(1, Math.min(5, level));
		v.getOffers(); // draws her wares now, for this level
		VesperDeals.Table t = VesperDeals.get();
		v.setDespawnDelay(t.stayMinutes * 1200 + 600);
		v.setCustomName(Component.literal(L.t(t.name())).withColor(0xC58CFF));
		v.setCustomNameVisible(true);
		Model.VesperVisit vis = new Model.VesperVisit();
		vis.owner = p.getStringUUID();
		vis.title = title;
		vis.level = v.dealLevel;
		vis.arrive = now;
		vis.leave = now + t.stayMinutes * Days.MIN;
		Store.world().vespers.put(v.getStringUUID(), vis);
		Store.worldDirty();
		ServerLevel level0 = (ServerLevel) v.level();
		Compat.sound(level0, v.getX(), v.getY(), v.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, 2f, 0.6f);
		Compat.sound(level0, p.getX(), p.getY(), p.getZ(), SoundEvents.BELL_RESONATE, 0.8f, 1.4f);
		ring(level0, v, 40);
		Server.note(p, Story.line("vesperArrives", "Violet light gathers nearby... Vesper, the Veiled Trader, has come for your great work."), 0xFFC58CFF, "minecraft:amethyst_shard");
		Compat.message(p, Story.line("vesperGreeting", "\"Seven flames for seven wonders. Choose before they gutter.\""), 0xC58CFF);
		return true;
	}

	/** every second: her crown of seven flames; she leaves when her time is up, or a little after everything is sold */
	static void tick(net.minecraft.server.MinecraftServer server, int ticks) {
		var map = Store.world().vespers;
		if (map.isEmpty()) return;
		long now = System.currentTimeMillis();
		for (var it = map.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			Model.VesperVisit vis = e.getValue();
			Entity ent = Compat.findEntity(server, e.getKey());
			if (!(ent instanceof Vesper v)) {
				if (now > vis.leave + 10 * Days.MIN) { it.remove(); Store.worldDirty(); }
				continue;
			}
			boolean soldOut = !v.getOffers().isEmpty() && v.getOffers().stream().allMatch(MerchantOffer::isOutOfStock);
			if (soldOut && vis.soldOutAt == 0) { vis.soldOutAt = now; Store.worldDirty(); }
			boolean trading = v.getTradingPlayer() != null;
			if (!trading && (now >= vis.leave || (vis.soldOutAt > 0 && now - vis.soldOutAt > 20_000))) {
				leave(v, false);
				continue;
			}
			// her crown of flames is drawn by each player's own game every tick (client FigureEffects)
		}
	}

	/** seven small flames hovering in a circle over her veil */
	static void ring(ServerLevel level, Vesper v, int burst) {
		double t = (level.getGameTime() / 20.0) * 0.5;
		for (int i = 0; i < 7; i++) {
			double a = t + i * (Math.PI * 2 / 7);
			double x = v.getX() + Math.cos(a) * 0.32, z = v.getZ() + Math.sin(a) * 0.32, y = v.getY() + 2.15;
			Compat.particles(level, ParticleTypes.SMALL_FLAME, x, y, z, 1, 0.0, 0.0);
			if (burst > 1) Compat.particles(level, ParticleTypes.WITCH, x, y, z, burst / 7, 0.2, 0.05);
		}
		Compat.particles(level, ParticleTypes.WITCH, v.getX(), v.getY() + 2.2, v.getZ(), 1, 0.15, 0.0);
		Compat.particles(level, ParticleTypes.DRIPPING_HONEY, v.getX(), v.getY() + 1.6, v.getZ(), 1, 0.25, 0.0);
	}

	/** she breathes out her crown and is gone */
	static void leave(Vesper v, boolean struck) {
		ServerLevel level = (ServerLevel) v.level();
		Compat.particles(level, ParticleTypes.LARGE_SMOKE, v.getX(), v.getY() + 1.6, v.getZ(), 20, 0.3, 0.02);
		Compat.particles(level, ParticleTypes.WITCH, v.getX(), v.getY() + 1.2, v.getZ(), 40, 0.5, 0.1);
		Compat.sound(level, v.getX(), v.getY(), v.getZ(), SoundEvents.CANDLE_EXTINGUISH, 1.5f, 0.5f);
		Model.VesperVisit vis = Store.world().vespers.remove(v.getStringUUID());
		Store.worldDirty();
		if (vis != null && vis.owner != null) {
			ServerPlayer p = level.getServer().getPlayerList().getPlayer(java.util.UUID.fromString(vis.owner));
			if (p != null) {
				L.use(Compat.lang(p));
				try { Compat.actionBar(p, Story.line("vesperLeaves", "Vesper breathes out her crown of candles and is gone."), 0xC58CFF); } finally { L.clear(); }
			}
		}
		v.discard();
	}
}
