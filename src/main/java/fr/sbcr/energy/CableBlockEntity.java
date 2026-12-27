package fr.sbcr.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Ne contient rien : elle sert à savoir quand un câble est chargé ou déchargé. */
public class CableBlockEntity extends BlockEntity {
	public CableBlockEntity(BlockPos pos, BlockState state) {
		super(ModEnergy.CABLE_ENTITY, pos, state);
	}
}
