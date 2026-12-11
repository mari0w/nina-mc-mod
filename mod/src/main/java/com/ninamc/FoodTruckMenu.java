package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class FoodTruckMenu extends AbstractContainerMenu {
    static final int BURGER_BUTTON = 0;
    static final int ICE_CREAM_BUTTON = 1;
    static final MenuType<FoodTruckMenu> TYPE = new MenuType<>(FoodTruckMenu::new, FeatureFlags.DEFAULT_FLAGS);
    private static final Component TITLE = Component.translatable("nina_mc_mod.food_truck.menu");
    private static final String TRUCK = "street_food_truck";
    private static Item burger;
    private static Item iceCream;

    private final ContainerLevelAccess access;

    private FoodTruckMenu(int id, Inventory inventory) {
        this(id, ContainerLevelAccess.NULL);
    }

    private FoodTruckMenu(int id, ContainerLevelAccess access) {
        super(TYPE, id);
        this.access = access;
    }

    static void register() {
        burger = registerFood("food_truck_burger", 8, 0.6f);
        iceCream = registerFood("food_truck_ice_cream", 3, 0.3f);
        var foodTab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("food_and_drinks"));
        CreativeModeTabEvents.modifyOutputEvent(foodTab).register(output -> {
            output.accept(burger);
            output.accept(iceCream);
        });
        Registry.register(BuiltInRegistries.MENU, Platform.id("food_truck"), TYPE);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var pos = hit.getBlockPos();
            if (hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || player.isSpectator()
                || !atWindow(player, pos, level.getBlockState(pos))) {
                return InteractionResult.PASS;
            }
            if (player instanceof ServerPlayer viewer && level instanceof ServerLevel world) {
                if (!canOrder(viewer, world, pos)) {
                    return InteractionResult.PASS;
                }
                var access = ContainerLevelAccess.create(world, pos);
                viewer.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new FoodTruckMenu(id, access), TITLE));
            }
            return InteractionResult.SUCCESS;
        });
    }

    private static Item registerFood(String id, int nutrition, float saturation) {
        var key = ResourceKey.create(Registries.ITEM, Platform.id(id));
        var food = new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build();
        return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).food(food)));
    }

    static ItemStack serving(int button) {
        return switch (button) {
            case BURGER_BUTTON -> new ItemStack(burger);
            case ICE_CREAM_BUTTON -> new ItemStack(iceCream);
            default -> ItemStack.EMPTY;
        };
    }

    private static boolean atWindow(Player player, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof HospitalAssembly truck) || !TRUCK.equals(truck.fixtureId())) {
            return false;
        }
        var facing = state.getValue(ShopFixture.FACING);
        var right = facing.getClockWise();
        var root = truck.root(pos, state);
        var offset = pos.subtract(root);
        var eye = player.getEyePosition().subtract(Vec3.atCenterOf(root));
        int column = offset.getX() * right.getStepX() + offset.getZ() * right.getStepZ();
        int depth = offset.getX() * facing.getStepX() + offset.getZ() * facing.getStepZ();
        return depth == 0 && column >= 0 && column < 3
            && eye.x * facing.getStepX() + eye.z * facing.getStepZ() > 0;
    }

    private static boolean canOrder(ServerPlayer player, ServerLevel world, BlockPos pos) {
        if (!world.isLoaded(pos) || !player.isWithinBlockInteractionRange(pos, 0)) {
            return false;
        }
        var state = world.getBlockState(pos);
        if (!atWindow(player, pos, state)) {
            return false;
        }
        var truck = (HospitalAssembly) state.getBlock();
        var root = truck.root(pos, state);
        return world.isLoaded(root) && truck.canEdit(world, root, world.getBlockState(root), player);
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && !player.isSpectator()
            && access.evaluate((level, pos) -> player instanceof ServerPlayer serverPlayer
                && level instanceof ServerLevel world && player.level() == world && canOrder(serverPlayer, world, pos), true);
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer viewer) || viewer.containerMenu != this || !stillValid(viewer)) {
            return false;
        }
        var stack = serving(button);
        if (stack.isEmpty()) {
            return false;
        }
        var inventory = viewer.getInventory();
        if (inventory.getFreeSlot() < 0 && inventory.getSlotWithRemainingSpace(stack) < 0) {
            viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.food_truck.inventory_full"));
            return true;
        }
        inventory.add(stack);
        viewer.closeContainer();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
