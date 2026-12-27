package fr.sbcr.client;

import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import fr.sbcr.Subcraft;
import fr.sbcr.energy.CableBlock;
import fr.sbcr.energy.CableGeometry;

/** Dessine un câble d'après {@link CableGeometry} : son tracé dépend de ses voisins, un modèle JSON n'y suffirait pas. */
public class CableModel extends ForwardingBakedModel {
	private CableModel(BakedModel model) {
		this.wrapped = model;
	}

	public static void init() {
		ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register((model, context) -> {
			ModelResourceLocation id = context.topLevelId();
			return model != null && id != null && id.id().equals(Subcraft.id("power_cable")) && !id.getVariant().equals(ModelResourceLocation.INVENTORY_VARIANT)
					? new CableModel(model) : model;
		}));
	}

	@Override
	public boolean isVanillaAdapter() {
		return false;
	}

	@Override
	public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random, RenderContext context) {
		if (!(state.getBlock() instanceof CableBlock)) {
			return;
		}

		var atlas = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
		TextureAtlasSprite cable = atlas.apply(Subcraft.id("block/power_cable"));
		TextureAtlasSprite plug = atlas.apply(Subcraft.id("block/power_cable_plug"));

		for (CableGeometry.Part part : CableGeometry.parts(level, pos, state)) {
			for (Direction face : Direction.values()) {
				face(context.getEmitter(), part, face, part.plug() ? plug : cable);
			}
		}
	}

	private static void face(QuadEmitter emitter, CableGeometry.Part part, Direction face, TextureAtlasSprite sprite) {
		float x1 = (float) part.x1() / 16;
		float y1 = (float) part.y1() / 16;
		float z1 = (float) part.z1() / 16;
		float x2 = (float) part.x2() / 16;
		float y2 = (float) part.y2() / 16;
		float z2 = (float) part.z2() / 16;

		switch (face) {
			case UP -> emitter.square(face, x1, 1 - z2, x2, 1 - z1, 1 - y2);
			case DOWN -> emitter.square(face, x1, z1, x2, z2, y1);
			case NORTH -> emitter.square(face, 1 - x2, y1, 1 - x1, y2, z1);
			case SOUTH -> emitter.square(face, x1, y1, x2, y2, 1 - z2);
			case WEST -> emitter.square(face, z1, y1, z2, y2, x1);
			case EAST -> emitter.square(face, 1 - z2, y1, 1 - z1, y2, 1 - x2);
		}

		emitter.spriteBake(sprite, MutableQuadView.BAKE_LOCK_UV);
		emitter.color(-1, -1, -1, -1);
		emitter.emit();
	}
}
