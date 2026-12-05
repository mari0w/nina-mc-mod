package com.ninamc;

import com.ninamc.core.MinimapGrid;
import net.minecraft.client.renderer.texture.DynamicTexture;

final class MinimapTerrainTexture extends DynamicTexture {
    MinimapTerrainTexture() {
        super("Nina minimap", MinimapGrid.SAMPLES, MinimapGrid.SAMPLES, false);
        ${minimapTextureFilter}
    }
}
