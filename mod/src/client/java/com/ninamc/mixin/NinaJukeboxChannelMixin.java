package com.ninamc.mixin;

import com.mojang.blaze3d.audio.Channel;
import com.ninamc.JukeboxMusicControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Channel.class)
abstract class NinaJukeboxChannelMixin implements JukeboxMusicControl.Channel {
    @Shadow public abstract void play();
    @Shadow public abstract void pause();
    @Shadow public abstract void unpause();

    @Unique private boolean nina$jukeboxPaused;
    @Unique private boolean nina$deferredPlay;

    @Override
    public void nina$setJukeboxPaused(boolean paused) {
        nina$jukeboxPaused = paused;
        if (paused) {
            pause();
        } else if (nina$deferredPlay) {
            nina$deferredPlay = false;
            play();
        } else {
            unpause();
        }
    }

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void nina$deferPlaybackWhileJukeboxIsAudible(CallbackInfo callback) {
        if (nina$jukeboxPaused) {
            nina$deferredPlay = true;
            callback.cancel();
        }
    }

    @Inject(method = "unpause", at = @At("HEAD"), cancellable = true)
    private void nina$keepMusicPausedAfterGameResumes(CallbackInfo callback) {
        if (nina$jukeboxPaused) {
            callback.cancel();
        }
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void nina$clearDeferredPlayback(CallbackInfo callback) {
        nina$deferredPlay = false;
    }
}
