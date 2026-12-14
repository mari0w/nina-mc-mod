package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.junit.jupiter.api.Test;

final class CustomMusicTest {
    @Test
    void recognizesSoundtracksAndPerformances() {
        for (String track : new String[]{"westlight:garden", "westlight:carousel", "westlight:parade",
            "westlight:starlight", "nina_mc_mod:nightmare.battle"}) {
            assertTrue(CustomMusic.isMusic(Identifier.parse(track), SoundSource.MUSIC), track);
        }
        assertTrue(CustomMusic.isMusic(Identifier.parse("westlight:chorus"), SoundSource.PLAYERS));
        assertTrue(CustomMusic.isMusic(Identifier.parse("nina_mc_mod:piano.upright"), SoundSource.BLOCKS));
        assertTrue(CustomMusic.isMusic(Identifier.parse("nina_mc_mod:music_disc.silent_night"), SoundSource.RECORDS));
    }

    @Test
    void ignoresBackgroundMusicAndEffects() {
        assertFalse(CustomMusic.isMusic(Identifier.parse("minecraft:music.game"), SoundSource.MUSIC));
        assertFalse(CustomMusic.isMusic(Identifier.parse("westlight:flash"), SoundSource.PLAYERS));
        assertFalse(CustomMusic.isMusic(Identifier.parse("westlight:signature"), SoundSource.PLAYERS));
        assertFalse(CustomMusic.isMusic(Identifier.parse("nina_mc_mod:waystone.arrive"), SoundSource.BLOCKS));
    }
}
