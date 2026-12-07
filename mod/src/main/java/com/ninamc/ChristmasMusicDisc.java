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
        var soundId = Platform.id("music_disc.jingle_bells");
        Registry.register(BuiltInRegistries.SOUND_EVENT, soundId, SoundEvent.createVariableRangeEvent(soundId));

        var song = ResourceKey.create(Registries.JUKEBOX_SONG, Platform.id("jingle_bells"));
        var key = ResourceKey.create(Registries.ITEM, Platform.id("music_disc_jingle_bells"));
        var item = Registry.register(BuiltInRegistries.ITEM, key,
            new Item(new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.RARE).jukeboxPlayable(song)));

        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("tools_and_utilities"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }
}
