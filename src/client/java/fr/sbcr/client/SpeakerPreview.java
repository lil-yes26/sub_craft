package fr.sbcr.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.block.SpeakerItem;
import fr.sbcr.block.SpeakerPlacement;

/** Fantôme de l'enceinte tenue en main, là où elle sera posée ; rouge s'il n'y a pas la place. */
public final class SpeakerPreview {
	private SpeakerPreview() {
	}

	public static void init() {
		WorldRenderEvents.AFTER_ENTITIES.register(SpeakerPreview::render);
	}

	private static void render(WorldRenderContext context) {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null || client.options.hideGui || !SpeakerControls.holdsSpeaker(client) || !client.player.mayBuild()
				|| !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}

		InteractionHand hand = client.player.getMainHandItem().getItem() instanceof SpeakerItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		ItemStack stack = client.player.getItemInHand(hand);
		List<SpeakerPlacement.Pose> poses = ((SpeakerItem) stack.getItem()).aim(new BlockPlaceContext(client.player, hand, stack, hit));
		SpeakerPlacement placement = SpeakerPlacement.findFirst(context.world(), poses);
		boolean fits = placement != null;

		if (!fits) {
			placement = SpeakerPlacement.candidates(poses.get(0)).get(0);
		}

		SpeakerBlock block = (SpeakerBlock) placement.state().getBlock();
		Direction facing = placement.state().getValue(HorizontalDirectionalBlock.FACING);
		int roll = placement.state().getValue(SpeakerBlock.ROLL);
		BlockPos pos = placement.mainPos();
		Vec3 camera = context.camera().getPosition();
		PoseStack matrices = context.matrixStack();
		float other = fits ? 1.0F : 0.25F;
		int light = LevelRenderer.getLightColor(context.world(), pos);

		matrices.pushPose();
		matrices.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
		LevelRenderer.renderLineBox(matrices, context.consumers().getBuffer(RenderType.lines()),
				block.geometry(roll).bounds(facing, placement.offset()), 1.0F, other, other, 0.8F);
		matrices.mulPose(block.geometry(roll).matrix(facing, roll, placement.offset()));
		VertexConsumer buffer = context.consumers().getBuffer(RenderType.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS));

		for (BakedQuad quad : client.getBlockRenderer().getBlockModel(placement.state()).getQuads(null, null, RandomSource.create(0))) {
			buffer.putBulkData(matrices.last(), quad, 1.0F, other, other, 0.6F, light, OverlayTexture.NO_OVERLAY);
		}

		matrices.popPose();
	}
}
