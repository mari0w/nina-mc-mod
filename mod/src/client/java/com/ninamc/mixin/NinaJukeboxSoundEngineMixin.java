package com.ninamc.mixin;

import com.mojang.blaze3d.audio.ListenerTransform;
import com.ninamc.CustomMusic;
import com.ninamc.JukeboxMusicControl;
import java.util.Collection;
import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess.ChannelHandle;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(SoundEngine.class)
abstract class NinaJukeboxSoundEngineMixin implements JukeboxMusicControl {
    @Shadow @Final private Map<SoundInstance, ChannelHandle> instanceToChannel;
    @Shadow public abstract ListenerTransform getListenerTransform();

    @Shadow
    private float calculateVolume(SoundInstance sound) {
        throw new AssertionError();
    }

    @Unique private ChannelHandle nina$pausedMusic;

    @Override
    public boolean nina$updateJukeboxMusic(Collection<SoundInstance> records, SoundInstance backgroundMusic) {
        var listener = getListenerTransform().position();
        boolean pauseMusic = records.stream().anyMatch(record -> nina$isAudible(record, listener))
            || instanceToChannel.keySet().stream().anyMatch(sound -> sound != backgroundMusic
                && CustomMusic.isMusic(sound.getIdentifier(), sound.getSource()) && nina$isAudible(sound, listener));
        var nextPausedMusic = pauseMusic ? instanceToChannel.get(backgroundMusic) : null;
        if (nextPausedMusic != nina$pausedMusic) {
            if (nina$pausedMusic != null) {
                nina$pausedMusic.execute(channel -> ((JukeboxMusicControl.Channel) channel).nina$setJukeboxPaused(false));
            }
            nina$pausedMusic = nextPausedMusic;
            if (nina$pausedMusic != null) {
                nina$pausedMusic.execute(channel -> ((JukeboxMusicControl.Channel) channel).nina$setJukeboxPaused(true));
            }
        }
        return pauseMusic;
    }

    @Unique
    private boolean nina$isAudible(SoundInstance record, Vec3 listener) {
        var channel = instanceToChannel.get(record);
        if (channel == null || channel.isStopped() || calculateVolume(record) <= 0) {
            return false;
        }
        if (record.isRelative() || record.getAttenuation() == SoundInstance.Attenuation.NONE) {
            return true;
        }
        float range = record.getSound().getAttenuationDistance(record.getVolume());
        return listener.distanceToSqr(record.getX(), record.getY(), record.getZ()) < range * range;
    }
}
