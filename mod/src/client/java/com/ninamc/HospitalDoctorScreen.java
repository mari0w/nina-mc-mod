package com.ninamc;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class HospitalDoctorScreen extends Screen {
    private static final int PAPER = 0xff162b2c;
    private static final int BORDER = 0xff395958;
    private static final int TITLE = 0xffeff6f1;
    private static final int MUTED = 0xffadc5c0;
    private static final int ACCENT = 0xff76ceb6;
    private static final int CONSULT_WIDTH = 260;
    private static final int APPEARANCE_WIDTH = 302;
    private static final int PANEL_HEIGHT = 146;
    private final HospitalVisit.Menu opened;
    private final List<Button> choices = new ArrayList<>();
    private HospitalDoctor.Style selected;
    private int mode;
    private int confirmationTicks;

    HospitalDoctorScreen(HospitalVisit.Menu opened) {
        super(HospitalClient.text(opened.mode() == HospitalVisit.APPEARANCE ? "appearance_title" : "consultation_title"));
        this.opened = opened;
        mode = opened.mode();
        selected = HospitalDoctor.Style.byIndex(opened.style());
    }

    @Override
    protected void init() {
        choices.clear();
        int x = left();
        int y = top();
        if (mode == HospitalVisit.APPEARANCE) {
            int index = 0;
            for (var style : HospitalDoctor.Style.values()) {
                var choose = Button.builder(styleName(style), button -> chooseStyle(style))
                    .bounds(x + 12 + index * 70, y + 91, 63, 19).build();
                choices.add(addRenderableWidget(choose));
                index++;
            }
            chooseStyle(selected);
            addRenderableWidget(Button.builder(HospitalClient.text("pick_up"), button -> sendAndClose(HospitalVisit.PICK_UP))
                .bounds(x + 12, y + 119, 72, 20).build());
            addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(x + 143, y + 119, 65, 20).build());
            addRenderableWidget(Button.builder(HospitalClient.text("apply_style"), button -> sendAndClose(selected.ordinal()))
                .bounds(x + 215, y + 119, 74, 20).build());
        } else if (mode == HospitalVisit.CONSULTATION) {
            addRenderableWidget(Button.builder(HospitalClient.text("close"), button -> onClose())
                .bounds(x + 73, y + 116, 78, 20).build());
            addRenderableWidget(Button.builder(HospitalClient.text("start_treatment"), button -> {
                send(HospitalVisit.START_TREATMENT);
                button.active = false;
                confirmationTicks = 40;
            }).bounds(x + 159, y + 116, 87, 20).build());
        } else {
            addRenderableWidget(Button.builder(HospitalClient.text("close"), button -> onClose())
                .bounds(x + 159, y + 116, 87, 20).build());
        }
    }

    @Override
    public void tick() {
        if (confirmationTicks > 0) {
            if (HospitalHud.remaining(minecraft) > 0) {
                mode = HospitalVisit.TREATING;
                confirmationTicks = 0;
                rebuildWidgets();
            } else if (--confirmationTicks == 0) {
                rebuildWidgets();
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x650f1718);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = left();
        int y = top();
        int w = panelWidth();
        graphics.fill(x - 1, y - 1, x + w + 1, y + PANEL_HEIGHT + 1, BORDER);
        graphics.fill(x, y, x + w, y + PANEL_HEIGHT, PAPER);
        graphics.fill(x, y, x + w, y + 2, ACCENT);
        graphics.text(font, title, x + 12, y + 12, TITLE, false);
        graphics.fill(x + 12, y + 29, x + w - 12, y + 30, BORDER);
        if (mode == HospitalVisit.APPEARANCE) {
            int index = 0;
            for (var style : HospitalDoctor.Style.values()) {
                portrait(graphics, style, x + 12 + index * 70, y + 35, 63, 53, style == selected);
                index++;
            }
        } else {
            portrait(graphics, selected, x + 12, y + 39, 49, 55, true);
            graphics.text(font, styleName(selected), x + 73, y + 40, TITLE, false);
            if (mode == HospitalVisit.CONSULTATION) {
                graphics.text(font, HospitalClient.text("consult_status"), x + 73, y + 57, MUTED, false);
                graphics.text(font, HospitalClient.text("consult_duration"), x + 73, y + 73, ACCENT, false);
                graphics.text(font, HospitalClient.text("consult_outcome"), x + 73, y + 91, MUTED, false);
            } else if (HospitalHud.remaining(minecraft) > 0) {
                HospitalHud.progress(graphics, font, x + 73, y + 63, 173, HospitalHud.remaining(minecraft));
                graphics.text(font, HospitalClient.text("progress_continues"), x + 73, y + 93, MUTED, false);
            } else {
                graphics.text(font, HospitalClient.text("recovered"), x + 73, y + 65, ACCENT, false);
            }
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
        send(action);
        onClose();
    }

    private void send(int action) {
        if (ClientPlayNetworking.canSend(HospitalVisit.Choose.TYPE)) {
            ClientPlayNetworking.send(new HospitalVisit.Choose(opened.doctor(), action));
        }
    }

    private static void portrait(GuiGraphicsExtractor graphics, HospitalDoctor.Style style, int x, int y,
                          int width, int height, boolean highlighted) {
        graphics.fill(x, y, x + width, y + height, highlighted ? ACCENT : BORDER);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xff233f3f);
        var texture = HospitalDoctorRenderer.texture(style);
        int center = x + width / 2;
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, center - 12, y + 5, 32, 32,
            24, 24, 32, 32, 256, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, center - 12, y + 29, 80, 80,
            24, 19, 32, 26, 256, 256);
    }

    private static Component styleName(HospitalDoctor.Style style) {
        return HospitalClient.text("style." + style.id);
    }

    private int panelWidth() {
        return mode == HospitalVisit.APPEARANCE ? APPEARANCE_WIDTH : CONSULT_WIDTH;
    }

    private int left() {
        return (width - panelWidth()) / 2;
    }

    private int top() {
        return (height - PANEL_HEIGHT) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
