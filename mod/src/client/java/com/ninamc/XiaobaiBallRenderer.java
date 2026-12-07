package com.ninamc;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;

final class XiaobaiBallRenderer extends ItemEntityRenderer {
    XiaobaiBallRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void extractRenderState(ItemEntity entity, ItemEntityRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        if (entity instanceof XiaobaiBall ball && ball.isCarried()) {
            state.ageInTicks = 0;
            state.bobOffset = -Mth.HALF_PI;
            state.shadowRadius = 0;
            state.shadowPieces.clear();
        }
    }
}
