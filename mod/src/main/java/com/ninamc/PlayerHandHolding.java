package com.ninamc;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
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
import net.minecraft.world.entity.player.Player;

/** The server owns the two-way, temporary link. The follower walks using normal player input. */
public final class PlayerHandHolding {
    public record Link(int partnerId, boolean leading, boolean leftSide) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Link> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Link::partnerId, ByteBufCodecs.BOOL, Link::leading,
            ByteBufCodecs.BOOL, Link::leftSide, Link::new);
    }

    private record Pair(ServerPlayer leader, ServerPlayer follower) {}

    private static final AttachmentType<Link> LINK = AttachmentRegistry.create(Platform.id("hand_holding"),
        builder -> builder.syncWith(Link.CODEC, AttachmentSyncPredicate.all()));
    private static final Map<ServerPlayer, Pair> PAIRS = new HashMap<>();

    private PlayerHandHolding() {}

    static void register() {
        Platform.serverboundPlay().register(Toggle.TYPE, Toggle.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Toggle.TYPE, (request, context) -> {
            var player = context.player();
            if (player.level().getEntity(request.targetId()) instanceof ServerPlayer target) {
                toggle(player, target);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> release(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> release(oldPlayer));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (Pair pair : Set.copyOf(PAIRS.values())) {
                var leader = pair.leader();
                var follower = pair.follower();
                if (!valid(leader, follower)) {
                    release(leader);
                }
            }
        });
    }

    public static Link link(Entity entity) {
        return ((AttachmentTarget) entity).getAttached(LINK);
    }

    public static Player partner(Entity entity) {
        Link link = link(entity);
        if (link == null || !(entity.level().getEntity(link.partnerId()) instanceof Player other)) {
            return null;
        }
        Link reciprocal = link(other);
        return reciprocal != null && reciprocal.partnerId() == entity.getId()
            && reciprocal.leading() != link.leading() && reciprocal.leftSide() == link.leftSide() ? other : null;
    }

    private static void toggle(ServerPlayer player, ServerPlayer target) {
        if (player == target || !player.isWithinEntityInteractionRange(target, 0) || !player.hasLineOfSight(target)) {
            return;
        }
        Pair current = PAIRS.get(player);
        if (current != null && current == PAIRS.get(target)) {
            release(player);
            return;
        }
        if (!valid(player, target)) {
            notice(player, "unavailable");
            return;
        }
        if (current != null || PAIRS.containsKey(target)) {
            notice(player, "busy");
            return;
        }
        Pair pair = new Pair(player, target);
        boolean left = HandHoldingMotion.onLeft(target.position().subtract(player.position()), player.getYRot());
        PAIRS.put(player, pair);
        PAIRS.put(target, pair);
        ((AttachmentTarget) player).setAttached(LINK, new Link(target.getId(), true, left));
        ((AttachmentTarget) target).setAttached(LINK, new Link(player.getId(), false, left));
        notice(player, "leading");
        notice(target, "following");
    }

    private static boolean valid(ServerPlayer leader, ServerPlayer follower) {
        return leader.level() == follower.level() && canWalk(leader) && canWalk(follower)
            && leader.distanceToSqr(follower) <= HandHoldingMotion.MAX_DISTANCE * HandHoldingMotion.MAX_DISTANCE;
    }

    private static boolean canWalk(ServerPlayer player) {
        return player.isAlive() && !player.hasDisconnected() && !player.isSpectator() && !player.isSleeping()
            && !player.isPassenger() && !player.isShiftKeyDown() && !player.getAbilities().flying
            && !player.isFallFlying() && !player.isSwimming() && !HospitalRecovery.isPatient(player)
            && !BabyStroller.isHoldingHandle(player);
    }

    private static void release(ServerPlayer player) {
        Pair pair = PAIRS.remove(player);
        if (pair == null) {
            return;
        }
        for (ServerPlayer member : new ServerPlayer[] {pair.leader(), pair.follower()}) {
            PAIRS.remove(member);
            ((AttachmentTarget) member).removeAttached(LINK);
            if (!member.hasDisconnected()) {
                notice(member, "released");
            }
        }
    }

    private static void notice(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable("nina_mc_mod.hand_holding." + key), true);
    }

    public record Toggle(int targetId) implements CustomPacketPayload {
        public static final Type<Toggle> TYPE = new Type<>(Platform.id("toggle_hand_holding"));
        static final StreamCodec<RegistryFriendlyByteBuf, Toggle> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Toggle::targetId, Toggle::new);

        @Override
        public Type<Toggle> type() {
            return TYPE;
        }
    }
}
