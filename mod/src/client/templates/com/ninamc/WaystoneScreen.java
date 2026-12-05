package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
${keyEventImport}

final class WaystoneScreen extends Screen {
    private static final int LINE_HEIGHT = 24;
    private static final int MAX_WIDTH = 282;
    private final WaystonePackets.Menu menu;
    private final List<Button> rows = new ArrayList<>();
    private Button action;
    private int first;
    private int focusedIndex;
    private int perPage;
    private int panelHeight;
    private int panelWidth;

    WaystoneScreen(WaystonePackets.Menu menu) {
        super(Component.translatable("nina_mc_mod.waystone.depart", menu.origin().title()));
        this.menu = menu;
    }

    @Override
    protected void init() {
        rows.clear();
        panelWidth = Math.min(width - 28, MAX_WIDTH);
        int x = (width - panelWidth) / 2;
        perPage = Math.clamp((height - 92) / LINE_HEIGHT, 1, 7);
        int size = menu.destinations().size();
        focusedIndex = Math.clamp(focusedIndex, 0, Math.max(0, size - 1));
        first = focusedIndex / perPage * perPage;
        int visible = Math.min(size - first, perPage);
        panelHeight = 63 + Math.clamp(size, 1, perPage) * LINE_HEIGHT;
        int y = (height - panelHeight) / 2;

        var heading = Component.empty().append(fit(getTitle(), panelWidth)).withColor(0xB5E9D8);
        addRenderableWidget(new StringWidget(x, y, panelWidth, 18, heading, font));
        int listY = y + 24;
        if (visible == 0) {
            var empty = Component.translatable("nina_mc_mod.waystone.empty").withStyle(ChatFormatting.GRAY);
            addRenderableWidget(new StringWidget(x, listY, panelWidth, 20, fit(empty, panelWidth), font));
        }
        for (int index = first; index < first + visible; index++) {
            var stone = menu.destinations().get(index);
            var pos = stone.pos();
            var details = Component.literal("  ·  ").append(dimensionName(stone.dimension()))
                .append("  ·  " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
            var location = fit(details, Math.max(0, panelWidth - 64)).copy().withStyle(ChatFormatting.GRAY);
            var message = Component.empty().append(fit(stone.title(), panelWidth - 18 - font.width(location)))
                .append(location);
            var button = Button.builder(message, clicked -> travel(stone))
                .bounds(x, listY + (index - first) * LINE_HEIGHT, panelWidth, 20).build();
            rows.add(addRenderableWidget(button));
        }

        int footer = y + panelHeight - 25;
        var actionLabel = menu.canRename() ? Component.translatable("nina_mc_mod.waystone.rename") : CommonComponents.GUI_BACK;
        action = addRenderableWidget(Button.builder(actionLabel, button -> {
            if (menu.canRename()) {
                ClientPlatform.setScreen(minecraft, new NameScreen(this));
            } else {
                onClose();
            }
        }).bounds(x + (panelWidth - 108) / 2, footer, 108, 20).build());
        if (size > perPage) {
            var previous = addRenderableWidget(Button.builder(Component.literal("‹"), button -> select(first - perPage))
                .bounds(x, footer, 28, 20).build());
            previous.active = first > 0;
            var next = addRenderableWidget(Button.builder(Component.literal("›"), button -> select(first + perPage))
                .bounds(x + panelWidth - 28, footer, 28, 20).build());
            next.active = first + visible < size;
        }
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(rows.isEmpty() ? action : rows.get(focusedIndex - first));
    }

    @Override
    public void ${screenBackground}(${hudGraphics} graphics, int mouseX, int mouseY, float tickDelta) {
        super.${screenBackground}(graphics, mouseX, mouseY, tickDelta);
        int x = (width - panelWidth) / 2;
        int y = (height - panelHeight) / 2;
        graphics.fill(x - 8, y - 7, x + panelWidth + 8, y + panelHeight + 3, 0xE517211F);
        graphics.fill(x - 8, y - 7, x + panelWidth + 8, y - 6, 0xFF74AC9C);
        graphics.fill(x, y + 19, x + panelWidth, y + 20, 0x385DAC97);
    }

    @Override
    public boolean keyPressed(${keyEventParameters}) {
        int key = ${keyEventCode};
        int row = rows.indexOf(getFocused());
        if (row >= 0) {
            focusedIndex = first + row;
            if (key == InputConstants.KEY_UP && row == 0 && first > 0) {
                select(first - 1);
                return true;
            }
            if (key == InputConstants.KEY_DOWN && row == rows.size() - 1) {
                if (focusedIndex + 1 < menu.destinations().size()) {
                    select(focusedIndex + 1);
                } else {
                    setInitialFocus(action);
                }
                return true;
            }
            if (key == InputConstants.KEY_RIGHT) {
                setInitialFocus(action);
                return true;
            }
        } else if (getFocused() == action && key == InputConstants.KEY_UP && !rows.isEmpty()) {
            setInitialFocus(rows.get(focusedIndex - first));
            return true;
        }
        return super.keyPressed(${keyEventArguments});
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void select(int index) {
        focusedIndex = index;
        rebuildWidgets();
    }

    private Component fit(Component value, int maxWidth) {
        if (font.width(value) <= maxWidth) {
            return value;
        }
        return Component.literal(font.plainSubstrByWidth(value.getString(), Math.max(0, maxWidth - font.width("…"))) + "…");
    }

    private static Component dimensionName(ResourceKey<Level> dimension) {
        if (dimension.equals(Level.OVERWORLD)) {
            return Component.translatable("nina_mc_mod.waystone.overworld");
        }
        if (dimension.equals(Level.NETHER)) {
            return Component.translatable("nina_mc_mod.waystone.nether");
        }
        if (dimension.equals(Level.END)) {
            return Component.translatable("nina_mc_mod.waystone.end");
        }
        return Component.literal(dimension.${resourceKeyIdentifier}().toString());
    }

    private void travel(WaystoneData target) {
        if (ClientPlayNetworking.canSend(WaystonePackets.Travel.TYPE)) {
            ClientPlayNetworking.send(new WaystonePackets.Travel(menu.origin().id(), target.id()));
        }
        onClose();
    }

    private static final class NameScreen extends Screen {
        private final WaystoneScreen parent;
        private EditBox name;

        NameScreen(WaystoneScreen parent) {
            super(Component.translatable("nina_mc_mod.waystone.rename"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int panelWidth = Math.min(width - 28, 226);
            int x = (width - panelWidth) / 2;
            int y = (height - 86) / 2;
            addRenderableWidget(new StringWidget(x, y, panelWidth, 18, getTitle(), font));
            name = addRenderableWidget(new EditBox(font, x, y + 23, panelWidth, 20, getTitle()));
            name.setMaxLength(WaystoneData.MAX_NAME_LENGTH);
            name.setHint(Component.translatable("block.nina_mc_mod.waystone").withStyle(ChatFormatting.GRAY));
            name.setValue(parent.menu.origin().name());
            name.setHighlightPos(0);
            int buttonWidth = (panelWidth - 6) / 2;
            addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(x, y + 53, buttonWidth, 20).build());
            addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> save())
                .bounds(x + panelWidth - buttonWidth, y + 53, buttonWidth, 20).build());
        }

        @Override
        protected void setInitialFocus() {
            setInitialFocus(name);
        }

        @Override
        public boolean keyPressed(${keyEventParameters}) {
            if (getFocused() == name && (${keyEventCode} == InputConstants.KEY_RETURN
                || ${keyEventCode} == InputConstants.KEY_NUMPADENTER)) {
                save();
                return true;
            }
            return super.keyPressed(${keyEventArguments});
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void onClose() {
            ClientPlatform.setScreen(minecraft, parent);
        }

        private void save() {
            if (ClientPlayNetworking.canSend(WaystonePackets.Rename.TYPE)) {
                ClientPlayNetworking.send(new WaystonePackets.Rename(parent.menu.origin().id(), name.getValue()));
            }
            super.onClose();
        }
    }
}
