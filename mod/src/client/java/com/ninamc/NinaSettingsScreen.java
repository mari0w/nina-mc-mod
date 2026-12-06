package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import com.ninamc.core.Settings;
import com.ninamc.core.Settings.GamepadBinding;
import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class NinaSettingsScreen extends KeyboardBindingScreen {
    public static final Component TITLE = Component.translatable("nina_mc_mod.settings.title");
    private static final int PANEL_WIDTH = 300;
    private static final int INPUT_WIDTH = 150;
    private static final int ROW_HEIGHT = 20;
    private static final int WIDGET_HEIGHT = 20;

    private final Screen parent;
    private InputConstants.Key sortKey;
    private InputConstants.Key chainKey;
    private InputConstants.Key lightLevelsKey;
    private String sortGamepad;
    private String chainGamepad;
    private String limit;
    private String treeLimit;
    private boolean minimapEnabled;
    private boolean lightLevelsEnabled;
    private boolean friendlyFireEnabled;
    private boolean furnitureOutlineEnabled;
    private Button sortKeyButton;
    private Button chainKeyButton;
    private Button lightLevelsKeyButton;
    private Button capturing;
    private EditBox sortGamepadBox;
    private EditBox chainGamepadBox;
    private EditBox limitBox;
    private EditBox treeLimitBox;
    private Button minimapToggle;
    private Button lightLevelsToggle;
    private Button friendlyFireToggle;
    private Button furnitureOutlineToggle;
    private StringWidget status;

    private NinaSettingsScreen(Screen parent) {
        super(TITLE);
        this.parent = parent;
        setDraft(NinaMod.settings());
    }

    public static void open(Minecraft client, Screen parent) {
        ClientPlatform.setScreen(client, new NinaSettingsScreen(parent));
    }

    @Override
    protected void init() {
        int left = (width - PANEL_WIDTH) / 2;
        int top = Math.max(23, (height - 193) / 2);
        int inputX = left + PANEL_WIDTH - INPUT_WIDTH;
        capturing = null;

        addRenderableWidget(new StringWidget(left, top - 23, PANEL_WIDTH, 18, TITLE, font));
        addLabel("sort_key", left, top);
        sortKeyButton = addKeyButton(sortKey, inputX, top, INPUT_WIDTH);
        addLabel("sort_gamepad", left, top + ROW_HEIGHT);
        sortGamepadBox = addField("sort_gamepad", sortGamepad, value -> sortGamepad = value,
            inputX, top + ROW_HEIGHT, 256);
        addLabel("chain_key", left, top + ROW_HEIGHT * 2);
        chainKeyButton = addKeyButton(chainKey, inputX, top + ROW_HEIGHT * 2, INPUT_WIDTH);
        addLabel("chain_gamepad", left, top + ROW_HEIGHT * 3);
        chainGamepadBox = addField("chain_gamepad", chainGamepad, value -> chainGamepad = value,
            inputX, top + ROW_HEIGHT * 3, 256);
        addLabel("chain_limit", left, top + ROW_HEIGHT * 4);
        limitBox = addField("chain_limit", limit, value -> limit = value, inputX, top + ROW_HEIGHT * 4, 3);
        addLabel("tree_limit", left, top + ROW_HEIGHT * 5);
        treeLimitBox = addField("tree_limit", treeLimit, value -> treeLimit = value, inputX, top + ROW_HEIGHT * 5, 3);
        int worldOptionsRow = top + ROW_HEIGHT * 6;
        addLabel("minimap", left, worldOptionsRow);
        minimapToggle = addRenderableWidget(Button.builder(minimapToggleText(), button -> {
            minimapEnabled = !minimapEnabled;
            button.setMessage(minimapToggleText());
        }).bounds(left + 91, worldOptionsRow, 52, WIDGET_HEIGHT).build());
        addLabel("friendly_fire", inputX, worldOptionsRow);
        friendlyFireToggle = addRenderableWidget(Button.builder(friendlyFireToggleText(), button -> {
            friendlyFireEnabled = !friendlyFireEnabled;
            button.setMessage(friendlyFireToggleText());
        }).bounds(inputX + 94, worldOptionsRow, 56, WIDGET_HEIGHT).build());
        friendlyFireToggle.setTooltip(Tooltip.create(Component.translatable("nina_mc_mod.settings.friendly_fire_help")));
        int lightRow = top + ROW_HEIGHT * 7;
        addLabel("light_levels", left, lightRow);
        lightLevelsKeyButton = addKeyButton(lightLevelsKey, inputX, lightRow, 72);
        lightLevelsToggle = addRenderableWidget(Button.builder(lightLevelsToggleText(), button -> {
            lightLevelsEnabled = !lightLevelsEnabled;
            button.setMessage(lightLevelsToggleText());
        }).bounds(inputX + 78, lightRow, INPUT_WIDTH - 78, WIDGET_HEIGHT).build());
        lightLevelsToggle.setTooltip(Tooltip.create(Component.translatable("nina_mc_mod.settings.light_levels_help")));

        int outlineRow = top + ROW_HEIGHT * 8;
        addLabel("furniture_outline", left, outlineRow);
        furnitureOutlineToggle = addRenderableWidget(Button.builder(furnitureOutlineToggleText(), button -> {
            furnitureOutlineEnabled = !furnitureOutlineEnabled;
            button.setMessage(furnitureOutlineToggleText());
        }).bounds(inputX, outlineRow, INPUT_WIDTH, WIDGET_HEIGHT).build());
        furnitureOutlineToggle.setTooltip(Tooltip.create(Component.translatable("nina_mc_mod.settings.furniture_outline_help")));

        Tooltip controllerHelp = Tooltip.create(Component.translatable("nina_mc_mod.settings.gamepad_help"));
        sortGamepadBox.setTooltip(controllerHelp);
        chainGamepadBox.setTooltip(controllerHelp);
        limitBox.setTooltip(Tooltip.create(Component.translatable("nina_mc_mod.settings.limit_help")));
        treeLimitBox.setTooltip(Tooltip.create(Component.translatable("nina_mc_mod.settings.tree_limit_help")));

        int statusRow = top + ROW_HEIGHT * 9;
        status = addRenderableWidget(new StringWidget(left, statusRow, PANEL_WIDTH, 14, CommonComponents.EMPTY, font));
        int footer = statusRow + 16;
        addRenderableWidget(Button.builder(Component.translatable("controls.resetAll"), button -> resetDraft())
            .bounds(left, footer, 96, WIDGET_HEIGHT).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
            .bounds(left + 102, footer, 96, WIDGET_HEIGHT).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> save())
            .bounds(left + 204, footer, 96, WIDGET_HEIGHT).build());
    }

    private Component minimapToggleText() {
        return Component.translatable(minimapEnabled ? "options.on" : "options.off");
    }

    private Component lightLevelsToggleText() {
        return Component.translatable(lightLevelsEnabled ? "options.on" : "options.off");
    }

    private Component friendlyFireToggleText() {
        return Component.translatable(friendlyFireEnabled ? "options.on" : "options.off");
    }

    private Component furnitureOutlineToggleText() {
        return Component.translatable(furnitureOutlineEnabled ? "options.on" : "options.off");
    }

    private void addLabel(String name, int left, int y) {
        Component label = Component.translatable("nina_mc_mod.settings." + name);
        addRenderableWidget(new StringWidget(left, y, font.width(label), WIDGET_HEIGHT, label, font));
    }

    private Button addKeyButton(InputConstants.Key key, int x, int y, int width) {
        return addRenderableWidget(Button.builder(key.getDisplayName(), button -> {
            capturing = button;
            updateKeyLabels();
        }).bounds(x, y, width, WIDGET_HEIGHT).build());
    }

    private EditBox addField(String name, String value, Consumer<String> onChange, int x, int y, int maxLength) {
        EditBox box = new EditBox(font, x, y, INPUT_WIDTH, WIDGET_HEIGHT,
            Component.translatable("nina_mc_mod.settings." + name));
        box.setMaxLength(maxLength);
        box.setValue(value);
        box.setResponder(onChange);
        return addRenderableWidget(box);
    }

    @Override
    boolean captureKey(InputConstants.Key key) {
        if (capturing == null) {
            return false;
        }
        if (key.getValue() != InputConstants.KEY_ESCAPE) {
            if (!ClientPlatform.isKeyboardKey(key)) {
                return true;
            }
            if (capturing == sortKeyButton) {
                sortKey = key;
            } else if (capturing == chainKeyButton) {
                chainKey = key;
            } else {
                lightLevelsKey = key;
            }
        }
        capturing = null;
        updateKeyLabels();
        return true;
    }

    private void updateKeyLabels() {
        Component prompt = Component.translatable("nina_mc_mod.settings.press_key");
        sortKeyButton.setMessage(capturing == sortKeyButton ? prompt : sortKey.getDisplayName());
        chainKeyButton.setMessage(capturing == chainKeyButton ? prompt : chainKey.getDisplayName());
        lightLevelsKeyButton.setMessage(capturing == lightLevelsKeyButton ? prompt : lightLevelsKey.getDisplayName());
    }

    private void setDraft(Settings settings) {
        sortKey = ClientPlatform.keyboardKey(settings.sortKey(), Settings.DEFAULT_SORT_KEY);
        chainKey = ClientPlatform.keyboardKey(settings.chainKey(), Settings.DEFAULT_CHAIN_KEY);
        lightLevelsKey = ClientPlatform.keyboardKey(settings.lightLevelsKey(), Settings.DEFAULT_LIGHT_LEVELS_KEY);
        sortGamepad = settings.sortGamepad().propertyValue();
        chainGamepad = settings.chainGamepad().propertyValue();
        limit = Integer.toString(settings.chainLimit());
        treeLimit = Integer.toString(settings.treeLimit());
        minimapEnabled = settings.minimapEnabled();
        lightLevelsEnabled = settings.lightLevelsEnabled();
        friendlyFireEnabled = settings.friendlyFireEnabled();
        furnitureOutlineEnabled = settings.furnitureOutlineEnabled();
    }

    private void resetDraft() {
        setDraft(Settings.from(Settings.defaults()));
        sortGamepadBox.setValue(sortGamepad);
        chainGamepadBox.setValue(chainGamepad);
        limitBox.setValue(limit);
        treeLimitBox.setValue(treeLimit);
        minimapToggle.setMessage(minimapToggleText());
        lightLevelsToggle.setMessage(lightLevelsToggleText());
        friendlyFireToggle.setMessage(friendlyFireToggleText());
        furnitureOutlineToggle.setMessage(furnitureOutlineToggleText());
        capturing = null;
        updateKeyLabels();
        status.setMessage(CommonComponents.EMPTY);
    }

    private void save() {
        int chainLimit = parseLimit(limit, Settings.MAX_CHAIN_LIMIT);
        if (chainLimit == 0) {
            showError("invalid_limit", Settings.MAX_CHAIN_LIMIT);
            return;
        }
        int treeChainLimit = parseLimit(treeLimit, Settings.MAX_TREE_LIMIT);
        if (treeChainLimit == 0) {
            showError("invalid_limit", Settings.MAX_TREE_LIMIT);
            return;
        }
        Settings updated;
        try {
            updated = new Settings(chainLimit, treeChainLimit, sortKey.getName(), chainKey.getName(),
                GamepadBinding.parse(sortGamepad), GamepadBinding.parse(chainGamepad),
                minimapEnabled, NinaMod.settings().gamepadControls(), lightLevelsKey.getName(),
                lightLevelsEnabled, friendlyFireEnabled, furnitureOutlineEnabled);
        } catch (IllegalArgumentException invalidGamepad) {
            showError("invalid_gamepad");
            return;
        }

        try {
            NinaMod.saveSettings(updated);
            onClose();
        } catch (IOException error) {
            NinaMod.LOGGER.warn("Could not save Nina settings", error);
            showError("save_failed");
        }
    }

    private static int parseLimit(String value, int max) {
        try {
            int count = Integer.parseInt(value.trim());
            return count >= 1 && count <= max ? count : 0;
        } catch (NumberFormatException invalidNumber) {
            return 0;
        }
    }

    private void showError(String name, Object... arguments) {
        status.setMessage(Component.translatable("nina_mc_mod.settings." + name, arguments).withStyle(ChatFormatting.RED));
    }

    @Override
    public void onClose() {
        ClientPlatform.setScreen(minecraft, parent);
    }
}
