package fr.sbcr.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.sounds.MusicManager;

import fr.sbcr.client.TurntableAudio;

/** Pas de nouvelle musique d'ambiance pendant qu'une platine s'entend. */
@Mixin(MusicManager.class)
public class MusicManagerMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void subcraft$waitForTurntable(CallbackInfo info) {
		if (TurntableAudio.isHeard()) {
			info.cancel();
		}
	}
}
