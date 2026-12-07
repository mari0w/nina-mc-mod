package com.ninamc.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientLevel.class)
public interface NinaJukeboxClientLevelAccessor {
    @Accessor("levelEventHandler")
    LevelEventHandler nina$getLevelEventHandler();
}
