package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;

public final class HospitalClient {
    private static final ClientAsset.ResourceTexture WIDE = texture("bandaged");
    private static final ClientAsset.ResourceTexture SLIM = texture("bandaged_slim");
    private static final ClientAsset.ResourceTexture BABY = texture("bandaged_baby");

    private HospitalClient() {
    }

    static void register() {
        HospitalDoctorRenderer.register();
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

    public static PlayerSkin skin(Entity player, PlayerSkin original) {
        if (!HospitalRecovery.isPatient(player)) {
            return original;
        }
        var selected = WardrobeClientSkin.isBaby(original) ? BABY
            : original.model() == PlayerModelType.SLIM ? SLIM : WIDE;
        return PlayerSkin.insecure(selected, null, null, original.model());
    }

    static boolean isBabyBandaged(PlayerSkin skin) {
        return skin.body().texturePath().equals(BABY.texturePath());
    }

    public static void hideEquipment(Entity entity, AvatarRenderState state) {
        if (HospitalRecovery.isPatient(entity)) {
            state.headEquipment = ItemStack.EMPTY;
            state.chestEquipment = ItemStack.EMPTY;
            state.legsEquipment = ItemStack.EMPTY;
            state.feetEquipment = ItemStack.EMPTY;
            state.headItem.clear();
            state.heldOnHead.clear();
            state.wornHeadType = null;
        }
    }

    private static ClientAsset.ResourceTexture texture(String name) {
        return new ClientAsset.ResourceTexture(Platform.id("entity/hospital/" + name));
    }
}
