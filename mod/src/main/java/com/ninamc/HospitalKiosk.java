package com.ninamc;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class HospitalKiosk {
    private static AttachmentType<Long> lastTicket;

    private HospitalKiosk() {
    }

    static void register() {
        lastTicket = AttachmentRegistry.create(Platform.id("hospital_registration_ticket"),
            builder -> builder.persistent(Codec.LONG));
    }

    static void issueTicket(ServerLevel level, ServerPlayer player) {
        var last = level.getAttached(lastTicket);
        long number = last == null ? 1 : last + 1;
        level.setAttached(lastTicket, number);
        var label = Component.translatable("nina_mc_mod.hospital_kiosk.ticket", number);
        var ticket = new ItemStack(Items.PAPER);
        ticket.set(DataComponents.CUSTOM_NAME, label);
        player.getInventory().placeItemBackInInventory(ticket, Prediction.SERVER_ONLY);
        player.sendOverlayMessage(label);
        level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.45F, 1.2F);
    }
}
