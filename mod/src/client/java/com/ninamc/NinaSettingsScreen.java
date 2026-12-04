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
    private static final int ROW_HEIGHT = 22;
    private static final int WIDGET_HEIGHT = 20;

    private final Screen parent;
    private InputConstants.Key sortKey;
    private InputConstants.Key chainKey;
    private String sortGamepad;
    private String chainGamepad;
    private String limit;
    private String minimapFriends;
    private boolean minimapEnabled;
    private Button sortKeyButton;
    private Button chainKeyButton;
    private Button capturing;
    private EditBox sortGamepadBox;
    private EditBox chainGamepadBox;
    private EditBox limitBox;
    private EditBox minimapFriendsBox;
    private Button minimapToggle;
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
        int top = Math.max(24, (height - 179) / 2);
        int inputX = left + PANEL_WIDTH - INPUT_WIDTH;
        capturing = null;

        addRenderableWidget(new StringWidget(left, top - 23, PANEL_WIDTH, 18, TITLE, font));
        addLabel("sort_key", left, top);
        sortKeyButton = addKeyButton(sortKey, inputX, top);
        addLabel("sort_gamepad", left, top + ROW_HEIGHT);
        sortGamepadBox = addField("sort_gamepad", sortGamepad, value -> sortGamepad = value,
            inputX, top + ROW_HEIGHT, 256);
        addLabel("chain_key", left, top + ROW_HEIGHT * 2);
        chainKeyButton = addKeyButton(chainKey, inputX, top + ROW_HEIGHT * 2);
        addLabel("chain_gamepad", left, top + ROW_HEIGHT * 3);
        chainGamepadBox = addField("chain_gamepad", chainGamepad, value -> chainGamepad = value,
            inputX, top + ROW_HEIGHT * 3, 256);
        addLabel("chain_limit", left, top + ROW_HEIGHT * 4);
        limitBox = addField("chain_limit", limit, value -> limit = value, inputX, top + ROW_HEIGHT * 4, 3);
        addLabel("minimap", left, top + ROW_HEIGHT * 5);
        minimapToggle = addRenderableWidget(Button.builder(minimapToggleText(), button -> {
            minimapEnabled = !minimapEnabled;
            button.setMessage(minimapToggleText());
        }).bounds(inputX, top + ROW_HEIGHT * 5, INPUT_WIDTH, WIDGET_HEIGHT).build());
        addLabel("minimap_friends", left, top + ROW_HEIGHT * 6);
        minimapFriendsBox = addField("minimap_friends", minimapFriends, value -> minimapFriends = value,
            inputX, top + ROW_HEIGHT * 6, 1024);
        minimapFriendsBox.setTooltip(Tooltip.create(Component.translatable("nina_mc_mod.settings.minimap_friends_help")));

        Tooltip controllerHelp = Tooltip.create(Component.translatable("nina_mc_mod.settings.gamepad_help"));
        sortGamepadBox.setTooltip(controllerHelp);
        chainGamepadBox.setTooltip(controllerHelp);
        limitBox.setTooltip(Tooltip.create(Component.translatable("nina_mc_mod.settings.limit_help")));

        status = addRenderableWidget(new StringWidget(left, top + 155, PANEL_WIDTH, 14, CommonComponents.EMPTY, font));
        int footer = top + 175;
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

    private void addLabel(String name, int left, int y) {
        Component label = Component.translatable("nina_mc_mod.settings." + name);
        addRenderableWidget(new StringWidget(left, y, font.width(label), WIDGET_HEIGHT, label, font));
    }

    private Button addKeyButton(InputConstants.Key key, int x, int y) {
        return addRenderableWidget(Button.builder(key.getDisplayName(), button -> {
            capturing = button;
            updateKeyLabels();
        }).bounds(x, y, INPUT_WIDTH, WIDGET_HEIGHT).build());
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
            } else {
                chainKey = key;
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
    }

    private void setDraft(Settings settings) {
        sortKey = ClientPlatform.keyboardKey(settings.sortKey(), Settings.DEFAULT_SORT_KEY);
        chainKey = ClientPlatform.keyboardKey(settings.chainKey(), Settings.DEFAULT_CHAIN_KEY);
        sortGamepad = settings.sortGamepad().propertyValue();
        chainGamepad = settings.chainGamepad().propertyValue();
        limit = Integer.toString(settings.chainLimit());
        minimapEnabled = settings.minimapEnabled();
        minimapFriends = settings.minimapFriendsText();
    }

    private void resetDraft() {
        setDraft(Settings.from(Settings.defaults()));
        sortGamepadBox.setValue(sortGamepad);
        chainGamepadBox.setValue(chainGamepad);
        limitBox.setValue(limit);
        minimapFriendsBox.setValue(minimapFriends);
        minimapToggle.setMessage(minimapToggleText());
        capturing = null;
        updateKeyLabels();
        status.setMessage(CommonComponents.EMPTY);
    }

    private void save() {
        int chainLimit;
        try {
            chainLimit = Integer.parseInt(limit.trim());
        } catch (NumberFormatException invalidNumber) {
            showError("invalid_limit");
            return;
        }
        if (chainLimit < 1 || chainLimit > Settings.MAX_CHAIN_LIMIT) {
            showError("invalid_limit");
            return;
        }
        Settings updated;
        try {
            updated = new Settings(chainLimit, sortKey.getName(), chainKey.getName(),
                GamepadBinding.parse(sortGamepad), GamepadBinding.parse(chainGamepad),
                minimapEnabled, Settings.parseFriendNames(minimapFriends));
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

    private void showError(String name) {
        status.setMessage(Component.translatable("nina_mc_mod.settings." + name).withStyle(ChatFormatting.RED));
    }

    @Override
    public void onClose() {
        ClientPlatform.setScreen(minecraft, parent);
    }
}
