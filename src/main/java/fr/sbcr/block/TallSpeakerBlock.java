package fr.sbcr.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import fr.sbcr.block.SpeakerGeometry.Box;

/** Enceinte haute de deux blocs quand elle est debout ; la moitié basse est la partie principale. */
public class TallSpeakerBlock extends DoubleSpeakerBlock {
	public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

	public TallSpeakerBlock(BlockBehaviour.Properties properties, Box box) {
		super(properties, box, 0, 1);
		registerDefaultState(defaultBlockState().setValue(HALF, DoubleBlockHalf.LOWER));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return simpleCodec(properties -> new TallSpeakerBlock(properties, box));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, ROLL, HALF);
	}

	@Override
	public boolean isMain(BlockState state) {
		return state.getValue(HALF) == DoubleBlockHalf.LOWER;
	}

	@Override
	public BlockState otherPart(BlockState state) {
		return state.cycle(HALF);
	}
}
