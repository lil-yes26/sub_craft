package fr.sbcr.client.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.sounds.ChannelAccess;

@Mixin(ChannelAccess.ChannelHandle.class)
public interface ChannelHandleAccessor {
	@Accessor
	Channel getChannel();
}
