package fr.sbcr.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import fr.sbcr.block.SpeakerGeometry.Box;

/** Enceinte large de deux blocs dans sa position de base. La partie principale est à droite quand on la regarde. */
public class WideSpeakerBlock extends DoubleSpeakerBlock {
	public enum Part implements StringRepresentable {
		MAIN("main"), SIDE("side");

		private final String name;

		Part(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

	public WideSpeakerBlock(BlockBehaviour.Properties properties, Box box) {
		super(properties, box, 1, 0);
		registerDefaultState(defaultBlockState().setValue(PART, Part.MAIN));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return simpleCodec(properties -> new WideSpeakerBlock(properties, box));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, ROLL, PART);
	}

	@Override
	public boolean isMain(BlockState state) {
		return state.getValue(PART) == Part.MAIN;
	}

	@Override
	public BlockState otherPart(BlockState state) {
		return state.cycle(PART);
	}

	/** Le modèle n'est pas symétrique : en miroir, les deux parties échangent leur place. */
	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return mirror == Mirror.NONE ? state : super.mirror(state, mirror).cycle(PART);
	}
}
