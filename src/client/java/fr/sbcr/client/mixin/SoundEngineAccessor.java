package fr.sbcr.client.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundEngineExecutor;

@Mixin(SoundEngine.class)
public interface SoundEngineAccessor {
	@Accessor
	Map<SoundInstance, ChannelAccess.ChannelHandle> getInstanceToChannel();

	@Accessor
	SoundBufferLibrary getSoundBuffers();

	@Accessor
	SoundEngineExecutor getExecutor();
}
