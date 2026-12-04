package com.ninamc.mixin;

import com.ninamc.ControllerKey;
import com.ninamc.NinaClient;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
abstract class NinaControllerKeyMixin implements ControllerKey {
    @Shadow private int clickCount;

    @Override
    public void nina$click() {
        clickCount++;
    }

    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    private void nina$includeController(CallbackInfoReturnable<Boolean> result) {
        if (NinaClient.controllerHeld((KeyMapping) (Object) this)) {
            result.setReturnValue(true);
        }
    }
}
