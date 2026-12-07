package com.ninamc;

import java.util.Collection;
import net.minecraft.client.resources.sounds.SoundInstance;

public interface JukeboxMusicControl {
    boolean nina$updateJukeboxMusic(Collection<SoundInstance> records, SoundInstance backgroundMusic);

    interface Channel {
        void nina$setJukeboxPaused(boolean paused);
    }
}
