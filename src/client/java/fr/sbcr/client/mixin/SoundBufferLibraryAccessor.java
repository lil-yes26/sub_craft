package fr.sbcr.client.mixin;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.audio.SoundBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;

@Mixin(SoundBufferLibrary.class)
public interface SoundBufferLibraryAccessor {
	@Accessor
	Map<ResourceLocation, CompletableFuture<SoundBuffer>> getCache();
}
