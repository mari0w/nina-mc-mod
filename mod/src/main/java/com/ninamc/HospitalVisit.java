package com.ninamc;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

final class HospitalVisit {
    static final int APPEARANCE = 0;
    static final int CONSULTATION = 1;
    static final int TREATING = 2;
    static final int START_TREATMENT = -1;
    static final int PICK_UP = -2;

    private HospitalVisit() {
    }

    static void register() {
        Platform.clientboundPlay().register(Menu.TYPE, Menu.CODEC);
        Platform.serverboundPlay().register(Choose.TYPE, Choose.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Choose.TYPE, (request, context) -> {
            var player = context.player();
            if (player.level().getEntity(request.doctor()) instanceof HospitalDoctor doctor) {
                doctor.choose(player, request.action());
            }
        });
    }

    static void open(ServerPlayer player, HospitalDoctor doctor, int mode) {
        if (ServerPlayNetworking.canSend(player, Menu.TYPE)) {
            ServerPlayNetworking.send(player, new Menu(doctor.getId(), doctor.style().ordinal(), mode));
        }
    }

    record Menu(int doctor, int style, int mode) implements CustomPacketPayload {
        static final Type<Menu> TYPE = new Type<>(Platform.id("hospital_doctor_menu"));
        static final StreamCodec<RegistryFriendlyByteBuf, Menu> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Menu::doctor,
            ByteBufCodecs.VAR_INT, Menu::style,
            ByteBufCodecs.VAR_INT, Menu::mode,
            Menu::new);

        @Override
        public Type<Menu> type() {
            return TYPE;
        }
    }

    record Choose(int doctor, int action) implements CustomPacketPayload {
        static final Type<Choose> TYPE = new Type<>(Platform.id("hospital_doctor_choice"));
        static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Choose::doctor,
            ByteBufCodecs.VAR_INT, Choose::action,
            Choose::new);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }
}
