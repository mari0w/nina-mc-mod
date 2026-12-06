package com.ninamc.mixin;

import com.ninamc.HospitalClient;
import com.ninamc.HospitalRecovery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(AvatarRenderer.class)
abstract class HospitalHandMixin {
    @ModifyVariable(method = "renderHand", at = @At("HEAD"), argsOnly = true)
    private ModelPart nina$showHand(ModelPart arm) {
        arm.skipDraw = false;
        return arm;
    }

    @ModifyVariable(method = "renderHand", at = @At("HEAD"), argsOnly = true)
    private Identifier nina$bandageHand(Identifier skin) {
        var player = Minecraft.getInstance().player;
        return HospitalRecovery.isPatient(player)
            ? HospitalClient.bandageTexture(player.getSkin().model() == PlayerModelType.SLIM) : skin;
    }
}
