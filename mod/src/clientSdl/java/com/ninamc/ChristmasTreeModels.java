package com.ninamc;

import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.Variant;

final class ChristmasTreeModels {
    private ChristmasTreeModels() {
    }

    static void register(int emptyModel, String[] emptyByStyle) {
        var emptyParts = Arrays.stream(emptyByStyle).map(rows -> {
            var parts = new BitSet();
            if (!rows.isEmpty()) {
                for (var row : rows.split(",")) {
                    parts.set(Integer.parseInt(row));
                }
            }
            return parts;
        }).toArray(BitSet[]::new);

        ModelLoadingPlugin.register(context -> context.registerBlockStateResolver(ChristmasTree.BLOCK, resolver -> {
            var models = new HashMap<String, BlockStateModel.UnbakedRoot>();
            var kind = FurnitureAppearance.Kind.CHRISTMAS_TREE;
            for (var state : resolver.block().getStateDefinition().getPossibleStates()) {
                int style = state.getValue(kind.style);
                int model = ChristmasTree.modelPart(state);
                int visibleModel = emptyParts[style].get(model) ? emptyModel : model;
                var color = state.getValue(FurnitureAppearance.COLOR);
                String subdirectory = color == FurnitureAppearance.Palette.ORIGINAL ? "" : color.id + "/";
                String modelPath = "block/furniture/christmas_tree/" + kind.styles.get(style) + "/"
                    + subdirectory + "part_" + visibleModel;
                resolver.setModel(state, models.computeIfAbsent(modelPath,
                    path -> new SingleVariant.Unbaked(new Variant(Platform.id(path))).asRoot()));
            }
        }));
    }
}
