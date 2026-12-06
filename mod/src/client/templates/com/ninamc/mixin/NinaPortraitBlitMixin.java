package com.ninamc.mixin;

import com.ninamc.MinimapPortraitState;
import com.ninamc.WardrobePreviewState;
import ${pipelinePackage}.RenderPipeline;
import ${texturePackage}.GpuTextureView;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import ${guiStatePackage}.BlitRenderState;
import ${guiStatePackage}.GuiRenderState;
import ${guiStatePackage}.pip.GuiEntityRenderState;
import ${guiStatePackage}.pip.PictureInPictureRenderState;
import net.minecraft.resources.${identifier};
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PictureInPictureRenderer.class)
abstract class NinaPortraitBlitMixin {
    @Shadow
    private GpuTextureView textureView;

    @Unique
    private static final RenderPipeline NINA_ROUND_PORTRAIT = RenderPipeline.builder(
            NinaRenderPipelinesAccessor.ninaGuiTexturedSnippet())
        .withLocation(${identifier}.fromNamespaceAndPath("nina_mc_mod", "pipeline/minimap_portrait"))
        .withFragmentShader(${identifier}.fromNamespaceAndPath("nina_mc_mod", "core/minimap_portrait"))
        .build();

    @Unique
    private static final RenderPipeline NINA_WARDROBE_PREVIEW = RenderPipeline.builder(
            NinaRenderPipelinesAccessor.ninaGuiTexturedSnippet())
        .withLocation(${identifier}.fromNamespaceAndPath("nina_mc_mod", "pipeline/wardrobe_preview"))
        .withFragmentShader(${identifier}.fromNamespaceAndPath("nina_mc_mod", "core/wardrobe_preview"))
        .build();

    @ModifyVariable(method = "prepare", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int ninaPortraitResolution(int guiScale, PictureInPictureRenderState state) {
        return ninaRing(state) != 0 || ninaIsWardrobe(state) ? guiScale * 2 : guiScale;
    }

    @Inject(method = "blitTexture", at = @At("HEAD"), cancellable = true)
    private void ninaBlitPortrait(PictureInPictureRenderState state, GuiRenderState gui, CallbackInfo callback) {
        int ring = ninaRing(state);
        boolean wardrobe = ninaIsWardrobe(state);
        if (ring == 0 && !wardrobe) {
            return;
        }
        var texture = ${portraitTextureSetup};
        gui.${submitPortraitBlit}(new BlitRenderState(wardrobe ? NINA_WARDROBE_PREVIEW : NINA_ROUND_PORTRAIT,
            texture, new Matrix3x2f(state.pose()),
            state.x0(), state.y0(), state.x1(), state.y1(), 0f, 1f, 1f, 0f, wardrobe ? -1 : ring, state.scissorArea()));
        callback.cancel();
    }

    @Unique
    private static boolean ninaIsWardrobe(PictureInPictureRenderState state) {
        return state instanceof GuiEntityRenderState entity && entity.renderState() instanceof WardrobePreviewState;
    }

    @Unique
    private static int ninaRing(PictureInPictureRenderState state) {
        return state instanceof GuiEntityRenderState entity
            ? ((MinimapPortraitState) entity.renderState()).ninaPortraitRing() : 0;
    }
}
