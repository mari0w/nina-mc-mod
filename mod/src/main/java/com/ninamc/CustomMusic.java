package com.ninamc;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

public final class CustomMusic {
    private CustomMusic() {
    }

    public static boolean isMusic(Identifier id, SoundSource source) {
        return switch (id.getNamespace()) {
            case "westlight" -> source == SoundSource.MUSIC || id.getPath().equals("chorus");
            case NinaMod.MOD_ID -> source == SoundSource.MUSIC || id.getPath().startsWith("music_disc.")
                || id.getPath().startsWith("piano.");
            default -> false;
        };
    }
}
