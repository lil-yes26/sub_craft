package fr.sbcr.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerBlockEntity;

/** Dessine les caissons qui vibrent, avec la même lumière que dans le chunk ; les autres ne coûtent rien ici. */
public class SpeakerRenderer implements BlockEntityRenderer<SpeakerBlockEntity> {
	private final BlockRenderDispatcher blocks;

	public SpeakerRenderer(BlockEntityRendererProvider.Context context) {
		this.blocks = context.getBlockRenderDispatcher();
	}

	@Override
	public void render(SpeakerBlockEntity speaker, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		BlockPos pos = speaker.getBlockPos();
		BlockState state = speaker.getBlockState();
		Vec3 shake = WallEffects.shake(pos, state);

		if (shake == null || speaker.getLevel() != Minecraft.getInstance().level) {
			return;
		}

		poses.pushPose();
		poses.translate(shake.x, shake.y, shake.z);
		blocks.getModelRenderer().tesselateBlock(speaker.getLevel(), blocks.getBlockModel(state), state, pos, poses,
				buffers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(state)), false, RandomSource.create(), state.getSeed(pos),
				OverlayTexture.NO_OVERLAY);
		poses.popPose();
	}
}
