package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

record WaystoneData(UUID id, ResourceKey<Level> dimension, BlockPos pos, String name) {
    static final int MAX_STONES = 128;
    static final int MAX_NAME_LENGTH = 32;
    static final Codec<WaystoneData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        UUIDUtil.CODEC.fieldOf("id").forGetter(WaystoneData::id),
        Level.RESOURCE_KEY_CODEC.optionalFieldOf("dimension", Level.OVERWORLD).forGetter(WaystoneData::dimension),
        BlockPos.CODEC.fieldOf("pos").forGetter(WaystoneData::pos),
        Codec.STRING.optionalFieldOf("name", "").forGetter(WaystoneData::name)
    ).apply(instance, WaystoneData::new));

    Component title() {
        return name.isEmpty() ? Component.translatable("block.nina_mc_mod.waystone") : Component.literal(name);
    }

    static String cleanName(String value) {
        String name = value.codePoints()
            .filter(code -> !Character.isISOControl(code) && Character.getType(code) != Character.FORMAT)
            .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
            .toString().strip();
        if (name.length() <= MAX_NAME_LENGTH) {
            return name;
        }
        int end = Character.isHighSurrogate(name.charAt(MAX_NAME_LENGTH - 1)) ? MAX_NAME_LENGTH - 1 : MAX_NAME_LENGTH;
        return name.substring(0, end).stripTrailing();
    }

    static List<WaystoneData> ordered(List<WaystoneData> stones, UUID origin, Map<UUID, Integer> visits) {
        return stones.stream().filter(stone -> !stone.id().equals(origin))
            .sorted(Comparator.comparingInt((WaystoneData stone) -> visits.getOrDefault(stone.id(), 0)).reversed()
                .thenComparing(WaystoneData::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(WaystoneData::pos))
            .toList();
    }
}
