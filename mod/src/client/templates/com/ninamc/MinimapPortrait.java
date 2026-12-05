package com.ninamc;

import com.ninamc.core.MinimapIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class MinimapPortrait {
    private MinimapPortrait() {
    }

    static boolean draw(${hudGraphics} graphics, Minecraft client, int left, int top,
                        LivingEntity entity, MinimapIcon icon, int ring) {
        var renderer = client.getEntityRenderDispatcher().getRenderer(entity);
        if (!(renderer.createRenderState(entity, 1f) instanceof LivingEntityRenderState state)) {
            return false;
        }
        state.nameTag = null;
        state.displayFireAnimation = false;
        state.hasRedOverlay = false;
        state.isUpsideDown = false;
        state.isInWater = false;
        state.pose = Pose.STANDING;
        state.bodyRot = 180f;
        state.yRot = 0f;
        state.xRot = 0f;
        state.walkAnimationSpeed = 0f;
        state.deathTime = 0f;
        ${portraitStateLighting}
        ((MinimapPortraitState) state).ninaSetPortraitRing(ring);

        float zoom = 4.4f / Math.max(0.3f, Math.max(state.boundingBoxWidth, state.boundingBoxHeight));
        float verticalCenter = state.boundingBoxHeight / 2f;
        if (icon.portraitScale() > 0) {
            zoom = icon.portraitScale() / Math.max(0.3f, state.scale);
            verticalCenter = entity.getEyeHeight() + icon.portraitEyeOffset() * state.scale;
        }
        int size = MinimapIcon.DISPLAY_SIZE;
        graphics.${submitPortraitEntity}(state, zoom, new Vector3f(0f, verticalCenter, 0f),
            new Quaternionf().rotateZ((float) Math.PI), new Quaternionf(), left, top, left + size, top + size);
        return true;
    }
}
