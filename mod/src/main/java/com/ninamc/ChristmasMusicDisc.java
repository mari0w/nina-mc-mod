package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

final class ChristmasMusicDisc {
    private ChristmasMusicDisc() {
    }

    static void register() {
        var jingleBells = registerDisc("jingle_bells");
        var silentNight = registerDisc("silent_night");
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("tools_and_utilities"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> {
            output.accept(jingleBells);
            output.accept(silentNight);
        });
    }

    private static Item registerDisc(String name) {
        var soundId = Platform.id("music_disc." + name);
        Registry.register(BuiltInRegistries.SOUND_EVENT, soundId, SoundEvent.createVariableRangeEvent(soundId));

        var song = ResourceKey.create(Registries.JUKEBOX_SONG, Platform.id(name));
        var key = ResourceKey.create(Registries.ITEM, Platform.id("music_disc_" + name));
        return Registry.register(BuiltInRegistries.ITEM, key,
            new Item(new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.RARE).jukeboxPlayable(song)));
    }
}
