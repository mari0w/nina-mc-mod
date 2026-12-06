package com.ninamc;

import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PopupScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.EntityHitResult;
import com.mojang.blaze3d.platform.InputConstants;

public final class HospitalClientSmoke implements ClientModInitializer {
    private static final Path DIR = Path.of("/tmp/nina-hospital-tools/visit");
    private boolean connecting;
    private boolean sleeping;
    private java.lang.reflect.Field actionBar;
    private boolean care;
    private boolean done;
    private String identity;

    @Override
    public void onInitializeClient() {
        try {
            actionBar = Hud.class.getDeclaredField("overlayMessageString");
            actionBar.setAccessible(true);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                step(client);
            } catch (ReflectiveOperationException | java.io.IOException failure) {
                throw new IllegalStateException(failure);
            }
        });
    }

    private void step(Minecraft client) throws ReflectiveOperationException, java.io.IOException {
        var screen = ClientPlatform.screen(client);
        if (!connecting && screen instanceof TitleScreen) {
            connecting = true;
            var address = "127.0.0.1:25682";
            ConnectScreen.startConnecting(screen, client, ServerAddress.parseString(address),
                new ServerData("Nina", address, ServerData.Type.LAN), false, null);
            System.out.println("HOSPITAL_CONNECT_SENT");
        }
        if (client.player == null) return;
        if (!sleeping) {
            identity = client.player.getSkin().body().texturePath().toString();
        }
        if (screen instanceof DeathScreen && client.player.isDeadOrDying()) {
            screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.active && button.getMessage().equals(Component.translatable("deathScreen.respawn")))
                .findFirst().ifPresent(button -> button.onPress(null));
        }
        if (!sleeping && screen instanceof InBedChatScreen && client.player.isSleeping() && HospitalRecovery.isPatient(client.player)) {
            sleeping = true;
            System.out.println("HOSPITAL_CLIENT_RESTING_OK");
        }
        if (Files.deleteIfExists(DIR.resolve("wake")) && screen instanceof InBedChatScreen) {
            ScreenKeyboardEvents.allowKeyPress(screen).invoker().allowKeyPress(screen,
                new KeyEvent(InputConstants.KEY_LSHIFT, 0, 0));
            System.out.println("HOSPITAL_SHIFT_SENT");
        }
        if (Files.deleteIfExists(DIR.resolve("take-portrait"))) {
            client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            require(HospitalRecovery.isPatient(client.player), "baby should be injured");
            require(WardrobeClientSkin.isBaby(client.player.getSkin()), "baby identity preserved");
            require(client.player.getSkin().body().texturePath().toString().equals(identity), "patient skin should remain original");
            System.out.println("HOSPITAL_BABY_IDENTITY_OK");
        }
        if (Files.deleteIfExists(DIR.resolve("first-person"))) {
            client.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (Files.deleteIfExists(DIR.resolve("close")) && screen instanceof HospitalDoctorScreen menu) {
            menu.onClose();
        }
        if (!care && Files.exists(DIR.resolve("consult")) && client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof HospitalDoctor) {
            Files.delete(DIR.resolve("consult"));
            var interact = Minecraft.class.getDeclaredMethod("startUseItem");
            interact.setAccessible(true);
            interact.invoke(client);
            care = true;
            System.out.println("HOSPITAL_INTERACTED_OK");
        }
        if (care && screen instanceof PopupScreen popup) {
            if (Files.deleteIfExists(DIR.resolve("start-treatment"))) {
                var buttons = popup.children().stream().filter(Button.class::isInstance)
                    .map(Button.class::cast).toList();
                require(buttons.size() == 1 && buttons.getFirst().active
                    && buttons.getFirst().getMessage().equals(HospitalClient.text("start_treatment")),
                    "single native start treatment button");
                buttons.getFirst().onPress(null);
            }
        }
        if (care && !done && screen == null && actionBar.get(client.gui.hud) instanceof Component message
            && message.getString().equals("■■■■■■■■■■")) {
            done = true;
            System.out.println("HOSPITAL_PROGRESS_SYNC_OK");
        }
        if (Files.exists(DIR.resolve("screenshot.txt"))) {
            String name = Files.readString(DIR.resolve("screenshot.txt")).strip();
            Files.delete(DIR.resolve("screenshot.txt"));
            Screenshot.grab(DIR.toFile(), name + ".png", client.gameRenderer.mainRenderTarget(), 1,
                msg -> System.out.println("HOSPITAL_SAVED_SHOT " + name + " " + msg.getString()));
        }
    }

    private static void require(boolean valid, String description) {
        if (!valid) throw new IllegalStateException(description);
    }
}
