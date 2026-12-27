package fr.sbcr.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import fr.sbcr.block.SpeakerGeometry.Box;
import fr.sbcr.block.SpeakerGeometry.Offset;
import fr.sbcr.wall.SpeakerVolume;

/**
 * Enceinte d'un bloc. FACING est la direction vers laquelle la façade projette le son, ROLL le nombre de quarts de
 * tour quand on la couche. Le décalage fin est dans {@link SpeakerBlockEntity}.
 */
public class SpeakerBlock extends HorizontalDirectionalBlock implements EntityBlock {
	public static final IntegerProperty ROLL = IntegerProperty.create("roll", 0, 3);

	protected final Box box;
	private final SpeakerGeometry[] geometries = new SpeakerGeometry[4];

	public SpeakerBlock(BlockBehaviour.Properties properties, Box box) {
		this(properties, box, 0, 0);
	}

	protected SpeakerBlock(BlockBehaviour.Properties properties, Box box, int otherX, int otherY) {
		super(properties);
		this.box = box;

		for (int roll = 0; roll < 4; roll++) {
			geometries[roll] = SpeakerGeometry.of(box, otherX, otherY, roll);
		}

		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ROLL, 0));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return simpleCodec(properties -> new SpeakerBlock(properties, box));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, ROLL);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SpeakerBlockEntity(pos, state);
	}

	public SpeakerGeometry geometry(int roll) {
		return geometries[roll];
	}

	/** La partie principale porte le modèle et donne l'objet quand on casse l'enceinte. */
	public boolean isMain(BlockState state) {
		return true;
	}

	/** Case principale de l'enceinte dont une partie est en pos. */
	public BlockPos mainPos(BlockState state, BlockPos pos) {
		return pos;
	}

	public static Offset offset(BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker ? speaker.getOffset() : Offset.NONE;
	}

	/** Boîte de l'enceinte entière, en blocs, depuis la case de cette partie. */
	AABB localBounds(BlockState state, Offset offset) {
		AABB bounds = geometry(state.getValue(ROLL)).bounds(state.getValue(FACING), offset);
		return bounds.move(mainPos(state, BlockPos.ZERO));
	}

	/** Volume réel dans le monde, éventail compris ; pos est la case de cette partie. */
	public SpeakerVolume volume(BlockState state, Offset offset, BlockPos pos) {
		return SpeakerVolume.of(localBounds(state, offset).move(pos), offset.yaw());
	}

	/** Volume de l'enceinte, en blocs. */
	public double size() {
		return box.width() * box.height() * box.depth() / 4096;
	}

	/** Les deux parties ont la forme de l'enceinte entière : on la vise et on la heurte partout. */
	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker ? speaker.shape(state)
				: Shapes.create(localBounds(state, Offset.NONE));
	}

	// La forme dépend du décalage : la lumière et le rendu ne doivent pas la demander.

	@Override
	protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
		return Shapes.empty();
	}

	@Override
	protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
		return true;
	}

	@Override
	protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
		return 0;
	}

	@Override
	protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
		return 1.0F;
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return mirror == Mirror.NONE ? state
				: state.rotate(mirror.getRotation(state.getValue(FACING))).setValue(ROLL, (4 - state.getValue(ROLL)) % 4);
	}
}
