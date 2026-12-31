package com.ninamc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

final class WoodEdit {
    private final Map<ServerPlayer, Selection> selections = new IdentityHashMap<>();

    void register() {
        AttackBlockCallback.EVENT.register((player, level, hand, pos, face) ->
            select(player, hand, pos, true));
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
            select(player, hand, hit.getBlockPos(), false));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> selections.remove(handler.player));
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> {
            registerSet(dispatcher, "set");
            registerSet(dispatcher, "/set");
        });
    }

    private InteractionResult select(Player player, InteractionHand hand, BlockPos position, boolean first) {
        if (hand != InteractionHand.MAIN_HAND || !player.isCreative()
            || !player.getMainHandItem().is(Items.WOODEN_AXE)) {
            return InteractionResult.PASS;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            ResourceKey<Level> dimension = serverPlayer.level().dimension();
            Selection selection = selections.get(serverPlayer);
            if (selection == null || !selection.dimension().equals(dimension)) {
                selection = new Selection(dimension, null, null);
            }

            BlockPos corner = position.immutable();
            selections.put(serverPlayer, first
                ? new Selection(dimension, corner, selection.second())
                : new Selection(dimension, selection.first(), corner));
            String message = first ? "nina_mc_mod.wood_edit.first_corner" : "nina_mc_mod.wood_edit.second_corner";
            serverPlayer.sendSystemMessage(Component.translatable(message, corner.toShortString()));
        }

        return InteractionResult.SUCCESS;
    }

    private void registerSet(CommandDispatcher<CommandSourceStack> dispatcher, String literal) {
        dispatcher.register(Commands.literal(literal)
            .requires(source -> source.getEntity() instanceof ServerPlayer player && player.isCreative())
            .executes(context -> fill(dispatcher, context.getSource(), false))
            .then(Commands.literal("hand").executes(context -> fill(dispatcher, context.getSource(), false)))
            .then(Commands.literal("0").executes(context -> fill(dispatcher, context.getSource(), true))));
    }

    private int fill(CommandDispatcher<CommandSourceStack> dispatcher, CommandSourceStack source, boolean clear)
        throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Selection selection = selections.get(player);
        if (selection == null || selection.first() == null || selection.second() == null
            || !selection.dimension().equals(source.getLevel().dimension())
            || !selection.dimension().equals(player.level().dimension())) {
            source.sendFailure(Component.translatable("nina_mc_mod.wood_edit.missing_selection"));
            return 0;
        }

        Block block = Blocks.AIR;
        if (!clear) {
            if (!(player.getMainHandItem().getItem() instanceof BlockItem held)) {
                source.sendFailure(Component.translatable("nina_mc_mod.wood_edit.hold_block"));
                return 0;
            }
            block = held.getBlock();
        }

        return dispatcher.execute(
            "fill %s %s %s".formatted(coordinates(selection.first()), coordinates(selection.second()),
                BuiltInRegistries.BLOCK.getKey(block)),
            source.withPermission(Permissions.COMMANDS_GAMEMASTER::equals));
    }

    private static String coordinates(BlockPos position) {
        return position.getX() + " " + position.getY() + " " + position.getZ();
    }

    private record Selection(ResourceKey<Level> dimension, BlockPos first, BlockPos second) {}
}
