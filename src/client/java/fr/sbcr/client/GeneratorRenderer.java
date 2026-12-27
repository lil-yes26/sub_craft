package fr.sbcr.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import fr.sbcr.energy.GeneratorBlock;
import fr.sbcr.energy.GeneratorBlockEntity;

/** Groupe en marche, qui vibre ; à l'arrêt, il est dans le chunk comme n'importe quel bloc. */
public class GeneratorRenderer implements BlockEntityRenderer<GeneratorBlockEntity> {
	private static final double SHAKE = 0.18 / 16;
	private final BlockRenderDispatcher blocks;

	public GeneratorRenderer(BlockEntityRendererProvider.Context context) {
		this.blocks = context.getBlockRenderDispatcher();
	}

	@Override
	public void render(GeneratorBlockEntity generator, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		BlockState state = generator.getBlockState();

		if (!state.getValue(GeneratorBlock.LIT) || generator.getLevel() == null) {
			return;
		}

		double time = System.nanoTime() / 1.0E9 + (generator.getBlockPos().hashCode() & 63);
		double shake = ClientConfig.get().vibration_caissons ? SHAKE : 0;
		poses.pushPose();
		poses.translate(shake * Math.sin(time * 78), shake * Math.abs(Math.sin(time * 64)), shake * Math.sin(time * 91));
		blocks.getModelRenderer().tesselateBlock(generator.getLevel(), blocks.getBlockModel(state), state, generator.getBlockPos(), poses,
				buffers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(state)), false, RandomSource.create(), state.getSeed(generator.getBlockPos()),
				OverlayTexture.NO_OVERLAY);
		poses.popPose();
	}
}
