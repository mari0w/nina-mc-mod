package com.ninamc;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class PianoMusic {
    static final int NOTE_COUNT = 25;
    private static final int BURST = 10;
    private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Performance> PERFORMANCE =
        AttachmentRegistry.create(Platform.id("piano_performance"), builder -> builder.initializer(Performance::new));
    private static final SoundEvent UPRIGHT = registerSound("piano.upright");
    private static final SoundEvent ELECTRIC = registerSound("piano.electric");

    private static SoundEvent registerSound(String name) {
        var id = Platform.id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createFixedRangeEvent(id, 20));
    }

    static void register() {
        Platform.clientboundPlay().register(Open.TYPE, Open.CODEC);
        Platform.serverboundPlay().register(Note.TYPE, Note.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Note.TYPE, (packet, context) -> play(context.player(), packet));
    }

    static void open(ServerPlayer player, BlockPos pos) {
        var world = player.level();
        if (canReach(player, pos) && world.getBlockState(pos).is(Piano.BLOCK) && ServerPlayNetworking.canSend(player, Open.TYPE)) {
            var session = ((AttachmentTarget) player).getAttachedOrCreate(PERFORMANCE);
            session.world = world;
            session.pos = pos.immutable();
            ServerPlayNetworking.send(player, new Open(session.pos));
        }
    }

    static boolean inRange(Vec3 eye, double interactionRange, BlockPos pos) {
        double reach = interactionRange + 0.5;
        return eye.distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach;
    }

    private static boolean canReach(ServerPlayer player, BlockPos pos) {
        var world = player.level();
        return player.isAlive() && !player.isSpectator() && inRange(player.getEyePosition(), player.blockInteractionRange(), pos)
            && world.isLoaded(pos) && world.mayInteract(player, pos);
    }

    private static void play(ServerPlayer player, Note packet) {
        var session = ((AttachmentTarget) player).getAttached(PERFORMANCE);
        var world = player.level();
        int note = packet.semitone();
        var pos = packet.pos();
        if (session == null || world != session.world || !pos.equals(session.pos)
            || note < 0 || note >= NOTE_COUNT || !canReach(player, pos)) {
            return;
        }
        var state = world.getBlockState(pos);
        if (!state.is(Piano.BLOCK) || !session.takeNote(world.getGameTime())) {
            return;
        }
        var sound = Piano.style(state) == 0 ? UPRIGHT : ELECTRIC;
        world.playSound(null, pos, sound, SoundSource.BLOCKS, 0.7F, pitch(note));
    }

    static float pitch(int note) {
        return (float) Math.pow(2.0, (note - 12) / 12.0);
    }

    static final class Performance {
        private ServerLevel world;
        private BlockPos pos;
        private long lastTick;
        private int available = BURST;

        boolean takeNote(long tick) {
            // Refill one note per server tick while allowing a short chord to play at once.
            available = Math.min(BURST, available + (int) Math.clamp(tick - lastTick, 0, BURST));
            lastTick = tick;
            if (available == 0) {
                return false;
            }
            available--;
            return true;
        }
    }

    record Open(BlockPos pos) implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(Platform.id("piano_open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::pos, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    record Note(BlockPos pos, int semitone) implements CustomPacketPayload {
        static final Type<Note> TYPE = new Type<>(Platform.id("piano_note"));
        static final StreamCodec<RegistryFriendlyByteBuf, Note> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Note::pos, ByteBufCodecs.VAR_INT, Note::semitone, Note::new);

        @Override
        public Type<Note> type() {
            return TYPE;
        }
    }
}
