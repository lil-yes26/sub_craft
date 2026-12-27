package fr.sbcr.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

import fr.sbcr.Subcraft;
import fr.sbcr.item.ModItems;
import fr.sbcr.music.Track;
import fr.sbcr.music.TurntableBlockEntity;

/** Vinyle posé sur le plateau, qui tourne pendant la lecture, et bras de la platine. */
public class TurntableRenderer implements BlockEntityRenderer<TurntableBlockEntity> {
	private static final ResourceLocation ARM = Subcraft.id("block/turntable_arm");
	private static final ResourceLocation DISC = Subcraft.id("textures/entity/turntable/disc.png");
	/** Axe du plateau et pivot du bras, en pixels, façade au nord ; comme dans turntable.bbmodel. */
	private static final float DISC_X = 9.4F;
	private static final float DISC_Y = 8.05F;
	private static final float DISC_Z = 8.2F;
	private static final float DISC_RADIUS = 4.4F;
	private static final float ARM_X = 2.9F;
	private static final float ARM_Z = 11.6F;
	/** 33 tours et un tiers par minute. */
	private static final double DEGREES_PER_SECOND = 200;

	public TurntableRenderer(BlockEntityRendererProvider.Context context) {
	}

	static void loadModel() {
		ModelLoadingPlugin.register(plugin -> plugin.addModels(ARM));
	}

	@Override
	public void render(TurntableBlockEntity turntable, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		Track track = turntable.track().orElse(null);
		boolean spinning = turntable.isPlaying() && track != null;
		double elapsed = turntable.elapsed();
		poses.pushPose();
		poses.translate(0.5F, 0, 0.5F);
		poses.mulPose(Axis.YP.rotationDegrees(180 - turntable.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot()));
		poses.translate(-0.5F, 0, -0.5F);
		poses.scale(1 / 16F, 1 / 16F, 1 / 16F);

		if (!turntable.getVinyl().isEmpty()) {
			poses.pushPose();
			poses.translate(DISC_X, DISC_Y, DISC_Z);
			poses.mulPose(Axis.YP.rotationDegrees(spinning ? (float) (-elapsed * DEGREES_PER_SECOND % 360) : 0));
			disc(poses, buffers.getBuffer(RenderType.entityCutout(DISC)), DISC_RADIUS, 0, -1, light);
			ResourceLocation label = Subcraft.id("textures/entity/turntable/" + (track == null ? "raye" : turntable.getVinyl().has(ModItems.PIRATE) ? "pirate" : track.pattern().getSerializedName()) + ".png");
			disc(poses, buffers.getBuffer(RenderType.entityCutout(label)), DISC_RADIUS * 0.4F, 0.04F, track == null ? -1 : 0xFF000000 | track.color(), light);
			poses.popPose();
		}

		// Le bras avance vers le centre pendant la boucle.
		float angle = spinning ? 31 + 10 * (float) (elapsed % track.length() / track.length()) : 0;
		poses.translate(ARM_X, 0, ARM_Z);
		poses.mulPose(Axis.YP.rotationDegrees(-angle));
		poses.translate(-ARM_X, 0, -ARM_Z);
		poses.scale(16, 16, 16);
		VertexConsumer buffer = buffers.getBuffer(Sheets.cutoutBlockSheet());

		for (BakedQuad quad : Minecraft.getInstance().getModelManager().getModel(ARM).getQuads(null, null, RandomSource.create(0))) {
			buffer.putBulkData(poses.last(), quad, 1, 1, 1, 1, light, OverlayTexture.NO_OVERLAY);
		}

		poses.popPose();
	}

	private static void disc(PoseStack poses, VertexConsumer buffer, float radius, float y, int color, int light) {
		float[][] corners = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};

		for (float[] corner : corners) {
			buffer.addVertex(poses.last(), corner[0] * radius, y, corner[1] * radius).setColor(color)
					.setUv((corner[0] + 1) / 2, (corner[1] + 1) / 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
					.setNormal(poses.last(), 0, 1, 0);
		}
	}
}
