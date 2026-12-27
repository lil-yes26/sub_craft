package fr.sbcr.client;

import java.util.function.Supplier;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.block.SpeakerGeometry.Offset;

/** Dessine l'enceinte depuis sa case principale, tournée et décalée. */
public class SpeakerModel extends ForwardingBakedModel {
	private SpeakerModel(BakedModel model) {
		this.wrapped = model;
	}

	public static void init() {
		ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register((model, context) -> {
			ModelResourceLocation id = context.topLevelId();
			boolean speaker = model != null && id != null && !id.getVariant().equals(ModelResourceLocation.INVENTORY_VARIANT)
					&& BuiltInRegistries.BLOCK.get(id.id()) instanceof SpeakerBlock;
			return speaker ? new SpeakerModel(model) : model;
		}));
	}

	@Override
	public boolean isVanillaAdapter() {
		return false;
	}

	@Override
	public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random, RenderContext context) {
		if (!(state.getBlock() instanceof SpeakerBlock block) || !block.isMain(state)
				|| !(level instanceof ClientLevel) && WallEffects.isHidden(pos)) {
			return; // Un caisson qui vibre est dessiné par SpeakerRenderer, avec le monde lui-même et non un morceau de chunk.
		}

		Offset offset = level.getBlockEntityRenderData(pos) instanceof Offset data ? data : Offset.NONE;
		int roll = state.getValue(SpeakerBlock.ROLL);
		Matrix4f matrix = block.geometry(roll).matrix(state.getValue(HorizontalDirectionalBlock.FACING), roll, offset);
		Vector3f vertex = new Vector3f();

		context.pushTransform(quad -> {
			for (int i = 0; i < 4; i++) {
				quad.pos(i, matrix.transformPosition(quad.copyPos(i, vertex)));
			}

			quad.cullFace(null);
			quad.nominalFace(quad.lightFace());
			return true;
		});
		super.emitBlockQuads(level, state, pos, random, context);
		context.popTransform();
	}
}
