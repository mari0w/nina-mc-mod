package com.ninamc;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class HospitalBed extends BedBlock {
    private static final BedRule RECOVERY_REST =
        new BedRule(BedRule.Rule.ALWAYS, BedRule.Rule.NEVER, false, false, Optional.empty());
    private static final Map<Direction, VoxelShape> HEAD_SHAPE = Shapes.rotateHorizontal(Shapes.or(
        box(1, 0, 0, 15, 9, 16), box(1, 9, 0.25, 15, 14, 1.5)));
    private static final Map<Direction, VoxelShape> FOOT_SHAPE = Shapes.rotateHorizontal(Shapes.or(
        box(1, 0, 0, 15, 9, 16), box(1, 9, 14.5, 15, 12, 15.75)));
    static final HospitalBed BLOCK = create();

    private HospitalBed(Properties properties) {
        super(DyeColor.WHITE, properties);
    }

    private static HospitalBed create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("hospital_bed"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new HospitalBed(Properties.of().setId(key)
            .strength(1.4F).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.IMMOVEABLE)));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("hospital_bed"));
        var item = Registry.register(BuiltInRegistries.ITEM, key,
            new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                BlockHitResult hit) {
        if (!level.isClientSide()) {
            player.sendOverlayMessage(Component.translatable("nina_mc_mod.hospital.bed_hint"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state, level, pos, previous, moved);
        if (!previous.is(this) && state.getValue(PART) == BedPart.HEAD && level instanceof ServerLevel serverLevel) {
            HospitalBeds.record(serverLevel, pos);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        if (state.getValue(PART) == BedPart.HEAD && !level.getBlockState(pos).is(this)) {
            HospitalBeds.remove(level, pos);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(PART) == BedPart.HEAD ? HEAD_SHAPE : FOOT_SHAPE).get(state.getValue(FACING));
    }

    @Override
    public OptionalDouble getSleepHeight(BlockState state, Level level, BlockPos pos) {
        return OptionalDouble.of(9.0 / 16.0);
    }

    @Override
    public BedRule getBedRule(Level level, BlockPos pos) {
        return RECOVERY_REST;
    }

    static boolean complete(ServerLevel level, BlockPos head) {
        var state = level.getBlockState(head);
        if (!state.is(BLOCK) || state.getValue(PART) != BedPart.HEAD) {
            return false;
        }
        var foot = level.getBlockState(foot(head, state));
        return foot.is(BLOCK) && foot.getValue(PART) == BedPart.FOOT && foot.getValue(FACING) == state.getValue(FACING);
    }

    static boolean available(ServerLevel level, BlockPos head) {
        if (!level.getWorldBorder().isWithinBounds(head) || !complete(level, head)) {
            return false;
        }
        var state = level.getBlockState(head);
        return clearAbove(level, head) && clearAbove(level, foot(head, state))
            && level.players().stream().noneMatch(player -> player.getSleepingPos().filter(head::equals).isPresent());
    }

    private static BlockPos foot(BlockPos head, BlockState state) {
        return head.relative(state.getValue(FACING).getOpposite());
    }

    private static boolean clearAbove(ServerLevel level, BlockPos pos) {
        var above = pos.above();
        var state = level.getBlockState(above);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, above).isEmpty();
    }
}
