package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import com.ninamc.core.GamepadControls;
import com.ninamc.core.GamepadControls.Action;
import com.ninamc.core.GamepadInput;
import com.ninamc.core.GamepadInput.SlotTap;
import com.ninamc.core.Settings;
import com.ninamc.core.Settings.GamepadButton;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.InputType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

final class NinaController {
    private final Set<KeyMapping> held = new HashSet<>();
    private final SlotTap previousSlot = new SlotTap();
    private final SlotTap nextSlot = new SlotTap();
    private GamepadInput sample = GamepadInput.EMPTY;
    private Set<GamepadButton> previousButtons = Set.of();
    private Set<Action> previousActions = Set.of();
    private Screen previousScreen;
    private LocalPlayer previousPlayer;
    private boolean sneaking;
    private boolean expressionChordConsumed;
    private boolean storageShouldersConsumed;
    private int storageDirection;
    private int storageDirectionTicks;
    private int menuDirection;
    private int scrollDirection;
    private long frameTime;

    void tick(Minecraft client, Settings settings, GamepadInput input, boolean sortingInventory) {
        Screen screen = ClientPlatform.screen(client);
        var controls = settings.gamepadControls();
        held.clear();
        boolean resetSneak = !sample.connected() || !input.connected() || client.player != previousPlayer
            || !controls.enabled();
        if (resetSneak) {
            sneaking = false;
        }
        previousPlayer = client.player;
        sample = input;
        if (screen instanceof StorageScreen storage) {
            storage.setControllerHints(input.connected());
        }

        if (!input.connected() || screen != previousScreen) {
            previousScreen = screen;
            previousButtons = input.buttons();
            previousActions = Set.of();
            expressionChordConsumed = controls.binding(Action.CYCLE_EXPRESSION).matches(input.buttons()::contains);
            menuDirection = 0;
            scrollDirection = 0;
            previousSlot.reset();
            nextSlot.reset();
            storageShouldersConsumed = shoulderHeld(input.buttons());
            storageDirection = 0;
            storageDirectionTicks = 0;
            return;
        }

        var buttons = input.buttons();
        var pressed = EnumSet.noneOf(GamepadButton.class);
        pressed.addAll(buttons);
        pressed.removeAll(previousButtons);
        boolean sneakPressed = !resetSneak && controls.down(Action.SNEAK, buttons)
            && !controls.down(Action.SNEAK, previousButtons);
        var before = previousButtons;
        previousButtons = buttons;
        if (sortingInventory) {
            pressed.removeAll(settings.sortGamepad().buttons());
        }
        if (screen instanceof StorageScreen storage && storageShortcut(storage, settings, before, buttons, pressed)) {
            return;
        }
        if (screen != null) {
            menu(client, screen, pressed);
        } else if (client.player != null && controls.enabled()) {
            if (sneakPressed) {
                sneaking = !sneaking;
            }
            gameplay(client, settings);
        }
    }

    private boolean storageShortcut(StorageScreen storage, Settings settings, Set<GamepadButton> before,
                                    Set<GamepadButton> buttons, Set<GamepadButton> pressed) {
        var bulkStore = settings.sortGamepad();
        if (bulkStore.matches(buttons::contains) && !bulkStore.matches(before::contains)) {
            storageShouldersConsumed |= shoulderHeld(buttons);
            storage.storeBackpack();
            return true;
        }
        if (storageShouldersConsumed) {
            storageShouldersConsumed = shoulderHeld(buttons);
        } else {
            boolean left = before.contains(GamepadButton.LEFT_BUMPER) && !buttons.contains(GamepadButton.LEFT_BUMPER);
            boolean right = before.contains(GamepadButton.RIGHT_BUMPER) && !buttons.contains(GamepadButton.RIGHT_BUMPER);
            if (left != right) {
                storage.stepCategory(right ? 1 : -1);
                return true;
            }
        }
        boolean previousPage = pressed.contains(GamepadButton.LEFT_TRIGGER);
        boolean nextPage = pressed.contains(GamepadButton.RIGHT_TRIGGER);
        return previousPage != nextPage && storage.turnPage(nextPage ? 1 : -1, true);
    }

    private static boolean shoulderHeld(Set<GamepadButton> buttons) {
        return buttons.contains(GamepadButton.LEFT_BUMPER) || buttons.contains(GamepadButton.RIGHT_BUMPER);
    }

    private void gameplay(Minecraft client, Settings settings) {
        GamepadControls controls = settings.gamepadControls();
        var actions = EnumSet.noneOf(Action.class);
        for (Action action : Action.values()) {
            if (controls.down(action, sample.buttons())) {
                actions.add(action);
            }
        }

        var expressionBinding = controls.binding(Action.CYCLE_EXPRESSION);
        if (Collections.disjoint(expressionBinding.buttons(), sample.buttons())) {
            expressionChordConsumed = false;
        }
        if (actions.contains(Action.CYCLE_EXPRESSION) && !expressionChordConsumed) {
            NinaClient.cycleExpression();
            expressionChordConsumed = true;
        }
        if (expressionChordConsumed) {
            // Do not fire a shorter binding when the player releases one key of the chord.
            actions.removeIf(action -> action != Action.CYCLE_EXPRESSION
                && expressionBinding.buttons().containsAll(controls.binding(action).buttons()));
        }

        if (actions.contains(Action.CUSTOMIZE_FURNITURE) && !previousActions.contains(Action.CUSTOMIZE_FURNITURE)) {
            if (client.hitResult instanceof EntityHitResult hit
                && (hit.getEntity() instanceof BabyStroller || hit.getEntity() instanceof HospitalDoctor
                    || hit.getEntity() instanceof GardenSwing || hit.getEntity() instanceof RockingChair || hit.getEntity() instanceof PlaygroundSlide
                    || hit.getEntity() instanceof OfficeChair || hit.getEntity() instanceof HospitalTransport
                    || hit.getEntity() instanceof NurseryBed)
                && ClientPlayNetworking.canSend(FurnitureAppearance.EntityRequest.TYPE)) {
                client.setLastInputType(InputType.KEYBOARD_ARROW);
                ClientPlayNetworking.send(new FurnitureAppearance.EntityRequest(hit.getEntity().getId()));
            } else if (client.hitResult instanceof BlockHitResult hit && client.level != null
                && FurnitureAppearance.Kind.of(client.level.getBlockState(hit.getBlockPos())) != null
                && ClientPlayNetworking.canSend(FurnitureAppearance.Request.TYPE)) {
                client.setLastInputType(InputType.KEYBOARD_ARROW);
                ClientPlayNetworking.send(new FurnitureAppearance.Request(hit.getBlockPos()));
            }
        }

        Options options = client.options;
        for (Action action : actions) {
            KeyMapping key = switch (action) {
                case JUMP -> options.keyJump;
                case ATTACK -> options.keyAttack;
                case USE -> options.keyUse;
                case SPRINT -> options.keySprint;
                case INVENTORY -> options.keyInventory;
                case SWAP_HANDS -> options.keySwapOffhand;
                case DROP -> options.keyDrop;
                case PICK_BLOCK -> options.keyPickItem;
                case CHAT -> options.keyChat;
                case PERSPECTIVE -> options.keyTogglePerspective;
                default -> null;
            };
            if (key != null) {
                held.add(key);
                if (!previousActions.contains(action)) {
                    ((ControllerKey) key).nina$click();
                }
            }
        }

        boolean interacting = actions.contains(Action.ATTACK) || actions.contains(Action.USE);
        boolean previous = slot(controls, settings, actions, Action.PREVIOUS_SLOT, previousSlot, interacting);
        boolean next = slot(controls, settings, actions, Action.NEXT_SLOT, nextSlot, interacting);
        if (previous != next) {
            int target = Math.floorMod(client.player.getInventory().getSelectedSlot() + (previous ? -1 : 1),
                options.keyHotbarSlots.length);
            ((ControllerKey) options.keyHotbarSlots[target]).nina$click();
        }
        if (actions.contains(Action.PAUSE) && !previousActions.contains(Action.PAUSE)) {
            client.pauseGame(false);
        }
        previousActions = actions;
    }

    private boolean slot(GamepadControls controls, Settings settings, Set<Action> actions, Action action,
                         SlotTap tap, boolean interacting) {
        boolean down = actions.contains(action);
        if (!Collections.disjoint(controls.binding(action).buttons(), settings.chainGamepad().buttons())) {
            return tap.update(down, interacting);
        }
        tap.reset();
        return down && !previousActions.contains(action);
    }

    private void menu(Minecraft client, Screen screen, Set<GamepadButton> pressed) {
        if (screen instanceof NinaGamepadScreen settings && settings.capture(sample.buttons(), pressed)) {
            return;
        }
        if (pressed.contains(GamepadButton.B) || screen instanceof PauseScreen && pressed.contains(GamepadButton.START)) {
            ClientPlatform.menuKey(screen, InputConstants.KEY_ESCAPE);
            return;
        }
        if (screen instanceof WardrobeScreen wardrobe) {
            if (pressed.contains(GamepadButton.X)) {
                wardrobe.toggleBaby();
            }
            if (pressed.contains(GamepadButton.LEFT_BUMPER)) {
                wardrobe.moveTab(-1);
            }
            if (pressed.contains(GamepadButton.RIGHT_BUMPER)) {
                wardrobe.moveTab(1);
            }
            int direction = direction(sample);
            if (direction != 0 && direction != menuDirection) {
                wardrobe.keyDirection(direction);
            }
            menuDirection = direction;
            if (Math.abs(sample.look().x()) > 0.18f) {
                wardrobe.rotate(sample.look().x() * 5.5f);
            }
            if (pressed.contains(GamepadButton.Y) && wardrobe.restoreSkin()) {
                return;
            }
            if (pressed.contains(GamepadButton.A)) {
                wardrobe.applySkin();
            }
            return;
        }
        if (screen instanceof AbstractContainerScreen<?> container) {
            containerMenu(client, container, pressed);
            return;
        }
        if (pressed.contains(GamepadButton.LEFT_BUMPER) || pressed.contains(GamepadButton.RIGHT_BUMPER)) {
            if (switchTab(screen, pressed.contains(GamepadButton.RIGHT_BUMPER) ? 1 : -1)) {
                return;
            }
        }

        int direction = direction(sample);
        if (direction != 0 && direction != menuDirection) {
            client.setLastInputType(InputType.KEYBOARD_ARROW);
            ClientPlatform.menuKey(screen, direction);
        }
        menuDirection = direction;
        if (pressed.contains(GamepadButton.A) && ClientPlatform.screen(client) == screen) {
            client.setLastInputType(InputType.KEYBOARD_ARROW);
            if (screen.getFocused() == null) {
                ClientPlatform.menuKey(screen, InputConstants.KEY_DOWN);
            }
            ClientPlatform.menuKey(screen, InputConstants.KEY_RETURN);
        }
    }

    private void containerMenu(Minecraft client, AbstractContainerScreen<?> container, Set<GamepadButton> pressed) {
        if (pressed.contains(GamepadButton.Y)) {
            NinaContainerControls.quickMove(client, container);
            return;
        }
        if (pressed.contains(GamepadButton.A) || pressed.contains(GamepadButton.X)) {
            click(client, container, pressed.contains(GamepadButton.A)
                ? InputConstants.MOUSE_BUTTON_LEFT : InputConstants.MOUSE_BUTTON_RIGHT);
            return;
        }
        boolean storage = container instanceof StorageScreen;
        var directions = storage ? sample.buttons() : pressed;
        int dx = directions.contains(GamepadButton.DPAD_RIGHT) ? 1 : directions.contains(GamepadButton.DPAD_LEFT) ? -1 : 0;
        int dy = directions.contains(GamepadButton.DPAD_DOWN) ? 1 : directions.contains(GamepadButton.DPAD_UP) ? -1 : 0;
        boolean move = storage ? shouldMoveStorageCursor(dx, dy) : dx != 0 || dy != 0;
        if (move) {
            NinaContainerControls.snap(client, container, dx, dy);
        }
        float stickY = sample.look().y();
        int scroll = Math.abs(stickY) > 0.55 ? (stickY < 0 ? 1 : -1) : 0;
        if (scroll != 0 && scroll != scrollDirection) {
            var window = client.getWindow();
            container.mouseScrolled(client.mouseHandler.getScaledXPos(window),
                client.mouseHandler.getScaledYPos(window), 0, scroll);
        }
        scrollDirection = scroll;
    }

    private boolean shouldMoveStorageCursor(int dx, int dy) {
        int direction = dx * 3 + dy;
        storageDirectionTicks = direction == 0 || direction != storageDirection ? 0 : storageDirectionTicks + 1;
        storageDirection = direction;
        return direction != 0 && (storageDirectionTicks == 0
            || storageDirectionTicks >= 8 && (storageDirectionTicks - 8) % 3 == 0);
    }

    private static boolean switchTab(Screen screen, int step) {
        for (var widget : screen.children()) {
            if (!(widget instanceof TabNavigationBar bar)) {
                continue;
            }
            var tabs = bar.children();
            for (int current = 0; current < tabs.size(); current++) {
                if (!(tabs.get(current) instanceof TabButton selected) || !selected.isSelected()) {
                    continue;
                }
                for (int distance = 1; distance < tabs.size(); distance++) {
                    int index = Math.floorMod(current + step * distance, tabs.size());
                    if (tabs.get(index) instanceof TabButton tab && tab.active) {
                        bar.selectTab(index, true);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static int direction(GamepadInput input) {
        var buttons = input.buttons();
        var stick = input.move();
        if (buttons.contains(GamepadButton.DPAD_UP) || stick.y() < -0.55f) {
            return InputConstants.KEY_UP;
        }
        if (buttons.contains(GamepadButton.DPAD_DOWN) || stick.y() > 0.55f) {
            return InputConstants.KEY_DOWN;
        }
        if (buttons.contains(GamepadButton.DPAD_LEFT) || stick.x() < -0.55f) {
            return InputConstants.KEY_LEFT;
        }
        if (buttons.contains(GamepadButton.DPAD_RIGHT) || stick.x() > 0.55f) {
            return InputConstants.KEY_RIGHT;
        }
        return 0;
    }

    private static void click(Minecraft client, Screen screen, int button) {
        client.setLastInputType(InputType.MOUSE);
        var window = client.getWindow();
        ClientPlatform.menuClick(screen, client.mouseHandler.getScaledXPos(window),
            client.mouseHandler.getScaledYPos(window), button);
    }

    void frame(Minecraft client) {
        long now = System.nanoTime();
        double seconds = frameTime == 0 ? 0 : Math.min((now - frameTime) / 1.0e9, 0.05);
        frameTime = now;
        if (!client.isWindowActive()) {
            return;
        }
        var look = sample.look();
        var screen = ClientPlatform.screen(client);
        if (screen instanceof AbstractContainerScreen<?>) {
            var cursor = sample.move();
            if (cursor.x() != 0 || cursor.y() != 0) {
                ClientGamepads.moveCursor(client, cursor.x() * 650 * seconds, cursor.y() * 650 * seconds);
            }
        } else if (screen == null && client.player != null && (look.x() != 0 || look.y() != 0)) {
            client.player.turn(look.x() * 1350 * seconds, look.y() * 1350 * seconds);
        }
    }

    boolean held(KeyMapping mapping) {
        return held.contains(mapping);
    }

    boolean sneaking() {
        return sneaking;
    }

    GamepadInput.Stick movement() {
        return sample.move();
    }
}
