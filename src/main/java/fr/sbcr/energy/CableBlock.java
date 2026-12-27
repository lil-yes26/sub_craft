package fr.sbcr.energy;

import java.util.EnumMap;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import team.reborn.energy.api.EnergyStorage;

/** Câble fin, posé sur la surface visée. Il se connecte tout seul aux câbles et aux machines à côté. */
public class CableBlock extends Block implements EntityBlock {
	private static final MapCodec<CableBlock> CODEC = simpleCodec(CableBlock::new);
	/** Surface où le câble est fixé. */
	public static final DirectionProperty ATTACH = DirectionProperty.create("attach");
	public static final Map<Direction, BooleanProperty> SIDES = new EnumMap<>(Map.of(Direction.NORTH, BlockStateProperties.NORTH, Direction.EAST,
			BlockStateProperties.EAST, Direction.SOUTH, BlockStateProperties.SOUTH, Direction.WEST, BlockStateProperties.WEST, Direction.UP,
			BlockStateProperties.UP, Direction.DOWN, BlockStateProperties.DOWN));

	public CableBlock(Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any().setValue(ATTACH, Direction.DOWN);

		for (BooleanProperty side : SIDES.values()) {
			state = state.setValue(side, false);
		}

		registerDefaultState(state);
	}

	@Override
	protected MapCodec<CableBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(ATTACH);
		SIDES.values().forEach(builder::add);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new CableBlockEntity(pos, state);
	}

	// ---- pose et connexions ----

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		BlockState state = defaultBlockState().setValue(ATTACH, surface(context, level, pos));

		for (Direction direction : Direction.values()) {
			state = state.setValue(SIDES.get(direction), connects(level, pos, direction, false));
		}

		return state;
	}

	/** La surface visée ; en visant un câble, on le prolonge sur la même surface si elle continue, sinon sur la première qui existe. */
	private static Direction surface(BlockPlaceContext context, Level level, BlockPos pos) {
		Direction aimed = context.getClickedFace().getOpposite();
		BlockState clicked = level.getBlockState(pos.relative(aimed));

		if (!(clicked.getBlock() instanceof CableBlock)) {
			return aimed;
		}

		Direction same = clicked.getValue(ATTACH);

		if (isSolid(level, pos, same)) {
			return same;
		}

		for (Direction direction : context.getNearestLookingDirections()) {
			if (isSolid(level, pos, direction)) {
				return direction;
			}
		}

		return same;
	}

	private static boolean isSolid(Level level, BlockPos pos, Direction direction) {
		BlockPos next = pos.relative(direction);
		return level.getBlockState(next).isFaceSturdy(level, next, direction.getOpposite());
	}

	/** @param known connexion actuelle, gardée quand le client ne peut pas savoir ce qu'est la machine d'un autre mod */
	private static boolean connects(LevelAccessor level, BlockPos pos, Direction direction, boolean known) {
		BlockPos next = pos.relative(direction);
		Block block = level.getBlockState(next).getBlock();

		if (block instanceof CableBlock) {
			return true;
		}

		if (block instanceof MachineBlock machine) {
			return machine.takesCable(level, next, direction.getOpposite());
		}

		if (level instanceof ServerLevel server) {
			return server.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(next.getX()), SectionPos.blockToSectionCoord(next.getZ())) != null
					&& EnergyStorage.SIDED.find(server, next, direction.getOpposite()) != null;
		}

		return known && !level.getBlockState(next).isAir();
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
		if (level instanceof ServerLevel server) {
			PowerManager.of(server).touch(pos);
		}

		BooleanProperty side = SIDES.get(direction);
		return state.setValue(side, connects(level, pos, direction, state.getValue(side)));
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		BlockState turned = state.setValue(ATTACH, rotation.rotate(state.getValue(ATTACH)));

		for (Direction direction : Direction.values()) {
			turned = turned.setValue(SIDES.get(rotation.rotate(direction)), state.getValue(SIDES.get(direction)));
		}

		return turned;
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		BlockState turned = state.setValue(ATTACH, mirror.mirror(state.getValue(ATTACH)));

		for (Direction direction : Direction.values()) {
			turned = turned.setValue(SIDES.get(mirror.mirror(direction)), state.getValue(SIDES.get(direction)));
		}

		return turned;
	}

	// ---- forme ----

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		VoxelShape shape = Shapes.empty();

		for (CableGeometry.Part part : CableGeometry.parts(level, pos, state)) {
			shape = Shapes.or(shape, Block.box(part.x1(), part.y1(), part.z1(), part.x2(), part.y2(), part.z2()));
		}

		return shape;
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
		return true;
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return true;
	}
}
