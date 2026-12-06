package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import com.ninamc.core.GamepadControls;
import com.ninamc.core.GamepadControls.Action;
import com.ninamc.core.Settings;
import com.ninamc.core.Settings.GamepadBinding;
import com.ninamc.core.Settings.GamepadButton;
import java.io.IOException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class NinaGamepadScreen extends KeyboardBindingScreen {
    public static final Component TITLE = text("title");
    private final Screen parent;
    private final EnumMap<Action, GamepadBinding> draft = new EnumMap<>(Action.class);
    private final EnumMap<Action, Button> rows = new EnumMap<>(Action.class);
    private final Set<GamepadButton> chord = EnumSet.noneOf(GamepadButton.class);
    private boolean enabled;
    private boolean rumbleEnabled;
    private Action capturing;
    private Button mode;
    private Button rumble;
    private StringWidget status;

    private NinaGamepadScreen(Screen parent) {
        super(TITLE);
        this.parent = parent;
        load(NinaMod.settings().gamepadControls());
    }

    public static void open(Minecraft client, Screen parent) {
        ClientPlatform.setScreen(client, new NinaGamepadScreen(parent));
    }

    @Override
    protected void init() {
        int panel = Math.min(width - 16, 388);
        int left = (width - panel) / 2;
        int column = (panel - 6) / 2;
        Action[] actions = Action.values();
        int rowCount = (actions.length + 1) / 2;
        int rowHeight = Math.clamp((height - 90) / rowCount, 15, 21);
        int rowsEnd = 44 + rowCount * rowHeight;
        int top = Math.max(7, (height - rowsEnd - 34) / 2);
        boolean supportsRumble = ClientGamepads.supportsRumble();
        addRenderableWidget(new StringWidget(left, top, panel, 16, TITLE, font));
        mode = addRenderableWidget(Button.builder(modeText(), button -> {
            enabled = !enabled;
            button.setMessage(modeText());
        }).bounds(left, top + 20, supportsRumble ? column : panel, 20).build());
        if (supportsRumble) {
            rumble = addRenderableWidget(Button.builder(rumbleText(), button -> {
                rumbleEnabled = !rumbleEnabled;
                button.setMessage(rumbleText());
            }).bounds(left + column + 6, top + 20, column, 20).build());
        }

        rows.clear();
        for (int index = 0; index < actions.length; index++) {
            Action action = actions[index];
            int x = left + index % 2 * (column + 6);
            int y = top + 44 + index / 2 * rowHeight;
            rows.put(action, addRenderableWidget(Button.builder(bindingText(action), button -> {
                capturing = capturing == action ? null : action;
                chord.clear();
                refresh();
            }).bounds(x, y, column, rowHeight - 1).build()));
        }

        status = addRenderableWidget(new StringWidget(left, top + rowsEnd, panel, 13, text("help"), font));
        int buttonWidth = (panel - 12) / 3;
        int footer = top + rowsEnd + 14;
        addRenderableWidget(Button.builder(Component.translatable("controls.resetAll"), button -> {
            load(GamepadControls.from(new Properties()));
            refresh();
        }).bounds(left, footer, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
            .bounds(left + buttonWidth + 6, footer, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> save())
            .bounds(left + (buttonWidth + 6) * 2, footer, buttonWidth, 20).build());
        refresh();
    }

    boolean capture(Set<GamepadButton> held, Set<GamepadButton> pressed) {
        if (capturing == null) {
            return false;
        }
        if (!pressed.isEmpty()) {
            chord.addAll(held);
        }
        if (held.isEmpty() && !chord.isEmpty()) {
            draft.put(capturing, new GamepadBinding(chord));
            chord.clear();
            capturing = null;
            refresh();
        }
        return true;
    }

    @Override
    boolean captureKey(InputConstants.Key key) {
        if (capturing == null) {
            return false;
        }
        if (key.getValue() == InputConstants.KEY_DELETE) {
            draft.put(capturing, GamepadBinding.parse("NONE"));
        } else if (key.getValue() != InputConstants.KEY_ESCAPE) {
            return false;
        }
        capturing = null;
        chord.clear();
        refresh();
        return true;
    }

    private void load(GamepadControls controls) {
        enabled = controls.enabled();
        rumbleEnabled = controls.rumbleEnabled();
        draft.putAll(controls.bindings());
        capturing = null;
        chord.clear();
    }

    private Component modeText() {
        return text(enabled ? "automatic" : "off");
    }

    private Component rumbleText() {
        return text(rumbleEnabled ? "rumble_on" : "rumble_off");
    }

    private Component bindingText(Action action) {
        String keys = draft.get(action).buttons().stream().sorted()
            .map(NinaGamepadScreen::buttonLabel).collect(Collectors.joining("+"));
        Component value = capturing == action ? text("press")
            : keys.isEmpty() ? text("unbound") : Component.literal(keys);
        return Component.translatable("nina_mc_mod." + action.property()).copy().append("  ·  ").append(value);
    }

    private static String buttonLabel(GamepadButton button) {
        return switch (button) {
            case LEFT_TRIGGER -> "LT";
            case RIGHT_TRIGGER -> "RT";
            case LEFT_BUMPER -> "LB";
            case RIGHT_BUMPER -> "RB";
            case LEFT_THUMB -> "L3";
            case RIGHT_THUMB -> "R3";
            case DPAD_UP -> "↑";
            case DPAD_DOWN -> "↓";
            case DPAD_LEFT -> "←";
            case DPAD_RIGHT -> "→";
            default -> button.name();
        };
    }

    private void refresh() {
        mode.setMessage(modeText());
        if (rumble != null) {
            rumble.setMessage(rumbleText());
        }
        rows.forEach((action, button) -> button.setMessage(bindingText(action)));
        status.setMessage(text(capturing == null ? "help" : "capture_help"));
    }

    private void save() {
        Settings current = NinaMod.settings();
        var updated = new Settings(current.chainLimit(), current.treeLimit(), current.sortKey(), current.chainKey(),
            current.sortGamepad(), current.chainGamepad(), current.minimapEnabled(),
            new GamepadControls(enabled, rumbleEnabled, draft), current.lightLevelsKey(), current.lightLevelsEnabled(),
            current.friendlyFireEnabled(), current.furnitureOutlineEnabled());
        try {
            NinaMod.saveSettings(updated);
            onClose();
        } catch (IOException error) {
            NinaMod.LOGGER.warn("Could not save gamepad settings", error);
            status.setMessage(Component.translatable("nina_mc_mod.settings.save_failed").withStyle(ChatFormatting.RED));
        }
    }

    private static Component text(String key) {
        return Component.translatable("nina_mc_mod.gamepad." + key);
    }

    @Override
    public void onClose() {
        ClientPlatform.setScreen(minecraft, parent);
    }
}
