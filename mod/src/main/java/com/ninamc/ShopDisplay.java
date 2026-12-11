package com.ninamc;

import java.util.List;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class ShopDisplay extends ShopFixture implements EntityBlock {
    static final String WINDOW = "shop_display_window";
    static final String CASE = "shop_display_case";
    static final String SHELF = "shop_goods_shelf";
    static final String SHOWCASE = "street_showcase";
    static final String LAYERED_SHELF = "street_layered_shelf";
    static final String MUSEUM_CASE = "museum_display_case";
    static final int COLUMNS = 3;
    static final int MAX_SLOTS = 9;
    private static final List<Tier> SILL = List.of(new Tier(3.65, 10.55, 2.65, 4.7));
    private static final List<Tier> TRANSOM = List.of(new Tier(1.7, 10.55, 0.85, 4.7));
    private static final List<Tier> CASE_TIERS = List.of(
        new Tier(2.85, 7.3, 1.75, 0.91), new Tier(8.1, 8.2, 7.25, 2.26));
    private static final List<Tier> SHELF_TIERS = List.of(
        new Tier(2.1, 7.5, 1.3, 1.88), new Tier(7.0, 7.5, 6.2, 1.88), new Tier(11.55, 7.5, 10.75, 1.88));
    private static final List<Tier> MUSEUM_TIERS = List.of(new Tier(8.5, 7.6, 6.2, 1.21));
    private static BlockEntityType<ShopDisplayContents> type;
    ShopDisplay(Properties properties, Design design) {
        super(properties, design);
    }

    static void register() {
        type = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Platform.id("shop_display_contents"),
            FabricBlockEntityTypeBuilder.create(ShopDisplayContents::new, block(WINDOW), block(CASE), block(SHELF),
                block(SHOWCASE), block(LAYERED_SHELF), block(MUSEUM_CASE)).build());
    }

    static BlockEntityType<ShopDisplayContents> contentsType() {
        return type;
    }

    @Override
    public ShopDisplayContents newBlockEntity(BlockPos pos, BlockState state) {
        return new ShopDisplayContents(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (fixtureId().equals(MUSEUM_CASE) && level instanceof ServerLevel
            && placer instanceof Player player && level.getBlockEntity(pos) instanceof ShopDisplayContents contents) {
            contents.setCurator(player.getUUID());
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var below = level.getBlockState(pos.below());
        return fixtureId().equals(WINDOW) && below.is(this) && below.getValue(FACING) == state.getValue(FACING)
            || super.canSurvive(state, level, pos);
    }

    List<Tier> tiers(BlockState state) {
        return switch (fixtureId()) {
            case WINDOW -> state.getValue(STYLE) == 0 ? SILL : TRANSOM;
            case CASE, SHOWCASE -> CASE_TIERS;
            case MUSEUM_CASE -> MUSEUM_TIERS;
            default -> SHELF_TIERS;
        };
    }

    static double slotCenter(int column) {
        return 3.5 + column * 4.5;
    }

    private int selectedSlot(BlockState state, BlockPos pos, Vec3 hit) {
        Direction right = state.getValue(FACING).getClockWise();
        double along = (hit.x - pos.getX() - 0.5) * right.getStepX() + (hit.z - pos.getZ() - 0.5) * right.getStepZ();
        double x = 8 + along * 16;
        int column = Math.clamp((int) Math.round((x - slotCenter(0)) / 4.5), 0, COLUMNS - 1);
        List<Tier> tiers = tiers(state);
        double y = (hit.y - pos.getY()) * 16;
        int row = 0;
        for (int index = 1; index < tiers.size(); index++) {
            if (y >= tiers.get(index).labelCenter - 0.65) {
                row = index;
            }
        }
        return row * COLUMNS + column;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || held.is(asItem())) {
            return InteractionResult.PASS;
        }
        return useDisplay(held, state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        return useDisplay(ItemStack.EMPTY, state, level, pos, player, hit);
    }

    private InteractionResult useDisplay(ItemStack held, BlockState state, Level level, BlockPos pos, Player player,
                                         BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown() || !level.mayInteract(player, pos)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof ShopDisplayContents contents) {
            int slot = selectedSlot(state, pos, hit.getLocation());
            var displayed = contents.item(slot);
            if (fixtureId().equals(MUSEUM_CASE) && !contents.canCurate(player)) {
                var label = contents.label(slot);
                var information = label.isEmpty() ? displayed.getHoverName()
                    : Component.literal(label).append("  ").append(displayed.getHoverName());
                player.sendOverlayMessage(displayed.isEmpty()
                    ? Component.translatable("nina_mc_mod.museum_display.empty")
                    : information);
                return InteractionResult.SUCCESS;
            }
            if (held.is(Items.NAME_TAG)) {
                var name = held.get(DataComponents.CUSTOM_NAME);
                contents.setLabel(slot, name == null ? "" : name.getString());
                player.sendOverlayMessage(Component.translatable(name == null
                    ? "nina_mc_mod.shop_display.label_cleared" : "nina_mc_mod.shop_display.label_set"));
            } else if (held.isEmpty()) {
                if (!displayed.isEmpty()) {
                    var taken = displayed.copy();
                    if (!player.getInventory().add(taken)) {
                        player.sendOverlayMessage(Component.translatable("nina_mc_mod.shop_display.inventory_full"));
                        return InteractionResult.SUCCESS;
                    }
                    contents.setItem(slot, ItemStack.EMPTY);
                }
            } else if (displayed.isEmpty()) {
                contents.setItem(slot, held.copyWithCount(1));
                if (!player.hasInfiniteMaterials()) {
                    held.shrink(1);
                }
            } else {
                player.sendOverlayMessage(Component.translatable("nina_mc_mod.shop_display.slot_occupied"));
            }
        }
        return InteractionResult.SUCCESS;
    }

    record Tier(double surface, double itemDepth, double labelCenter, double labelDepth) {}
}
