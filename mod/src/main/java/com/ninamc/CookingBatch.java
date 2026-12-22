package com.ninamc;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** One persistent batch per vessel. Raw ingredients remain in escrow until a serving is collected. */
final class CookingBatch extends BlockEntity {
    static final int SIZE = 12;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private String recipeKey = "";
    private int remainingTicks;

    CookingBatch(BlockPos pos, BlockState state) {
        super(KitchenCookware.TYPE, pos, state);
    }

    Map<String, Integer> counts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (var stack : items) {
            if (!stack.isEmpty()) {
                String id = KitchenItems.ingredientId(stack);
                counts.merge(id == null ? "unknown" : id, stack.getCount(), Integer::sum);
            }
        }
        return counts;
    }

    boolean empty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    KitchenRecipes.Recipe recipe() {
        return KitchenRecipes.find(recipeKey);
    }

    int remainingTicks() {
        return remainingTicks;
    }

    boolean ready() {
        return recipe() != null && remainingTicks == 0;
    }

    boolean add(KitchenRecipes.Kind kind, ItemStack held, ServerPlayer player) {
        if (recipe() != null) {
            return false;
        }
        String id = KitchenItems.ingredientId(held);
        if (id == null) {
            return false;
        }
        var next = counts();
        next.merge(id, 1, Integer::sum);
        if (KitchenRecipes.possible(kind, next).isEmpty()) {
            return false;
        }
        for (int slot = 0; slot < items.size(); slot++) {
            if (items.get(slot).isEmpty()) {
                items.set(slot, held.copyWithCount(1));
                held.consume(1, player);
                setChanged();
                return true;
            }
        }
        return false;
    }

    void start(KitchenRecipes.Recipe recipe) {
        recipeKey = recipe.key();
        remainingTicks = recipe.seconds() * 20;
        setChanged();
    }

    void advance() {
        remainingTicks = Math.max(0, remainingTicks - 20);
        setChanged();
    }

    /** Return container ingredients once, after the recipe has been served. */
    void serve(ServerLevel world, BlockPos pos, ServerPlayer player) {
        for (var stack : items) {
            if (stack.is(Items.WATER_BUCKET)) {
                KitchenItems.give(world, pos, player, new ItemStack(Items.BUCKET, stack.getCount()));
            } else if (stack.is(KitchenItems.item("steamed_rice"))) {
                KitchenItems.give(world, pos, player, new ItemStack(Items.BOWL, stack.getCount()));
            }
        }
        reset();
    }

    void cancel(ServerLevel world, BlockPos pos, ServerPlayer player) {
        for (var stack : items) {
            if (!stack.isEmpty()) {
                KitchenItems.give(world, pos, player, stack.copy());
            }
        }
        reset();
    }

    private void reset() {
        items.clear();
        recipeKey = "";
        remainingTicks = 0;
        setChanged();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putString("recipe", recipeKey);
        output.putInt("remaining_ticks", remainingTicks);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items.clear();
        ContainerHelper.loadAllItems(input, items);
        recipeKey = input.getStringOr("recipe", "");
        var recipe = recipe();
        if (recipe == null || !recipe.matches(counts())
            || !(getBlockState().getBlock() instanceof KitchenCookware vessel) || recipe.kind() != vessel.kind) {
            recipeKey = "";
            remainingTicks = 0;
        } else {
            remainingTicks = Math.clamp(input.getIntOr("remaining_ticks", recipe.seconds() * 20),
                0, recipe.seconds() * 20);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
        if (level instanceof ServerLevel world) {
            Containers.dropContents(world, pos, items);
            reset();
        }
    }
}
