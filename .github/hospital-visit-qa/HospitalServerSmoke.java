package com.ninamc;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class HospitalServerSmoke implements ModInitializer {
    static final BlockPos HEAD = new BlockPos(0, 80, 0);
    static final BlockPos FOOT = HEAD.south();
    static final Vec3 DOCTOR = new Vec3(2.5, 80, 0.5);
    private int phase;
    private Vec3 last;

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, selection) -> {
            dispatcher.register(Commands.literal("test_hospital_prepare").executes(context -> {
                var level = context.getSource().getServer().overworld();
                var base = HospitalBed.BLOCK.defaultBlockState().setValue(HospitalBed.FACING, Direction.NORTH);
                level.setBlock(FOOT, base.setValue(HospitalBed.PART, BedPart.FOOT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                level.setBlock(HEAD, base.setValue(HospitalBed.PART, BedPart.HEAD), Block.UPDATE_ALL);
                require(HospitalBed.complete(level, HEAD), "head and foot");
                require(HospitalDoctor.place(level, DOCTOR, 180), "doctor spawned");
                var player = context.getSource().getServer().getPlayerList().getPlayerByName("NinaQA");
                var vanillaSpawn = player.getRespawnConfig();
                HospitalBed.BLOCK.useWithoutItem(level.getBlockState(HEAD), level, HEAD, player,
                    new BlockHitResult(Vec3.atCenterOf(HEAD), Direction.UP, HEAD, false));
                require(java.util.Objects.equals(vanillaSpawn, player.getRespawnConfig()), "right click must not change spawn");
                System.out.println("HOSPITAL_SCENE_OK");
                return 1;
            }));
            dispatcher.register(Commands.literal("test_doctor_styles").executes(ctx -> {
                var player = ctx.getSource().getServer().getPlayerList().getPlayerByName("NinaQA");
                var doctors = player.level().getEntitiesOfClass(HospitalDoctor.class, player.getBoundingBox().inflate(6));
                HospitalVisit.open(player, doctors.getFirst(), HospitalVisit.APPEARANCE);
                return 1;
            }));
            dispatcher.register(Commands.literal("test_hospital_baby").executes(ctx -> {
                var player = ctx.getSource().getServer().getPlayerList().getPlayerByName("NinaQA");
                try {
                    var worn = Wardrobe.class.getDeclaredField("WORN");
                    worn.setAccessible(true);
                    @SuppressWarnings("unchecked") var kind = (net.fabricmc.fabric.api.attachment.v1.AttachmentType<String>) worn.get(null);
                    ((net.fabricmc.fabric.api.attachment.v1.AttachmentTarget) player).setAttached(kind, "baby_twin_braids");
                    net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, new Wardrobe.Worn(player.getUUID(), "baby_twin_braids"));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                return 1;
            }));
            dispatcher.register(Commands.literal("test_hospital_boundary").executes(context -> {
                var player = context.getSource().getServer().getPlayerList().getPlayerByName("NinaQA");
                last = player.position();
                player.teleportTo(27.5, 80, 0.5);
                phase = 3;
                return 1;
            }));
            dispatcher.register(Commands.literal("test_hospital_consult").executes(context -> {
                var player = context.getSource().getServer().getPlayerList().getPlayerByName("NinaQA");
                require(HospitalRecovery.isPatient(player), "must be a patient before treatment");
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 1000));
                phase = 5;
                return 1;
            }));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var player = server.getPlayerList().getPlayerByName("NinaQA");
            if (player == null || !player.isAlive()) return;
            if (phase == 0 && HospitalRecovery.isResting(player)) {
                require(player.getSleepingPos().orElseThrow().equals(HEAD), "respawn must use registered hospital bed");
                player.stopSleepInBed(false, false);
                require(player.isSleeping(), "night skip must not wake patient");
                phase = 1;
                System.out.println("HOSPITAL_RESTING_OK");
            }
            if (phase == 1 && HospitalRecovery.isPatient(player) && !player.isSleeping() && player.getHealth() == 1) {
                require(player.getMaxHealth() == 1, "health cap should be half a heart");
                require(player.getAttributeValue(Attributes.MOVEMENT_SPEED) < 0.02, "walking must be slow");
                phase = 2;
                System.out.println("HOSPITAL_RESTRICTED_OK");
            }
            if (phase == 3 && player.position().distanceToSqr(last) < 0.25) {
                phase = 4;
                System.out.println("HOSPITAL_BOUNDARY_OK");
            }
            if (phase == 5 && !HospitalRecovery.isPatient(player)) {
                require(player.getHealth() == player.getMaxHealth() && player.getMaxHealth() > 1, "health should recover");
                require(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > .08, "speed should recover");
                require(!player.hasEffect(MobEffects.MINING_FATIGUE), "harmful effect should be cleared");
                require(player.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "armor must be preserved");
                phase = 6;
                System.out.println("HOSPITAL_RECOVERY_OK");
            }
        });
    }

    private static void require(boolean valid, String description) {
        if (!valid) throw new IllegalStateException(description);
    }
}
