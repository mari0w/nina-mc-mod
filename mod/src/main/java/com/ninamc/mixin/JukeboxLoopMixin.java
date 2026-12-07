package com.ninamc.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(JukeboxBlockEntity.class)
abstract class JukeboxLoopMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private static void nina$loopRecord(Level level, BlockPos pos, BlockState state,
                                      JukeboxBlockEntity jukebox, CallbackInfo callback) {
        if (!(level instanceof ServerLevel)) {
            return;
        }

        var player = jukebox.getSongPlayer();
        var song = player.getSong();
        if (song == null || player.getTicksSinceSongStarted() >= song.lengthInTicks()) {
            jukebox.tryForcePlaySong();
        }
    }
}
