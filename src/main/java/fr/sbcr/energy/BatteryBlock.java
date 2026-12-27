package fr.sbcr.energy;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Batterie de camion. Sa charge reste dans l'objet quand on la casse. */
public class BatteryBlock extends MachineBlock {
	/** Voyants allumés sur la façade. */
	public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 4);

	public BatteryBlock(Properties properties) {
		super(properties, new double[] {1, 0, 3, 15, 12, 13}, BatteryBlock::new, BatteryBlockEntity::new);
		registerDefaultState(defaultBlockState().setValue(CHARGE, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(CHARGE);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide || type != ModEnergy.BATTERY_ENTITY ? null
				: (BlockEntityTicker<T>) (BlockEntityTicker<BatteryBlockEntity>) (world, pos, current, battery) -> battery.serverTick();
	}
}
