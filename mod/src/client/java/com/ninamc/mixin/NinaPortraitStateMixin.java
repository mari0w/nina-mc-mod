package com.ninamc.mixin;

import com.ninamc.MinimapPortraitState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
abstract class NinaPortraitStateMixin implements MinimapPortraitState {
    @Unique
    private int ninaPortraitRing;

    @Override
    public int ninaPortraitRing() {
        return ninaPortraitRing;
    }

    @Override
    public void ninaSetPortraitRing(int color) {
        ninaPortraitRing = color;
    }
}
