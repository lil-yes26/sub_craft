package fr.sbcr.client.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Donne le numéro de la source OpenAL, pour se placer dans la boucle : le jeu ne sait pas le faire. */
@Mixin(Channel.class)
public interface ChannelAccessor {
	@Accessor
	int getSource();
}
