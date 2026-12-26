package fr.sbcr.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import fr.sbcr.block.SpeakerGeometry.Box;

/** Enceinte sur deux cases. */
public abstract class DoubleSpeakerBlock extends SpeakerBlock {
	protected DoubleSpeakerBlock(BlockBehaviour.Properties properties, Box box, int otherX, int otherY) {
		super(properties, box, otherX, otherY);
	}

	/** Même enceinte, autre partie. */
	public abstract BlockState otherPart(BlockState state);

	/** Direction de l'autre partie, vue de celle-ci. */
	public Direction towardsOther(BlockState state) {
		SpeakerGeometry geometry = geometry(state.getValue(ROLL));
		Direction right = state.getValue(FACING).getClockWise();
		Direction fromMain = geometry.otherY() > 0 ? Direction.UP : geometry.otherY() < 0 ? Direction.DOWN
				: geometry.otherX() > 0 ? right : right.getOpposite();
		return isMain(state) ? fromMain : fromMain.getOpposite();
	}

	@Override
	public BlockPos mainPos(BlockState state, BlockPos pos) {
		return isMain(state) ? pos : pos.relative(towardsOther(state));
	}

	/** Si une partie disparaît, l'autre disparaît avec elle. */
	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
			LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
		if (direction == towardsOther(state) && neighborState != otherPart(state)) {
			return Blocks.AIR.defaultBlockState();
		}

		return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
	}

	/** En créatif, casser la partie secondaire ne doit pas faire tomber l'objet de la partie principale. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide && player.isCreative() && !isMain(state)) {
			BlockPos mainPos = mainPos(state, pos);
			BlockState main = level.getBlockState(mainPos);

			if (main == otherPart(state)) {
				level.setBlock(mainPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
				level.levelEvent(player, 2001, mainPos, Block.getId(main));
			}
		}

		return super.playerWillDestroy(level, pos, state, player);
	}
}
