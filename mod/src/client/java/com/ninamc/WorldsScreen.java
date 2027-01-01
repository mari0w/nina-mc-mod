package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class WorldsScreen extends Screen {
    public static final Component TITLE = text("title");
    private static final int WIDTH = 288;
    private final WorldPackets.Menu menu;
    private int page;
    private int panelHeight;

    WorldsScreen(WorldPackets.Menu menu) {
        super(TITLE);
        this.menu = menu;
    }

    static KeyMapping register() {
        ClientPlayNetworking.registerGlobalReceiver(WorldPackets.Menu.TYPE, (menu, context) ->
            ClientPlatform.setScreen(context.client(), new WorldsScreen(menu)));
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.nina_mc_mod.worlds",
            InputConstants.KEY_M, KeyMapping.Category.GAMEPLAY));
    }

    public static boolean available(Minecraft client) {
        return client.player != null && ClientPlayNetworking.canSend(WorldPackets.Open.TYPE);
    }

    public static void open(Minecraft client) {
        if (available(client)) {
            ClientPlatform.setScreen(client, null);
            ClientPlayNetworking.send(new WorldPackets.Open());
        }
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("nina_mc_mod.worlds." + key, args);
    }

    @Override
    protected void init() {
        int rows = Math.clamp((height - 96) / 24, 1, 8);
        int pages = Math.max(1, (menu.worlds().size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        int x = (width - WIDTH) / 2;
        panelHeight = 60 + Math.min(rows, menu.worlds().size()) * 24;
        int y = (height - panelHeight) / 2;
        addRenderableWidget(new StringWidget((width - font.width(TITLE)) / 2, y, font.width(TITLE), 20, TITLE, font));
        if (pages > 1) {
            addRenderableWidget(Button.builder(Component.literal("‹"), button -> {
                page--;
                rebuildWidgets();
            }).bounds(x, y, 30, 20).build()).active = page > 0;
            addRenderableWidget(Button.builder(Component.literal("›"), button -> {
                page++;
                rebuildWidgets();
            }).bounds(x + WIDTH - 30, y, 30, 20).build()).active = page + 1 < pages;
        }
        y += 28;
        for (var world : menu.worlds().stream().skip((long) page * rows).limit(rows).toList()) {
            boolean current = world.id().equals(menu.current());
            var name = world.title();
            var mode = world.home() ? Component.empty() : text(world.isolated() ? "isolated" : "shared");
            var tag = current ? text("current") : text("enter");
            int max = WIDTH - 102 - font.width(mode);
            var label = font.width(name) <= max ? name : Component.literal(font.plainSubstrByWidth(name.getString(), max - 9) + "…");
            addRenderableWidget(new StringWidget(x, y, font.width(label), 20, label, font));
            if (!world.home()) {
                var detail = Component.empty().append(mode).withStyle(world.isolated() ? ChatFormatting.GOLD : ChatFormatting.AQUA);
                addRenderableWidget(new StringWidget(x + max + 4, y, font.width(mode), 20, detail, font));
            }
            var go = addRenderableWidget(Button.builder(tag, button -> {
                ClientPlayNetworking.send(new WorldPackets.Enter(world.id()));
                onClose();
            }).bounds(x + WIDTH - 88, y, 88, 20).build());
            go.active = !current;
            var info = Component.empty().append(name);
            if (!world.home()) {
                info.append("\n").append(text(world.creative() ? "creative" : "survival"));
                if (world.nether()) {
                    info.append(" · ").append(text("nether"));
                }
                if (world.end()) {
                    info.append(" · ").append(text("end"));
                }
            }
            go.setTooltip(Tooltip.create(info));
            y += 24;
        }
        y += 10;
        if (menu.canCreate()) {
            addRenderableWidget(Button.builder(text("new"), button -> ClientPlatform.setScreen(minecraft, new CreateScreen(this)))
                .bounds(x, y, 141, 20).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
            .bounds(menu.canCreate() ? x + 147 : x + 73, y, 141, 20).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        panel(graphics, (width - WIDTH) / 2, (height - panelHeight) / 2, panelHeight);
    }

    private static void panel(GuiGraphicsExtractor graphics, int x, int y, int height) {
        graphics.fill(x - 10, y - 8, x + WIDTH + 10, y + height + 8, 0xC8111111);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static final class CreateScreen extends Screen {
        private final WorldsScreen parent;
        private String name = "";
        private String seed = "";
        private int terrain;
        private boolean isolated;
        private boolean creative;
        private boolean nether = true;
        private boolean end = true;
        private EditBox nameField;
        private Button create;
        private StringWidget hint;

        CreateScreen(WorldsScreen parent) {
            super(text("new"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int x = (width - WIDTH) / 2;
            int y = (height - 212) / 2;
            addRenderableWidget(new StringWidget((width - font.width(title)) / 2, y, font.width(title), 18, title, font));
            nameField = field("name", x, y + 23, name, NinaWorld.NAME_LENGTH);
            nameField.setResponder(value -> {
                name = value;
                update();
            });
            var seedBox = field("seed", x, y + 47, seed, NinaWorld.SEED_LENGTH);
            seedBox.setHint(text("random").copy().withStyle(ChatFormatting.GRAY));
            seedBox.setResponder(value -> seed = value);
            addRenderableWidget(Button.builder(terrainLabel(), button -> {
                terrain = (terrain + 1) % NinaWorld.TERRAINS.size();
                button.setMessage(terrainLabel());
            }).bounds(x, y + 71, WIDTH, 20).build());
            addRenderableWidget(Button.builder(text(creative ? "creative" : "survival"), button -> {
                creative = !creative;
                button.setMessage(text(creative ? "creative" : "survival"));
                update();
            }).bounds(x, y + 95, 141, 20).build());
            addRenderableWidget(Button.builder(text(isolated ? "isolated" : "shared"), button -> {
                isolated = !isolated;
                button.setMessage(text(isolated ? "isolated" : "shared"));
                update();
            }).bounds(x + 147, y + 95, 141, 20).build());
            addRenderableWidget(Button.builder(toggle("nether", nether), button -> {
                nether = !nether;
                button.setMessage(toggle("nether", nether));
            }).bounds(x, y + 119, 141, 20).build()).setTooltip(Tooltip.create(text("portal_hint")));
            addRenderableWidget(Button.builder(toggle("end", end), button -> {
                end = !end;
                button.setMessage(toggle("end", end));
            }).bounds(x + 147, y + 119, 141, 20).build()).setTooltip(Tooltip.create(text("portal_hint")));
            hint = addRenderableWidget(new StringWidget(x, y + 149, WIDTH, 20, Component.empty(), font));
            addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(x, y + 183, 141, 20).build());
            create = addRenderableWidget(Button.builder(text("create"), button -> {
                button.active = false;
                ClientPlayNetworking.send(new WorldPackets.Create(name.strip(), seed.strip(), terrain, isolated, creative, nether, end));
                ClientPlatform.setScreen(minecraft, null);
            }).bounds(x + 147, y + 183, 141, 20).build());
            update();
        }

        private EditBox field(String key, int x, int y, String value, int limit) {
            addRenderableWidget(new StringWidget(x, y, font.width(text(key)), 20, text(key), font));
            var input = addRenderableWidget(new EditBox(font, x + 90, y, WIDTH - 90, 20, text(key)));
            input.setMaxLength(limit);
            input.setValue(value);
            return input;
        }

        private void update() {
            boolean duplicate = parent.menu.worlds().stream().anyMatch(world -> world.title().getString().equalsIgnoreCase(name.strip()));
            create.active = !duplicate && NinaWorld.validName(name.strip());
            var message = duplicate ? "duplicate" : isolated ? "isolated_hint" : creative ? "creative_hint" : "shared_hint";
            var label = text(message).copy().withStyle(duplicate ? ChatFormatting.RED : ChatFormatting.WHITE);
            hint.setMessage(label);
            hint.setX((width - font.width(label)) / 2);
        }

        private Component terrainLabel() {
            return text("terrain", text(NinaWorld.TERRAINS.get(terrain).identifier().getPath()));
        }

        private Component toggle(String key, boolean enabled) {
            return text("toggle", text(key), enabled ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            super.extractBackground(graphics, mouseX, mouseY, delta);
            panel(graphics, (width - WIDTH) / 2, (height - 212) / 2, 203);
        }

        @Override
        protected void setInitialFocus() {
            setInitialFocus(nameField);
        }

        @Override
        public void onClose() {
            ClientPlatform.setScreen(minecraft, parent);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
