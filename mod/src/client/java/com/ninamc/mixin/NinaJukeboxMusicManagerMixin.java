package com.ninamc.mixin;

import com.ninamc.JukeboxMusicControl;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicManager.class)
abstract class NinaJukeboxMusicManagerMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private SoundInstance currentMusic;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void nina$pauseBackgroundMusicForRecords(CallbackInfo callback) {
        var soundManager = (NinaJukeboxSoundManagerAccessor) minecraft.getSoundManager();
        var soundEngine = (JukeboxMusicControl) soundManager.nina$getSoundEngine();
        if (soundEngine.nina$updateJukeboxMusic(nina$playingRecords(), currentMusic)) {
            callback.cancel();
        }
    }

    @Unique
    private Collection<SoundInstance> nina$playingRecords() {
        if (minecraft.level == null) {
            return List.of();
        }
        var level = (NinaJukeboxClientLevelAccessor) minecraft.level;
        var events = (NinaJukeboxLevelEventAccessor) level.nina$getLevelEventHandler();
        return events.nina$getPlayingJukeboxSongs().values();
    }
}
