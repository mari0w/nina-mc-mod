package com.ninamc.mixin;

import com.ninamc.NinaGamepadScreen;
import com.ninamc.NinaSettingsScreen;
import com.ninamc.WorldsScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(OptionsScreen.class)
abstract class NinaOptionsScreenMixin extends Screen {
    protected NinaOptionsScreenMixin(Component title) {
        super(title);
    }

    @ModifyArg(method = "init", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToFooter(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
    private LayoutElement nina$addSettingsButton(LayoutElement footer) {
        if (!(footer instanceof Button done)) {
            return footer;
        }
        int gap = 6;
        boolean worlds = WorldsScreen.available(minecraft);
        int columns = worlds ? 4 : 3;
        int width = (done.getWidth() + 30 - gap * (columns - 1)) / columns;
        done.setWidth(width);
        var row = LinearLayout.horizontal().spacing(gap);
        row.addChild(Button.builder(NinaSettingsScreen.TITLE,
            button -> NinaSettingsScreen.open(minecraft, this)).width(width).build());
        row.addChild(Button.builder(NinaGamepadScreen.TITLE,
            button -> NinaGamepadScreen.open(minecraft, this)).width(width).build());
        if (worlds) {
            row.addChild(Button.builder(WorldsScreen.TITLE,
                button -> WorldsScreen.open(minecraft)).width(width).build());
        }
        row.addChild(done);
        return row;
    }
}
