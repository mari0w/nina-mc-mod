package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

record NinaWorld(UUID id, String name, boolean isolated, boolean creative, boolean nether, boolean end) {
    static final int NAME_LENGTH = 24;
    static final int SEED_LENGTH = 64;
    static final List<ResourceKey<WorldPreset>> TERRAINS = List.of(
        WorldPresets.NORMAL, WorldPresets.LARGE_BIOMES, WorldPresets.AMPLIFIED, WorldPresets.FLAT);
    static final NinaWorld HOME = new NinaWorld(new UUID(0, 0), "", false, false, true, true);
    static final Codec<NinaWorld> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        UUIDUtil.CODEC.fieldOf("id").forGetter(NinaWorld::id),
        Codec.STRING.fieldOf("name").forGetter(NinaWorld::name),
        Codec.BOOL.fieldOf("isolated").forGetter(NinaWorld::isolated),
        Codec.BOOL.fieldOf("creative").forGetter(NinaWorld::creative),
        Codec.BOOL.fieldOf("nether").forGetter(NinaWorld::nether),
        Codec.BOOL.fieldOf("end").forGetter(NinaWorld::end)
    ).apply(instance, NinaWorld::new));

    static boolean validName(String name) {
        return !name.isBlank() && name.length() <= NAME_LENGTH && name.equals(WaystoneData.cleanName(name))
            && name.codePoints().noneMatch(c -> c == '§' || Character.getType(c) == Character.LINE_SEPARATOR
                || Character.getType(c) == Character.PARAGRAPH_SEPARATOR);
    }

    boolean home() {
        return id.equals(HOME.id);
    }

    Component title() {
        return home() ? Component.translatable("nina_mc_mod.worlds.home") : Component.literal(name);
    }

    Identifier mainId() {
        return home() ? Level.OVERWORLD.identifier() : Identifier.fromNamespaceAndPath("nina_worlds", id.toString());
    }

    Identifier netherId() {
        return home() ? Level.NETHER.identifier() : mainId().withSuffix("_nether");
    }

    Identifier endId() {
        return home() ? Level.END.identifier() : mainId().withSuffix("_end");
    }

    boolean contains(Identifier dimension) {
        return dimension.equals(mainId()) || nether && dimension.equals(netherId()) || end && dimension.equals(endId());
    }
}
