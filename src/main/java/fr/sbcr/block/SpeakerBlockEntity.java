package fr.sbcr.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import fr.sbcr.block.SpeakerGeometry.Offset;
import fr.sbcr.wall.WallManager;

/** Garde le décalage fin d'une enceinte ; les deux parties d'une grande enceinte ont le même. */
public class SpeakerBlockEntity extends BlockEntity {
	private volatile Offset offset = Offset.NONE;
	private int reached;
	private VoxelShape shape;
	private BlockState shapeState;

	public SpeakerBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.SPEAKER_ENTITY, pos, state);
	}

	public Offset getOffset() {
		return offset;
	}

	public void setOffset(Offset offset) {
		this.offset = offset;
		this.shapeState = null;
		setChanged();

		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
			WallManager.moved(level, this);
		}
	}

	/** Plus haut palier déjà fêté par le mur de cette enceinte, voir fr.sbcr.wall.Tier. */
	public int getReached() {
		return reached;
	}

	public void setReached(int reached) {
		if (this.reached != reached) {
			this.reached = reached;
			setChanged();
		}
	}

	synchronized VoxelShape shape(BlockState state) {
		if (shapeState != state) {
			shape = Shapes.create(((SpeakerBlock) state.getBlock()).localBounds(state, offset));
			shapeState = state;
		}

		return shape;
	}

	/** Lu par le rendu des chunks (Fabric). */
	@Override
	public Object getRenderData() {
		return offset;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putFloat("shift_x", offset.x());
		tag.putFloat("shift_y", offset.y());
		tag.putFloat("shift_z", offset.z());
		tag.putFloat("yaw", offset.yaw());
		tag.putInt("reached", reached);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		offset = new Offset(tag.getFloat("shift_x"), tag.getFloat("shift_y"), tag.getFloat("shift_z"), tag.getFloat("yaw"));
		reached = tag.getInt("reached");
		shapeState = null;

		if (level != null && level.isClientSide) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveCustomOnly(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
