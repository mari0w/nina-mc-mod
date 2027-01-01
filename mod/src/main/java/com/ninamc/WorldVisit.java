package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

record WorldVisit(ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch, GameType mode,
                  Optional<ServerPlayer.RespawnConfig> respawn) {
    static final Codec<WorldVisit> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(WorldVisit::dimension),
        Vec3.CODEC.fieldOf("pos").forGetter(WorldVisit::pos),
        Codec.FLOAT.fieldOf("yaw").forGetter(WorldVisit::yaw),
        Codec.FLOAT.fieldOf("pitch").forGetter(WorldVisit::pitch),
        GameType.CODEC.fieldOf("mode").forGetter(WorldVisit::mode),
        ServerPlayer.RespawnConfig.CODEC.optionalFieldOf("bed").forGetter(WorldVisit::respawn)
    ).apply(instance, WorldVisit::new));

    static WorldVisit of(ServerPlayer player) {
        return new WorldVisit(player.level().dimension(), player.position(), player.getYRot(), player.getXRot(),
            player.gameMode(), Optional.ofNullable(player.getRespawnConfig()));
    }
}
