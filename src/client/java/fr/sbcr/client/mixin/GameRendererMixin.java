package fr.sbcr.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

import fr.sbcr.client.SpeakerPicking;

/** Les enceintes décalées dépassent de leurs cases, que la visée du jeu ne regarde pas toujours. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@ModifyExpressionValue(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;"))
	private HitResult subcraft$pickShiftedSpeakers(HitResult original, @Local(argsOnly = true) Entity camera,
			@Local(argsOnly = true) float partialTick, @Local(ordinal = 2) double range) {
		return SpeakerPicking.pick(original, camera, range, partialTick);
	}
}
