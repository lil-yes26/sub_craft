package fr.sbcr.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.music.Track;
import fr.sbcr.music.Voice;

/** Source d'une voie. Son volume, sa place et sa vitesse sont donnés à chaque tick par {@link TurntableAudio}. */
final class TurntableSound extends AbstractTickableSoundInstance {
	TurntableSound(ResourceLocation track, Voice voice, Vec3 position) {
		super(SoundEvent.createVariableRangeEvent(Track.sound(track, voice)), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
		this.looping = true;
		this.delay = 0;
		this.volume = 0;
		this.attenuation = SoundInstance.Attenuation.NONE;
		place(position);
	}

	void place(Vec3 position) {
		x = position.x;
		y = position.y;
		z = position.z;
	}

	void set(float volume, float pitch) {
		this.volume = volume;
		this.pitch = pitch;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
	}
}
