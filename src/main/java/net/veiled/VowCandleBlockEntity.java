package net.veiled;

import net.minecraft.server.level.ServerPlayer;

import net.veiled.core.Model;

import net.veiled.core.L;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;

/** The candles standing on one block: their item stacks, exactly as they were placed (name, level, vow). */
public class VowCandleBlockEntity extends BlockEntity {
	final List<ItemStack> candles = new ArrayList<>();
	int ticks;

	public VowCandleBlockEntity(BlockPos pos, BlockState state) { super(Content.CANDLE_BE, pos, state); }

	public int count() { return candles.size(); }

	public ItemStack get(int i) { return i >= 0 && i < candles.size() ? candles.get(i) : ItemStack.EMPTY; }

	public List<ItemStack> candles() { return candles; }

	void add(ItemStack st) { if (candles.size() < 4) candles.add(st); }

	ItemStack removeLast() { return candles.isEmpty() ? ItemStack.EMPTY : candles.remove(candles.size() - 1); }

	/** a candle carries a vow (by its item data; the client knows this too) */
	public boolean anyKindled() {
		for (ItemStack st : candles) if (CandleLedger.data(st).kindled()) return true;
		return false;
	}

	/** a candle's vow is still open (server only) */
	boolean anyBurning() {
		for (ItemStack st : candles) if (CandleLedger.burning(st)) return true;
		return false;
	}

	void changed() {
		setChanged();
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
	}

	/** every two seconds: follow the server's book (vows over, levels changed, candles lost) */
	/** the pentagram ritual: ticks since it was lit (0 = none), and who lit it */
	int ritual;
	String ritualBy;

	static void serverTick(Level level, BlockPos pos, BlockState state, VowCandleBlockEntity be) {
		if (be.ritual > 0 && level instanceof ServerLevel rl) { ritualTick(rl, pos, be); return; }
		if (++be.ticks % 40 != 0 || !(level instanceof ServerLevel sl)) return;
		boolean changed = false;
		for (int i = be.candles.size() - 1; i >= 0; i--) {
			ItemStack st = be.candles.get(i);
			ItemStack now = CandleLedger.sync(st);
			if (now.isEmpty()) {
				be.candles.remove(i);
				Compat.particles(sl, net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, 12, 0.15, 0.01);
				changed = true;
			} else if (now != st) {
				be.candles.set(i, now);
				Compat.particles(sl, net.minecraft.core.particles.ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.05, 0.01);
				changed = true;
			}
			if (state.getValue(VowCandleBlock.ON_ALTAR) && CandleLedger.burning(now)) CandleLedger.placedOnAltar(CandleLedger.data(now).id(), Compat.dimId(sl), pos);
		}
		if (!changed) return;
		if (be.candles.isEmpty()) { level.removeBlock(pos, false); return; }
		level.setBlock(pos, VowCandleBlock.stateFor(state, be), Block.UPDATE_ALL);
		be.changed();
	}

	/**
	 * The ritual: the five flames burn for two seconds, the world goes dark for a heartbeat (like the Warden's call),
	 * then the flames die, the candles fall as items, and the Pilgrim steps out of the dark.
	 */
	static void ritualTick(ServerLevel level, BlockPos pos, VowCandleBlockEntity be) {
		be.ritual++;
		double x = pos.getX() + 0.5, y = pos.getY() + 0.3, z = pos.getZ() + 0.5;
		if (be.ritual % 4 == 0) Compat.particles(level, net.minecraft.core.particles.ParticleTypes.WITCH, x, y + 0.4, z, 3, 0.3, 0.02);
		if (be.ritual == 40) {
			for (ServerPlayer p : level.players()) {
				if (p.distanceToSqr(x, y, z) > 24 * 24) continue;
				Wonders.effect("minecraft:darkness").ifPresent(h -> p.addEffect(new net.minecraft.world.effect.MobEffectInstance(h, 45, 0, false, false, false)));
			}
			Compat.sound(level, x, y, z, net.minecraft.sounds.SoundEvents.BELL_RESONATE, 1.4f, 0.5f);
			Compat.sound(level, x, y, z, net.minecraft.sounds.SoundEvents.AMBIENT_CAVE.value(), 1.4f, 0.6f);
		}
		if (be.ritual < 80) return;
		// the flames die; the candles fall like dropped items
		Compat.particles(level, net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, x, y + 0.2, z, 25, 0.3, 0.02);
		Compat.sound(level, x, y, z, net.minecraft.sounds.SoundEvents.CANDLE_EXTINGUISH, 1.2f, 0.6f);
		String by = be.ritualBy;
		for (ItemStack st : new ArrayList<>(be.candles)) Block.popResource(level, pos, st);
		be.candles.clear();
		be.ritual = 0;
		level.removeBlock(pos, false);
		ServerPlayer p = by == null ? null : level.getServer().getPlayerList().getPlayer(java.util.UUID.fromString(by));
		if (p == null) return;
		Model.PlayerRites pr = Store.rites(p.getUUID());
		L.use(Compat.lang(p));
		try {
			if (pr.visit != null && !pr.visit.gone) Compat.actionBar(p, "The Pilgrim is already near.", 0xC58CFF);
			else if (Upkeep.arrive(p, pr, System.currentTimeMillis(), 3, 7, true)) Store.dirty(p.getUUID());
			else Compat.actionBar(p, "The dark found no place for him to stand. Try again in the open.", 0xEF7A68);
		} finally { L.clear(); }
	}

	/** the block is going away: drop the candles; a burning one on the Altar is broken, and its vow with it */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level == null || level.isClientSide()) return;
		boolean altar = state.getValue(VowCandleBlock.ON_ALTAR);
		for (ItemStack st : candles) {
			if (altar && CandleLedger.burning(st)) {
				CandleLedger.broken(CandleLedger.data(st).id());
				if (level instanceof ServerLevel sl) {
					Compat.particles(sl, net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, 30, 0.2, 0.02);
					Compat.sound(sl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, net.minecraft.sounds.SoundEvents.BELL_RESONATE, 1f, 0.5f);
				}
				continue;
			}
			Block.popResource(level, pos, st);
		}
		candles.clear();
	}

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.store("Candles", ItemStack.CODEC.listOf(), List.copyOf(candles));
	}

	@Override
	protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		candles.clear();
		candles.addAll(in.read("Candles", ItemStack.CODEC.listOf()).orElse(List.of()));
		// on the client: new colours need the block to be drawn again
		if (level != null && level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
}
