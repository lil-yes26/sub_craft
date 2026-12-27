package fr.sbcr.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Groupe électrogène : brûle des combustibles de four. */
public class GeneratorBlock extends MachineBlock {
	/** Vrai quand le moteur tourne. */
	public static final BooleanProperty LIT = BlockStateProperties.LIT;
	/** Sortie du pot d'échappement, en blocs, façade au nord ; comme dans generator.bbmodel. */
	private static final double EXHAUST_X = 2.5 / 16;
	private static final double EXHAUST_Y = 15.5 / 16;
	private static final double EXHAUST_Z = 11 / 16.0;

	public GeneratorBlock(Properties properties) {
		super(properties, new double[] {0, 0, 2, 16, 14, 14}, GeneratorBlock::new, GeneratorBlockEntity::new);
		registerDefaultState(defaultBlockState().setValue(LIT, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(LIT);
	}

	/** En marche, le moteur vibre : il est dessiné à chaque image par GeneratorRenderer. */
	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return state.getValue(LIT) ? RenderShape.ENTITYBLOCK_ANIMATED : RenderShape.MODEL;
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide || type != ModEnergy.GENERATOR_ENTITY ? null
				: (BlockEntityTicker<T>) (BlockEntityTicker<GeneratorBlockEntity>) (world, pos, current, generator) -> generator.serverTick();
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LIT)) {
			return;
		}

		double x = EXHAUST_X - 0.5;
		double z = EXHAUST_Z - 0.5;
		Direction facing = state.getValue(FACING);
		double turnedX = switch (facing) {
			case EAST -> -z;
			case SOUTH -> -x;
			case WEST -> z;
			default -> x;
		};
		double turnedZ = switch (facing) {
			case EAST -> x;
			case SOUTH -> -z;
			case WEST -> -x;
			default -> z;
		};

		for (int i = 0; i < 2; i++) {
			level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, pos.getX() + 0.5 + turnedX, pos.getY() + EXHAUST_Y,
					pos.getZ() + 0.5 + turnedZ, 0, 0.04 + random.nextDouble() * 0.03, 0);
		}
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
		if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof GeneratorBlockEntity generator) {
			Containers.dropContents(level, pos, generator.fuel());
		}

		super.onRemove(state, level, pos, newState, moved);
	}
}
