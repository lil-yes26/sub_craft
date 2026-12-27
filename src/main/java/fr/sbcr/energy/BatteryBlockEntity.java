package fr.sbcr.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import team.reborn.energy.api.EnergyStorage;

import fr.sbcr.music.SoundConfig;

public class BatteryBlockEntity extends BlockEntity {
	private static final int DISPLAY_TICKS = 10;
	private final MachineStorage storage;

	public BatteryBlockEntity(BlockPos pos, BlockState state) {
		super(ModEnergy.BATTERY_ENTITY, pos, state);
		EnergyConfig config = SoundConfig.get().energie;
		storage = new MachineStorage(config.capacite_batterie, config.debit_batterie, config.debit_batterie,
				() -> level == null ? 0 : level.getGameTime(), () -> {
					if (level != null) {
						level.blockEntityChanged(worldPosition);
					}
				});
	}

	public MachineStorage storage() {
		return storage;
	}

	void serverTick() {
		if (level.getGameTime() % DISPLAY_TICKS != 0) {
			return;
		}

		// Un voyant dès la première goutte de courant, le quatrième aux trois quarts.
		int charge = storage.getAmount() == 0 ? 0 : (int) Math.min(4, 1 + 4 * storage.getAmount() / storage.getCapacity());

		if (charge != getBlockState().getValue(BatteryBlock.CHARGE)) {
			level.setBlock(worldPosition, getBlockState().setValue(BatteryBlock.CHARGE, charge), Block.UPDATE_CLIENTS);
		}
	}

	// ---- charge gardée par l'objet : voir la loot table ----

	@Override
	protected void applyImplicitComponents(DataComponentInput input) {
		super.applyImplicitComponents(input);
		storage.setAmount(input.getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L));
	}

	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder components) {
		super.collectImplicitComponents(components);

		if (storage.getAmount() > 0) {
			components.set(EnergyStorage.ENERGY_COMPONENT, storage.getAmount());
		}
	}

	@Override
	public void removeComponentsFromTag(CompoundTag tag) {
		tag.remove("energy");
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putLong("energy", storage.getAmount());
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		storage.setAmount(tag.getLong("energy"));
	}
}
