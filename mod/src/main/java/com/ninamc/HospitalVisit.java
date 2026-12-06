package com.ninamc;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

final class HospitalVisit {
    private HospitalVisit() {
    }

    static void register() {
        Platform.clientboundPlay().register(Menu.TYPE, Menu.CODEC);
        Platform.serverboundPlay().register(Choose.TYPE, Choose.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Choose.TYPE, (request, context) -> {
            var player = context.player();
            if (player.level().getEntity(request.doctor()) instanceof HospitalDoctor doctor) {
                doctor.startTreatment(player);
            }
        });
    }

    static void open(ServerPlayer player, HospitalDoctor doctor) {
        if (ServerPlayNetworking.canSend(player, Menu.TYPE)) {
            ServerPlayNetworking.send(player, new Menu(doctor.getId()));
        }
    }

    record Menu(int doctor) implements CustomPacketPayload {
        static final Type<Menu> TYPE = new Type<>(Platform.id("hospital_doctor_menu"));
        static final StreamCodec<RegistryFriendlyByteBuf, Menu> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Menu::doctor, Menu::new);

        @Override
        public Type<Menu> type() {
            return TYPE;
        }
    }

    record Choose(int doctor) implements CustomPacketPayload {
        static final Type<Choose> TYPE = new Type<>(Platform.id("hospital_doctor_choice"));
        static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Choose::doctor, Choose::new);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }
}
