package com.ninamc;

import com.ninamc.core.FacialExpression;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** The server owns expression choices and injury overrides. Only changes are synchronized. */
public final class PlayerExpressions {
    private static final AttachmentType<Integer> EXPRESSION = AttachmentRegistry.create(
        Platform.id("facial_expression"), builder -> builder.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));
    private static final Map<ServerPlayer, FacialExpression.State> STATES = new WeakHashMap<>();

    private PlayerExpressions() {
    }

    static void register() {
        Platform.serverboundPlay().register(Cycle.TYPE, Cycle.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Cycle.TYPE, (payload, context) -> cycle(context.player()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> STATES.remove(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                var state = state(player);
                sync(player, state.tick(player.hurtTime > 0, !player.isAlive(), HospitalRecovery.isPatient(player)));
            }
        });
    }

    private static FacialExpression.State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player, ignored -> new FacialExpression.State());
    }

    private static void cycle(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }
        var state = state(player);
        FacialExpression selected = state.cycle();
        sync(player, state.visible(false, HospitalRecovery.isPatient(player)));
        player.sendSystemMessage(Component.translatable("nina_mc_mod.expression.selected",
            Component.translatable("nina_mc_mod.expression." + selected.name().toLowerCase(java.util.Locale.ROOT))), true);
    }

    private static void sync(ServerPlayer player, FacialExpression expression) {
        var target = (AttachmentTarget) player;
        if (target.getAttachedOrElse(EXPRESSION, 0) != expression.ordinal()) {
            if (expression == FacialExpression.NORMAL) {
                target.removeAttached(EXPRESSION);
            } else {
                target.setAttached(EXPRESSION, expression.ordinal());
            }
        }
    }

    public static FacialExpression visible(Entity entity) {
        return FacialExpression.fromId(((AttachmentTarget) entity).getAttachedOrElse(EXPRESSION, 0));
    }

    record Cycle() implements CustomPacketPayload {
        static final Type<Cycle> TYPE = new Type<>(Platform.id("cycle_expression"));
        static final StreamCodec<RegistryFriendlyByteBuf, Cycle> CODEC = StreamCodec.unit(new Cycle());

        @Override
        public Type<Cycle> type() {
            return TYPE;
        }
    }
}
