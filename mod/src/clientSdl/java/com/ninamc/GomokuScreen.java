package com.ninamc;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

final class GomokuScreen extends Screen {
    private static final int SIZE = GomokuGame.SIZE;
    private static final int GRID = 0xff65462d;
    private static final String PREFIX = "nina_mc_mod.gomoku.";
    private final BlockPos pos;
    private int step;
    private int left;
    private int top;
    private int span;
    private int selected = (SIZE * SIZE) / 2;
    private int boardWait = 20;
    private boolean keyboard;
    private Button reset;

    GomokuScreen(BlockPos pos) {
        super(Component.translatable("block.nina_mc_mod.gomoku_table"));
        this.pos = pos;
    }

    @Override
    protected void init() {
        step = Math.clamp(Math.min(width - 26, height - 104) / (SIZE - 1), 3, 15);
        span = step * (SIZE - 1);
        left = (width - span) / 2;
        top = (height - span - 6) / 2;
        reset = addRenderableWidget(Button.builder(Component.translatable(PREFIX + "reset"), button -> confirmReset())
            .bounds(width / 2 - 92, top + span + 27, 88, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
            .bounds(width / 2 + 4, top + span + 27, 88, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        boolean ready = game() != null;
        if (ready) {
            boardWait = 0;
        }
        // A new board's chunk update can arrive after the menu packet.
        if (minecraft.player == null || (!ready && boardWait-- <= 0)
            || minecraft.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos))
                > Math.pow(minecraft.player.blockInteractionRange() + 0.5, 2)) {
            onClose();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        var game = game();
        reset.active = game != null && game.moves > 0;
        graphics.fill(left - 10, top - 44, left + span + 10, top + span + 51, 0xff25221e);
        graphics.fill(left - 7, top - 7, left + span + 8, top + span + 8, 0xff8a5c36);
        graphics.fill(left - 5, top - 5, left + span + 6, top + span + 6, 0xffdfb57f);
        text(graphics, getTitle(), top - 35, 0xffffeee0);
        if (game != null) {
            text(graphics, status(game), top - 19, 0xfff2c890);
        }
        for (int i = 0; i < SIZE; i++) {
            int offset = i * step;
            graphics.fill(left + offset, top, left + offset + 1, top + span + 1, GRID);
            graphics.fill(left, top + offset, left + span + 1, top + offset + 1, GRID);
        }
        for (int i : new int[]{3, 11}) {
            dot(graphics, left + 3 * step, top + i * step, 1, GRID);
            dot(graphics, left + 11 * step, top + i * step, 1, GRID);
        }
        dot(graphics, left + 7 * step, top + 7 * step, 1, GRID);

        if (game != null) {
            int hovered = keyboard ? selected : cell(mouseX, mouseY);
            for (int i = 0; i < GomokuGame.CELLS; i++) {
                int color = game.cells[i];
                if (color != 0) {
                    piece(graphics, i, color, i == game.last, false);
                } else if (i == hovered && game.canPlay(minecraft.player.getUUID())) {
                    piece(graphics, i, game.turn(), false, true);
                }
            }
        }
        if (game != null && game.moves == 0) {
            text(graphics, Component.translatable(PREFIX + "layout"), top + span + 13, 0xffeadbc7);
        }
    }

    private void text(GuiGraphicsExtractor graphics, Component label, int y, int color) {
        graphics.text(font, label, (width - font.width(label)) / 2, y, color, false);
    }

    private Component status(GomokuGame game) {
        String key = switch (game.outcome) {
            case GomokuGame.BLACK -> "black_wins";
            case GomokuGame.WHITE -> "white_wins";
            case GomokuGame.DRAW -> "draw";
            default -> {
                String color = game.turn() == GomokuGame.BLACK ? "black" : "white";
                yield (game.canPlay(minecraft.player.getUUID()) ? "your_" : "") + color + "_turn";
            }
        };
        return Component.translatable(PREFIX + key);
    }

    private void piece(GuiGraphicsExtractor graphics, int index, int color, boolean last, boolean ghost) {
        int x = left + (index % SIZE) * step;
        int y = top + (index / SIZE) * step;
        int radius = Math.max(1, (step - 2) / 2);
        boolean black = color == GomokuGame.BLACK;
        dot(graphics, x, y, radius, ghost ? (black ? 0x9940454c : 0x99fff4e4) : (black ? 0xff252930 : 0xfffcf6e8));
        if (last) {
            dot(graphics, x, y, 0, black ? 0xfff6bb72 : 0xff995018);
        }
    }

    private static void dot(GuiGraphicsExtractor graphics, int x, int y, int radius, int color) {
        for (int row = -radius; row <= radius; row++) {
            int half = (int) Math.sqrt(radius * radius + radius - row * row);
            graphics.fill(x - half, y + row, x + half + 1, y + row + 1, color);
        }
    }

    private int cell(double mouseX, double mouseY) {
        int x = (int) Math.round((mouseX - left) / step);
        int y = (int) Math.round((mouseY - top) / step);
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE ? y * SIZE + x : -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int cell = cell(event.x(), event.y());
        if (event.button() == 1 && cell >= 0) {
            keyboard = false;
            selected = cell;
            play(cell);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isCycleFocus()) {
            keyboard = false;
            return super.keyPressed(event);
        }
        int x = selected % SIZE;
        int y = selected / SIZE;
        if (event.isLeft() || event.isRight() || event.isUp() || event.isDown()) {
            keyboard = true;
            x = Math.clamp(x + (event.isRight() ? 1 : event.isLeft() ? -1 : 0), 0, SIZE - 1);
            y = Math.clamp(y + (event.isDown() ? 1 : event.isUp() ? -1 : 0), 0, SIZE - 1);
            selected = y * SIZE + x;
            return true;
        }
        if (event.isConfirmation() && (keyboard || getFocused() == null)) {
            keyboard = true;
            play(selected);
            return true;
        }
        return super.keyPressed(event);
    }

    private void play(int cell) {
        var game = game();
        if (game != null && game.cells[cell] == 0 && game.canPlay(minecraft.player.getUUID())) {
            send(cell, game.revision);
        }
    }

    private void confirmReset() {
        var game = game();
        if (game == null || game.moves == 0) {
            return;
        }
        int revision = game.revision;
        ClientPlatform.setScreen(minecraft, new ConfirmScreen(confirmed -> {
            ClientPlatform.setScreen(minecraft, this);
            if (confirmed) {
                send(GomokuBoard.Action.RESET, revision);
            }
        }, Component.translatable(PREFIX + "reset_confirm"), CommonComponents.EMPTY));
    }

    private void send(int cell, int revision) {
        ClientPlayNetworking.send(new GomokuBoard.Action(pos, cell, revision));
    }

    private GomokuGame game() {
        return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof GomokuBoard board ? board.game : null;
    }
}
