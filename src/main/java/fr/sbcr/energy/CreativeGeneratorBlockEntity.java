package fr.sbcr.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Courant infini, pour les essais en mode créatif. */
public class CreativeGeneratorBlockEntity extends BlockEntity {
	public CreativeGeneratorBlockEntity(BlockPos pos, BlockState state) {
		super(ModEnergy.CREATIVE_GENERATOR_ENTITY, pos, state);
	}
}
