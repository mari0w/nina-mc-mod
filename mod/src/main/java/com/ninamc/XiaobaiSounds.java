package com.ninamc;

import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

final class XiaobaiSounds {
    static final SoundEvent GREET = sound("greet");
    static final SoundEvent PET = sound("pet");
    static final SoundEvent GUARD = sound("guard");
    static final SoundEvent BITE = sound("bite");
    static final SoundEvent HURT = sound("hurt");
    static final SoundEvent SETTLE = sound("settle");
    static final SoundEvent BREATH = sound("breath");
    static final SoundEvent WAKE = sound("wake");
    static final SoundEvent SNIFF = sound("sniff");

    private XiaobaiSounds() {
    }

    static void register() {
        for (SoundEvent event : List.of(GREET, PET, GUARD, BITE, HURT, SETTLE, BREATH, WAKE, SNIFF)) {
            Registry.register(BuiltInRegistries.SOUND_EVENT, event.location(), event);
        }
    }

    private static SoundEvent sound(String event) {
        return SoundEvent.createVariableRangeEvent(Platform.id("xiaobai." + event));
    }
}
