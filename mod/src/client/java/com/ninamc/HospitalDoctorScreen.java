package com.ninamc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class HospitalDoctorScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("popup/background");
    private static final int PANEL_WIDTH = 302;
    private static final int PANEL_HEIGHT = 134;
    private final HospitalVisit.Menu opened;
    private final List<Button> choices = new ArrayList<>();
    private HospitalDoctor.Style selected;

    HospitalDoctorScreen(HospitalVisit.Menu opened) {
        super(HospitalClient.text("appearance_title"));
        this.opened = opened;
        selected = HospitalDoctor.Style.byIndex(opened.style());
    }

    @Override
    protected void init() {
        choices.clear();
        int x = left();
        int y = top();
        int index = 0;
        for (var style : HospitalDoctor.Style.values()) {
            var choose = Button.builder(styleName(style), button -> chooseStyle(style))
                .bounds(x + 12 + index * 70, y + 78, 63, 19).build();
            choices.add(addRenderableWidget(choose));
            index++;
        }
        chooseStyle(selected);
        addRenderableWidget(Button.builder(HospitalClient.text("pick_up"), button -> sendAndClose(HospitalVisit.PICK_UP))
            .bounds(x + 12, y + 104, 72, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
            .bounds(x + 143, y + 104, 65, 20).build());
        addRenderableWidget(Button.builder(HospitalClient.text("apply_style"), button -> sendAndClose(selected.ordinal()))
            .bounds(x + 215, y + 104, 74, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = left();
        int y = top();
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, x, y, PANEL_WIDTH, PANEL_HEIGHT);
        graphics.centeredText(font, title, x + PANEL_WIDTH / 2, y + 10, 0xffffffff);
        int index = 0;
        for (var style : HospitalDoctor.Style.values()) {
            int left = x + 12 + index * 70;
            if (style == selected) {
                graphics.fill(left, y + 22, left + 63, y + 76, 0x48ffffff);
            }
            portrait(graphics, style, left + 31, y + 25);
            index++;
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private void chooseStyle(HospitalDoctor.Style style) {
        selected = style;
        for (int index = 0; index < choices.size(); index++) {
            choices.get(index).active = index != selected.ordinal();
        }
    }

    private void sendAndClose(int action) {
        HospitalClient.choose(opened.doctor(), action);
        onClose();
    }

    private static void portrait(GuiGraphicsExtractor graphics, HospitalDoctor.Style style, int center, int y) {
        var texture = HospitalDoctorRenderer.texture(style);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, center - 12, y, 32, 32,
            24, 24, 32, 32, 256, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, center - 12, y + 24, 80, 80,
            24, 19, 32, 26, 256, 256);
    }

    private static Component styleName(HospitalDoctor.Style style) {
        return HospitalClient.text("style." + style.id);
    }

    private int left() {
        return (width - PANEL_WIDTH) / 2;
    }

    private int top() {
        return (height - PANEL_HEIGHT) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
