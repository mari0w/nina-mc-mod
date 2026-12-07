package com.ninamc;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;

final class NightmareEscrow {
    private NightmareEscrow() {
    }

    static CompoundTag get(ServerPlayer player) {
        return ((NightmarePlayer) player).nina$getDreamEscrow();
    }

    static boolean capture(ServerPlayer player) {
        var data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
        var inventory = player.getInventory();
        var items = data.list("items", ItemStackWithSlot.CODEC);
        int count = 0;
        // Inventory.save only writes the backpack. Equipment has its own slots.
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                items.add(new ItemStackWithSlot(slot, stack));
                count++;
            }
        }
        data.putInt("slot", player.getInventory().getSelectedSlot());
        data.store("level", Level.RESOURCE_KEY_CODEC, player.level().dimension());
        data.store("position", Vec3.CODEC, player.position());
        data.putFloat("yaw", player.getYRot());
        data.putFloat("pitch", player.getXRot());
        data.store("mode", GameType.CODEC, player.gameMode.getGameModeForPlayer());
        data.putFloat("health", player.getHealth());
        data.putFloat("absorption", player.getAbsorptionAmount());
        data.store("effects", MobEffectInstance.CODEC.listOf(), List.copyOf(player.getActiveEffects()));
        player.getFoodData().addAdditionalSaveData(data.child("food"));
        CompoundTag escrow = data.buildResult();
        var saved = TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), escrow)
            .listOrEmpty("items", ItemStackWithSlot.CODEC);
        int verifiedCount = 0;
        for (ItemStackWithSlot entry : saved) {
            if (!entry.isValidInContainer(inventory.getContainerSize())
                || !ItemStack.matches(inventory.getItem(entry.slot()), entry.stack())) {
                return false;
            }
            verifiedCount++;
        }
        if (verifiedCount != count) {
            return false;
        }
        ((NightmarePlayer) player).nina$setDreamEscrow(escrow);
        return true;
    }

    static ValueInput read(ServerPlayer player) {
        return TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), get(player));
    }

    static void restore(ServerPlayer player, ValueInput data) {
        var inventory = player.getInventory();
        inventory.clearContent();
        for (ItemStackWithSlot item : data.listOrEmpty("items", ItemStackWithSlot.CODEC)) {
            if (item.isValidInContainer(inventory.getContainerSize())) {
                inventory.setItem(item.slot(), item.stack());
            }
        }
        inventory.setSelectedSlot(data.getIntOr("slot", 0));
        player.setGameMode(data.read("mode", GameType.CODEC).orElse(GameType.SURVIVAL));
        player.removeAllEffects();
        data.read("effects", MobEffectInstance.CODEC.listOf()).orElse(List.of()).forEach(player::addEffect);
        player.getFoodData().readAdditionalSaveData(data.childOrEmpty("food"));
        player.setHealth(data.getFloatOr("health", player.getMaxHealth()));
        player.setAbsorptionAmount(data.getFloatOr("absorption", 0));
        player.inventoryMenu.sendAllDataToRemote();
        ((NightmarePlayer) player).nina$setDreamEscrow(null);
    }
}
