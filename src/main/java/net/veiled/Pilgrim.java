package net.veiled;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The Hooded Pilgrim: a black-robed, faceless wanderer. Built on the wandering trader (for its model and despawn
 * timer) but never trades the vanilla way: right-clicking opens the rite screen. He doesn't take damage; a player's
 * blow makes him vanish in smoke (no drops). Who he came for and what he offers is kept in that player's rites.
 */
public class Pilgrim extends WanderingTrader {

	public Pilgrim(EntityType<? extends Pilgrim> type, Level level) {
		super(type, level);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 10.0F));
		this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.3));
		this.goalSelector.addGoal(3, new RandomLookAroundGoal(this));
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (!this.level().isClientSide() && player instanceof ServerPlayer sp) Server.openPilgrim(sp, this);
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() instanceof Player) Upkeep.vanish(this, true);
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
}
