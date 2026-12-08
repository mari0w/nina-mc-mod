package com.ninamc;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

final class Stethoscope extends BlockItem {
    private static final SoundEvent HEARTBEAT = SoundEvent.createVariableRangeEvent(Platform.id("hospital.heartbeat"));
    private static final int COOLDOWN_TICKS = 60;

    Stethoscope(Block block, Properties properties) {
        super(block, properties);
    }

    static void registerSound() {
        Registry.register(BuiltInRegistries.SOUND_EVENT, HEARTBEAT.location(), HEARTBEAT);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player listener, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof Player patient)) {
            return InteractionResult.PASS;
        }
        return listen(stack, listener, patient);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        return player.isShiftKeyDown() ? listen(player.getItemInHand(hand), player, player) : InteractionResult.PASS;
    }

    private static InteractionResult listen(ItemStack stack, Player listener, Player patient) {
        if (listener.isSpectator() || patient.isSpectator() || !listener.isAlive() || !patient.isAlive()) {
            return InteractionResult.PASS;
        }
        if (listener.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.FAIL;
        }
        if (listener instanceof ServerPlayer serverListener && patient instanceof ServerPlayer serverPatient) {
            var ear = serverListener.getEyePosition();
            var sound = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(HEARTBEAT);
            float pitch = Wardrobe.isBaby(serverPatient) ? 1.32F : 1.0F;
            serverListener.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS,
                ear.x, ear.y, ear.z, 0.9F, pitch, serverListener.getRandom().nextLong()));
            serverListener.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
        }
        return InteractionResult.SUCCESS;
    }
}
