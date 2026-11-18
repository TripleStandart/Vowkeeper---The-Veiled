package net.veiled;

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
	static void serverTick(Level level, BlockPos pos, BlockState state, VowCandleBlockEntity be) {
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
		level.setBlock(pos, state.setValue(VowCandleBlock.CANDLES, be.count()).setValue(VowCandleBlock.LIT, be.anyKindled()), Block.UPDATE_ALL);
		be.changed();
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
