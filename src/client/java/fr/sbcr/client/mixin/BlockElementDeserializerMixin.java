package fr.sbcr.client.mixin;

import com.google.gson.JsonObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.util.GsonHelper;

/**
 * Minecraft 1.21.1 refuse les rotations de modèle autres que 0, 22.5 et 45 degrés, alors que le rendu les gère.
 * On lève cette limite pour respecter les vrais angles des caissons (30 degrés pour le pavillon du MHB-4818).
 */
@Mixin(targets = "net.minecraft.client.renderer.block.model.BlockElement$Deserializer")
public class BlockElementDeserializerMixin {
	@Inject(method = "getAngle", at = @At("HEAD"), cancellable = true)
	private void subcraft$allowAnyAngle(JsonObject json, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(GsonHelper.getAsFloat(json, "angle"));
	}
}
