package fr.sbcr.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.crafting.RecipeHolder;

import fr.sbcr.Subcraft;
import fr.sbcr.machine.MachineRecipe;
import fr.sbcr.machine.ProcessorBlock;
import fr.sbcr.machine.ProcessorBlockEntity;

/** Pièces mobiles des machines. Pivots en pixels, façade au nord, comme dans les .bbmodel. */
public class ProcessorRenderer implements BlockEntityRenderer<ProcessorBlockEntity> {
	private static final ResourceLocation SPOOL = Subcraft.id("block/coil_winder_spool");
	private static final ResourceLocation PLATE = Subcraft.id("block/vinyl_press_plate");
	private static final ResourceLocation CAKE = Subcraft.id("block/vinyl_press_cake");
	private static final ResourceLocation ARM = Subcraft.id("block/assembler_arm");
	private static final ResourceLocation FOREARM = Subcraft.id("block/assembler_forearm");
	private static final float SPOOL_Y = 11.2F;
	private static final float SPOOL_Z = 8;
	private static final float PRESS_TRAVEL = 2.8F;
	private static final float ARM_X = 3.5F;
	private static final float ARM_Z = 10.5F;
	private static final float ELBOW_Y = 13;
	private final ItemRenderer items;

	public ProcessorRenderer(BlockEntityRendererProvider.Context context) {
		items = context.getItemRenderer();
	}

	static void loadModels() {
		ModelLoadingPlugin.register(plugin -> plugin.addModels(SPOOL, PLATE, CAKE, ARM, FOREARM));
	}

	@Override
	public void render(ProcessorBlockEntity machine, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		boolean working = machine.getBlockState().getValue(ProcessorBlock.WORKING);
		float done = machine.animation(partialTick);
		float time = machine.getLevel() == null ? 0 : (machine.getLevel().getGameTime() % 24000) + partialTick;
		poses.pushPose();
		poses.translate(0.5F, 0, 0.5F);
		poses.mulPose(Axis.YP.rotationDegrees(180 - machine.getBlockState().getValue(ProcessorBlock.FACING).toYRot()));
		poses.translate(-0.5F, 0, -0.5F);

		switch (machine.machine()) {
			case COIL_WINDER -> {
				poses.translate(0, SPOOL_Y / 16, SPOOL_Z / 16);
				poses.mulPose(Axis.XP.rotationDegrees(working ? time * 40 % 360 : 0));
				poses.translate(0, -SPOOL_Y / 16, -SPOOL_Z / 16);
				part(SPOOL, poses, buffers, light);
			}
			case VINYL_PRESS -> {
				if (working) {
					part(CAKE, poses, buffers, light);
				}

				poses.translate(0, working ? -PRESS_TRAVEL * ProcessorBlockEntity.pressClosed(done) / 16 : 0, 0);
				part(PLATE, poses, buffers, light);
			}
			case ASSEMBLER -> assembler(machine, working, done, time, poses, buffers, light);
		}

		poses.popPose();
	}

	private void assembler(ProcessorBlockEntity machine, boolean working, float done, float time, PoseStack poses, MultiBufferSource buffers, int light) {
		RecipeHolder<MachineRecipe> recipe = machine.selectedRecipe();

		if (recipe != null) {
			// Icône sur l'écran, toujours visible.
			poses.pushPose();
			poses.translate(8 / 16F, 12.2F / 16, 12.5F / 16);
			poses.mulPose(Axis.YP.rotationDegrees(180));
			poses.scale(0.32F, 0.32F, 0.01F);
			items.renderStatic(recipe.value().result(), ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, poses, buffers,
					machine.getLevel(), 0);
			poses.popPose();

			if (working) {
				poses.pushPose();
				poses.translate(9 / 16F, 8.4F / 16, 6 / 16F);
				float scale = 0.35F + 0.25F * done;
				poses.scale(scale, scale, scale);
				items.renderStatic(recipe.value().result(), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poses, buffers, machine.getLevel(), 0);
				poses.popPose();
			}
		}

		float yaw = working ? -50 + 14 * Mth.sin(time * 0.13F) : 0;
		float pitch = working ? -4 + 7 * Mth.sin(time * 0.31F) : 0;
		poses.translate(ARM_X / 16, 0, ARM_Z / 16);
		poses.mulPose(Axis.YP.rotationDegrees(yaw));
		poses.translate(-ARM_X / 16, 0, -ARM_Z / 16);
		part(ARM, poses, buffers, light);
		poses.translate(0, ELBOW_Y / 16, ARM_Z / 16);
		poses.mulPose(Axis.XP.rotationDegrees(pitch));
		poses.translate(0, -ELBOW_Y / 16, -ARM_Z / 16);
		part(FOREARM, poses, buffers, light);
	}

	private static void part(ResourceLocation model, PoseStack poses, MultiBufferSource buffers, int light) {
		VertexConsumer buffer = buffers.getBuffer(Sheets.cutoutBlockSheet());

		for (BakedQuad quad : Minecraft.getInstance().getModelManager().getModel(model).getQuads(null, null, RandomSource.create(0))) {
			buffer.putBulkData(poses.last(), quad, 1, 1, 1, 1, light, OverlayTexture.NO_OVERLAY);
		}
	}
}
