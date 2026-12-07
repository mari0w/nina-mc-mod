package com.ninamc;

import java.util.Arrays;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class PianoScreen extends Screen {
    static final String KEYS = "zsxdcvgbhnjmq2w3er5t6y7ui";
    private static final int WHITE_KEYS = 15;
    private static final int BLACK_NOTES = (1 << 1) | (1 << 3) | (1 << 6) | (1 << 8) | (1 << 10);
    private static final int WHITE = 0xfff4efdf;
    private static final int BLACK = 0xff282d38;
    private static final int PLAYING = 0xff83c9b2;
    private final BlockPos pos;
    private final int[] keyX = new int[PianoMusic.NOTE_COUNT];
    private final boolean[] held = new boolean[PianoMusic.NOTE_COUNT];
    private final long[] tappedUntil = new long[PianoMusic.NOTE_COUNT];
    private int left;
    private int top;
    private int whiteWidth;
    private int whiteHeight;
    private int blackWidth;
    private int blackHeight;
    private int waitForBlock = 20;

    private PianoScreen(BlockPos pos) {
        super(Component.translatable("block.nina_mc_mod.piano"));
        this.pos = pos;
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(PianoMusic.Open.TYPE, (packet, context) ->
            ClientPlatform.setScreen(context.client(), new PianoScreen(packet.pos())));
    }

    @Override
    protected void init() {
        whiteWidth = Math.clamp((width - 28) / WHITE_KEYS, 4, 24);
        whiteHeight = Math.clamp(height - 109, 34, 100);
        blackWidth = whiteWidth * 3 / 5;
        blackHeight = whiteHeight * 3 / 5;
        left = (width - whiteWidth * WHITE_KEYS) / 2;
        top = (height - whiteHeight) / 2;
        int nextWhite = left;
        for (int note = 0; note < keyX.length; note++) {
            if (isBlack(note)) {
                keyX[note] = nextWhite - blackWidth / 2;
            } else {
                keyX[note] = nextWhite;
                nextWhite += whiteWidth;
            }
        }
        Arrays.fill(held, false);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
            .bounds((width - 88) / 2, top + whiteHeight + 28, 88, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (minecraft.player == null || minecraft.level == null
            || !PianoMusic.inRange(minecraft.player.getEyePosition(), minecraft.player.blockInteractionRange(), pos)) {
            onClose();
            return;
        }
        if (minecraft.level.getBlockState(pos).is(Piano.BLOCK)) {
            waitForBlock = 0;
        } else if (waitForBlock-- <= 0) {
            onClose();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        int right = left + whiteWidth * WHITE_KEYS;
        graphics.fill(left - 9, top - 43, right + 9, top + whiteHeight + 51, 0xff22262d);
        graphics.fill(left - 9, top - 43, right + 9, top - 41, 0xff83c9b2);
        var state = minecraft.level == null ? null : minecraft.level.getBlockState(pos);
        Component title = state != null && state.is(Piano.BLOCK)
            ? Component.translatable("nina_mc_mod.furniture.piano." + (Piano.style(state) == 0 ? "upright" : "electric"))
            : getTitle();
        centered(graphics, title, top - 32, 0xfffff3e3);
        centered(graphics, Component.translatable("nina_mc_mod.piano.range"), top - 17, 0xff9db7b0);
        int hovered = noteAt(mouseX, mouseY);
        long now = System.nanoTime();
        drawKeys(graphics, false, hovered, now);
        drawKeys(graphics, true, hovered, now);
        centered(graphics, Component.translatable("nina_mc_mod.piano.play"), top + whiteHeight + 10, 0xffd5ddd9);
    }

    private void drawKeys(GuiGraphicsExtractor graphics, boolean black, int hovered, long now) {
        int span = black ? blackWidth : whiteWidth;
        int height = black ? blackHeight : whiteHeight;
        for (int note = 0; note < keyX.length; note++) {
            if (isBlack(note) != black) {
                continue;
            }
            int x = keyX[note];
            boolean pressed = held[note] || tappedUntil[note] > now;
            int fill = pressed ? PLAYING : note == hovered ? (black ? 0xff464d5c : 0xffe2ebde) : (black ? BLACK : WHITE);
            graphics.fill(x, top, x + span, top + height, black ? 0xff11141b : 0xff867f74);
            graphics.fill(x + 1, top + 1, x + span - 1, top + height - 2, fill);
            if (span >= 7) {
                String key = KEYS.substring(note, note + 1).toUpperCase(java.util.Locale.ROOT);
                graphics.text(font, key, x + (span - font.width(key)) / 2, top + height - 14,
                    black && !pressed ? 0xffe3ece8 : 0xff292d34, false);
            }
        }
    }

    private void centered(GuiGraphicsExtractor graphics, Component label, int y, int color) {
        graphics.text(font, label, (width - font.width(label)) / 2, y, color, false);
    }

    private int noteAt(double x, double y) {
        if (y < top || y >= top + whiteHeight || x < left || x >= left + whiteWidth * WHITE_KEYS) {
            return -1;
        }
        if (y < top + blackHeight) {
            for (int i = 0; i < keyX.length; i++) {
                if (isBlack(i) && x >= keyX[i] && x < keyX[i] + blackWidth) {
                    return i;
                }
            }
        }
        for (int i = 0; i < keyX.length; i++) {
            if (!isBlack(i) && x >= keyX[i] && x < keyX[i] + whiteWidth) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isBlack(int note) {
        return (BLACK_NOTES & (1 << (note % 12))) != 0;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int note = noteAt(event.x(), event.y());
        if (event.button() == 1 && note >= 0) {
            play(note);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int note = KEYS.indexOf(Character.toLowerCase(event.shortcutKey()));
        if (note < 0 || event.hasControlDown() || event.hasAltDown()) {
            return super.keyPressed(event);
        }
        if (!held[note]) {
            held[note] = true;
            play(note);
        }
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        int note = KEYS.indexOf(Character.toLowerCase(event.shortcutKey()));
        if (note >= 0) {
            held[note] = false;
        }
        return super.keyReleased(event);
    }

    private void play(int note) {
        tappedUntil[note] = System.nanoTime() + 140_000_000L;
        ClientPlayNetworking.send(new PianoMusic.Note(pos, note));
    }
}
