package fr.sbcr.energy;

import java.util.function.BiFunction;
import java.util.function.Function;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import fr.sbcr.item.ModItems;

/** Machine orientée vers le joueur, avec une block entity ; clic droit ouvre son interface si elle en a une. */
public class MachineBlock extends HorizontalDirectionalBlock implements EntityBlock {
	private final MapCodec<? extends MachineBlock> codec;
	private final BiFunction<BlockPos, BlockState, BlockEntity> entity;
	private final VoxelShape alongX;
	private final VoxelShape alongZ;

	/** @param box limites en pixels, façade au nord : x, y, z, puis x, y, z */
	public MachineBlock(Properties properties, double[] box, Function<Properties, ? extends MachineBlock> copy,
			BiFunction<BlockPos, BlockState, BlockEntity> entity) {
		super(properties);
		this.codec = simpleCodec(copy::apply);
		this.entity = entity;
		alongX = Block.box(box[0], box[1], box[2], box[3], box[4], box[5]);
		// Boîtes centrées : un demi-tour ne les change pas.
		alongZ = Block.box(box[2], box[1], box[0], box[5], box[4], box[3]);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends MachineBlock> codec() {
		return codec;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return entity.apply(pos, state);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FACING).getAxis() == Direction.Axis.Z ? alongX : alongZ;
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	/** Vrai si un câble peut se brancher sur cette face. */
	public boolean takesCable(BlockGetter level, BlockPos pos, Direction side) {
		return true;
	}

	/** Le sonomètre lit le réseau au lieu d'ouvrir l'interface. */
	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
			BlockHitResult hit) {
		return stack.is(ModItems.SOUND_METER) ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
				: ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level.getBlockEntity(pos) instanceof MenuProvider menu)) {
			return InteractionResult.PASS;
		}

		if (!level.isClientSide) {
			player.openMenu(menu);
		}

		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
