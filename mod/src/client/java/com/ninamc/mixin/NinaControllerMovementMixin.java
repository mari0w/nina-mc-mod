package com.ninamc.mixin;

import com.ninamc.NinaClient;
import com.ninamc.HandHoldingClient;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
abstract class NinaControllerMovementMixin extends ClientInput {
    @ModifyArg(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Input;<init>(ZZZZZZZ)V"), index = 5)
    private boolean nina$includeControllerSneak(boolean keyboardSneaking) {
        return keyboardSneaking || NinaClient.controllerSneaking();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void nina$includeStick(CallbackInfo callback) {
        var follow = HandHoldingClient.follow(keyPresses);
        if (follow != null) {
            moveVector = follow.movement();
            keyPresses = follow.input();
            return;
        }
        var stick = NinaClient.controllerMovement();
        if (stick.x() == 0 && stick.y() == 0) {
            return;
        }
        float x = moveVector.x - stick.x();
        float y = moveVector.y - stick.y();
        moveVector = new Vec2(x, y);
        if (moveVector.lengthSquared() > 1) {
            moveVector = moveVector.normalized();
        }
        keyPresses = new Input(y > 0, y < 0, x > 0, x < 0, keyPresses.jump(), keyPresses.shift(), keyPresses.sprint());
    }
}
