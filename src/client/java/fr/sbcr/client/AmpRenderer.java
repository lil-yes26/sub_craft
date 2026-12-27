package fr.sbcr.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

import fr.sbcr.Subcraft;
import fr.sbcr.energy.AmpBlockEntity;
import fr.sbcr.energy.PowerStatus;
import fr.sbcr.music.Voice;

/** Vumètre et voyants de la façade, d'après le vrai morceau. */
public class AmpRenderer implements BlockEntityRenderer<AmpBlockEntity> {
	private static final ResourceLocation LED = Subcraft.id("textures/entity/amp_rack/led.png");
	private static final int SEGMENTS = 8;
	/** Écran et voyants, en pixels, façade au nord ; comme dans amp_rack.bbmodel. */
	private static final float FRONT = 1.36F;
	private static final float SCREEN_LEFT = 9.4F;
	private static final float SCREEN_BOTTOM = 11.15F;
	private static final float LAMP_X = 13.05F;
	private static final float LAMP_TOP = 13.7F;

	private static final int OFF = 0xFF232329;

	public AmpRenderer(BlockEntityRendererProvider.Context context) {
	}

	/** Niveau d'une voie, de 0 à 1. */
	static float level(AmpBlockEntity amp, Voice voice) {
		if (!amp.isActive(voice) || amp.getTurntable().isEmpty()) {
			return 0;
		}

		for (TurntableDeck deck : TurntableAudio.decks()) {
			if (deck.turntable.getBlockPos().equals(amp.getTurntable().get())) {
				float setting = amp.getGain(voice) * deck.turntable.getVolume();
				return setting <= 0 ? 0 : deck.punch(voice) * (0.35F + 0.65F * setting);
			}
		}

		return 0;
	}

	static int segment(int index, int count, boolean lit) {
		return index >= count - 1 ? lit ? 0xFFFF4A3D : 0xFF3A1614 : index >= count - 3 ? lit ? 0xFFFFD23D : 0xFF352C14 : lit ? 0xFF6BE05A : 0xFF16301A;
	}

	/** Voyants : 0 courant, 1 attention, 2 défaut. Le rouge clignote en surcharge et reste fixe une fois disjoncté. */
	static int lamp(AmpBlockEntity amp, int lamp) {
		PowerStatus status = amp.getStatus();
		boolean blink = System.nanoTime() / 250_000_000L % 2 == 0;
		return switch (lamp) {
			case 0 -> amp.hasWall() && status.canPlay() ? 0xFF6BE05A : OFF;
			case 1 -> status == PowerStatus.LOW_POWER || status == PowerStatus.NO_TURNTABLE || status == PowerStatus.CUT && blink || !amp.hasWall() ? 0xFFFFB02E : OFF;
			default -> status == PowerStatus.TRIPPED || status == PowerStatus.NO_POWER && amp.hasWall() && blink || status == PowerStatus.OVERLOAD && blink
					? 0xFFFF3A2E : OFF;
		};
	}

	@Override
	public void render(AmpBlockEntity amp, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(LED));
		poses.pushPose();
		poses.translate(0.5F, 0, 0.5F);
		poses.mulPose(Axis.YP.rotationDegrees(180 - amp.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot()));
		poses.translate(-0.5F, 0, -0.5F);
		poses.scale(1 / 16F, 1 / 16F, 1 / 16F);

		for (Voice voice : Voice.ALL) {
			int lit = Math.round(level(amp, voice) * SEGMENTS);
			float left = SCREEN_LEFT - voice.ordinal() * 2.05F;

			for (int i = 0; i < SEGMENTS; i++) {
				float y = SCREEN_BOTTOM + i * 0.36F;
				quad(poses, buffer, left - 1.7F, y, left, y + 0.27F, segment(i, SEGMENTS, i < lit));
			}
		}

		for (int lamp = 0; lamp < 3; lamp++) {
			float y = LAMP_TOP - lamp * 1.3F;
			quad(poses, buffer, LAMP_X - 0.45F, y - 0.45F, LAMP_X + 0.45F, y + 0.45F, lamp(amp, lamp));
		}

		poses.popPose();
	}

	private static void quad(PoseStack poses, VertexConsumer buffer, float x1, float y1, float x2, float y2, int color) {
		float[][] corners = {{x2, y1, 0, 1}, {x1, y1, 1, 1}, {x1, y2, 1, 0}, {x2, y2, 0, 0}};

		for (float[] corner : corners) {
			// Normale vers le haut : la lumière des entités ne l'assombrit pas selon l'orientation.
			buffer.addVertex(poses.last(), corner[0], corner[1], FRONT).setColor(color).setUv(corner[2], corner[3]).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(LightTexture.FULL_BRIGHT).setNormal(poses.last(), 0, 1, 0);
		}
	}
}
