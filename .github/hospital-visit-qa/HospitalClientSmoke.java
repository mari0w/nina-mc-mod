package com.ninamc;

import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.EquipmentSlot;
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
    private int treatmentSeconds = -1;
    private boolean healthyVisit;
    private boolean healthyRejected;
    private HospitalDoctor attending;
    private boolean cheerSeen;
    private boolean cheerEnded;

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
        client.gui.toastManager().clear();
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
        var inventory = DIR.resolve("open-inventory");
        if (Files.isRegularFile(inventory) && screen == null) {
            var scenario = Files.readString(inventory).strip();
            boolean baby = WardrobeClientSkin.isBaby(client.player.getSkin());
            boolean equipped = java.util.stream.Stream.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET).allMatch(slot -> !client.player.getItemBySlot(slot).isEmpty());
            boolean empty = java.util.stream.Stream.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET).allMatch(slot -> client.player.getItemBySlot(slot).isEmpty());
            if (HospitalRecovery.isPatient(client.player) && baby == scenario.startsWith("Baby")
                && (scenario.endsWith("No-Armor") ? empty : equipped)) {
                Files.delete(inventory);
                ClientPlatform.setScreen(client, new InventoryScreen(client.player));
                System.out.println("HOSPITAL_INVENTORY_OK " + scenario);
            }
        }
        if (Files.deleteIfExists(DIR.resolve("close-inventory")) && screen instanceof InventoryScreen menu) {
            menu.onClose();
        }
        if (Files.exists(DIR.resolve("healthy-visit")) && client.hitResult instanceof EntityHitResult hit
            && hit.getEntity() instanceof HospitalDoctor) {
            Files.delete(DIR.resolve("healthy-visit"));
            var interact = Minecraft.class.getDeclaredMethod("startUseItem");
            interact.setAccessible(true);
            interact.invoke(client);
            healthyVisit = true;
        }
        if (healthyVisit && !healthyRejected) {
            require(!(screen instanceof PopupScreen), "healthy player should not get a treatment popup");
            if (actionBar.get(client.gui.hud) instanceof Component message
                && message.getString().equals(HospitalClient.text("doctor_well").getString())) {
                healthyRejected = true;
                System.out.println("HOSPITAL_HEALTHY_REJECTED_OK");
            }
        }
        if (!care && Files.exists(DIR.resolve("consult")) && client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof HospitalDoctor doctor) {
            attending = doctor;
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
        if (care && screen == null && actionBar.get(client.gui.hud) instanceof Component message) {
            var timer = java.util.regex.Pattern.compile("^■{10} +([0-9]+) *(?:秒|s)$").matcher(message.getString());
            if (timer.matches()) {
                int seconds = Integer.parseInt(timer.group(1));
                require(seconds >= 1 && seconds <= 30, "treatment seconds in range");
                if (!done) {
                    done = true;
                    System.out.println("HOSPITAL_PROGRESS_SYNC_OK " + seconds);
                }
                if (seconds != treatmentSeconds) {
                    require(treatmentSeconds < 0 || seconds < treatmentSeconds, "countdown ticks down");
                    treatmentSeconds = seconds;
                    System.out.println("HOSPITAL_COUNTDOWN " + seconds);
                }
            }
        }
        if (attending != null && done && !cheerEnded) {
            float age = attending.celebrationAge(0);
            if ((!cheerSeen && age >= 7 && age < 30)
                || (cheerSeen && age >= HospitalDoctor.CELEBRATION_TICKS)) {
                var renderer = (HospitalDoctorRenderer) client.getEntityRenderDispatcher().getRenderer(attending);
                var state = renderer.createRenderState();
                renderer.extractRenderState(attending, state, 0);
                var model = renderer.getModel();
                model.setupAnim(state);
                if (!cheerSeen) {
                    require(model.leftArm.xRot < -1 && model.rightArm.xRot < -1, "doctor raises both arms");
                    cheerSeen = true;
                    System.out.println("HOSPITAL_CHEER_CLIENT_OK");
                } else {
                    require(Math.abs(model.leftArm.xRot) < .3 && Math.abs(model.rightArm.xRot) < .3,
                        "doctor returns to an idle pose");
                    cheerEnded = true;
                    System.out.println("HOSPITAL_CHEER_ENDED_OK");
                }
            }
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
