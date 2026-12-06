package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.gui.components.PopupScreen;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

public final class HospitalClient {
    private static final Identifier WIDE = Platform.id("textures/entity/hospital/bandaged.png");
    private static final Identifier SLIM = Platform.id("textures/entity/hospital/bandaged_slim.png");
    private static final RenderStateDataKey<Boolean> BANDAGED = RenderStateDataKey.create();

    private HospitalClient() {
    }

    static void register() {
        HospitalDoctorRenderer.register();
        HospitalHud.register();
        ClientPlayNetworking.registerGlobalReceiver(HospitalVisit.Menu.TYPE, (menu, context) -> {
            var screen = menu.mode() == HospitalVisit.APPEARANCE ? new HospitalDoctorScreen(menu)
                : new PopupScreen.Builder(null, Component.empty()).setWidth(158)
                    .addButton(text("start_treatment"), popup -> {
                        choose(menu.doctor(), HospitalVisit.START_TREATMENT);
                        popup.onClose();
                    }).build();
            ClientPlatform.setScreen(context.client(), screen);
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof InBedChatScreen) {
                ScreenKeyboardEvents.allowKeyPress(screen).register((target, key) -> {
                    var player = client.player;
                    if (HospitalRecovery.isPatient(player) && player.isSleeping()
                        && (key.key() == InputConstants.KEY_LSHIFT || key.key() == InputConstants.KEY_RSHIFT)) {
                        player.connection.send(new ServerboundPlayerCommandPacket(player,
                            ServerboundPlayerCommandPacket.Action.STOP_SLEEPING));
                        return false;
                    }
                    return true;
                });
            }
        });
    }

    public static Identifier bandageTexture(boolean slim) {
        return slim ? SLIM : WIDE;
    }

    public static boolean bandaged(AvatarRenderState state) {
        return Boolean.TRUE.equals(((FabricRenderState) state).getData(BANDAGED));
    }

    public static void hideClothes(PlayerModel model, boolean hide) {
        model.body.skipDraw = hide;
        model.rightArm.skipDraw = hide;
        model.leftArm.skipDraw = hide;
        model.rightLeg.skipDraw = hide;
        model.leftLeg.skipDraw = hide;
    }

    public static void hideEquipment(Entity entity, AvatarRenderState state) {
        boolean injured = HospitalRecovery.isPatient(entity);
        ((FabricRenderState) state).setData(BANDAGED, injured ? Boolean.TRUE : null);
        if (injured) {
            state.showJacket = false;
            state.showLeftSleeve = false;
            state.showRightSleeve = false;
            state.showLeftPants = false;
            state.showRightPants = false;
            state.showCape = false;
            state.headEquipment = ItemStack.EMPTY;
            state.chestEquipment = ItemStack.EMPTY;
            state.legsEquipment = ItemStack.EMPTY;
            state.feetEquipment = ItemStack.EMPTY;
            state.headItem.clear();
            state.heldOnHead.clear();
            state.wornHeadType = null;
        }
    }

    static void choose(int doctor, int action) {
        if (ClientPlayNetworking.canSend(HospitalVisit.Choose.TYPE)) {
            ClientPlayNetworking.send(new HospitalVisit.Choose(doctor, action));
        }
    }

    static Component text(String key) {
        return Component.translatable("nina_mc_mod.hospital." + key);
    }
}
