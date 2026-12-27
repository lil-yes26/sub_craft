package fr.sbcr.client;

import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;

import fr.sbcr.Subcraft;
import fr.sbcr.item.ModItems;
import fr.sbcr.music.Tracks;
import fr.sbcr.music.VinylItem;

/** Étiquette des vinyles : motif et couleur du morceau. */
public final class VinylClient {
	private VinylClient() {
	}

	public static void init() {
		Tracks.setClient(() -> Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().registryAccess());
		// 0 : rayé ; ensuite un cinquième par motif, dans l'ordre de Track.Pattern (voir models/item/vinyl.json).
		ItemProperties.register(ModItems.VINYL, Subcraft.id("pattern"), (stack, level, entity, seed) ->
				VinylItem.track(stack).map(track -> (track.pattern().ordinal() + 1) / 5.0F).orElse(0.0F));
		ItemProperties.register(ModItems.VINYL, Subcraft.id("pirate"), (stack, level, entity, seed) -> stack.has(ModItems.PIRATE) ? 1 : 0);
		// La couche 1 est l'étiquette, sur le vinyle comme sur la matrice.
		ColorProviderRegistry.ITEM.register((stack, layer) -> layer != 1 ? -1
				: Tracks.get(stack.get(ModItems.TRACK)).map(track -> 0xFF000000 | track.color()).orElse(-1), ModItems.VINYL, ModItems.VINYL_STAMPER);
	}
}
