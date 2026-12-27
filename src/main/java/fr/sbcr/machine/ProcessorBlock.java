package fr.sbcr.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import fr.sbcr.energy.MachineBlock;

/** Bobineuse, presse ou assembleuse. */
public class ProcessorBlock extends MachineBlock {
	/** Vrai pendant le travail : bruit et animations. */
	public static final BooleanProperty WORKING = BlockStateProperties.LIT;
	private final MachineType machine;

	public ProcessorBlock(Properties properties, MachineType machine, double[] box) {
		super(properties, box, copy -> new ProcessorBlock(copy, machine, box), ProcessorBlockEntity::new);
		this.machine = machine;
		registerDefaultState(defaultBlockState().setValue(WORKING, false));
	}

	public MachineType machine() {
		return machine;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(WORKING);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		BlockEntityTicker<ProcessorBlockEntity> ticker = level.isClientSide ? (world, pos, current, processor) -> processor.clientTick()
				: (world, pos, current, processor) -> processor.serverTick();
		return type == ModMachines.PROCESSOR_ENTITY ? (BlockEntityTicker<T>) ticker : null;
	}

	@Override
	public boolean takesCable(BlockGetter level, BlockPos pos, Direction side) {
		return !(level.getBlockEntity(pos) instanceof ProcessorBlockEntity processor) || processor.mode(side) == FaceMode.ENERGY;
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
		super.neighborChanged(state, level, pos, block, from, moved);

		if (!level.isClientSide && level.getBlockEntity(pos) instanceof ProcessorBlockEntity processor) {
			processor.checkRedstone();
		}
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
		return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
		if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ProcessorBlockEntity processor) {
			Containers.dropContents(level, pos, processor);
			level.updateNeighbourForOutputSignal(pos, this);
		}

		super.onRemove(state, level, pos, newState, moved);
	}
}
