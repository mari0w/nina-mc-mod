package com.ninamc;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;

final class XiaobaiBallRenderer extends ItemEntityRenderer {
    XiaobaiBallRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(ItemEntity entity, Frustum frustum, double x, double y, double z, float partialTick) {
        return (!(entity instanceof XiaobaiBall ball) || !ball.isCarried())
            && super.shouldRender(entity, frustum, x, y, z, partialTick);
    }
}
