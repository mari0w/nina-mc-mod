package com.ninamc;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import static net.minecraft.world.level.block.Block.box;

final class FurnitureBedModels {
    private static final boolean[] DOUBLE = {${furnitureBedWidths}};
    private static final List<List<Map<Direction, VoxelShape>>> SHAPES = List.of(
        ${furnitureBedShapes}
    );

    static boolean isDouble(int style) {
        return DOUBLE[style];
    }

    static Map<Direction, VoxelShape> shape(int style, BedPart part, boolean wing) {
        int side = wing && isDouble(style) ? 2 : 0;
        return SHAPES.get(style).get(side + (part == BedPart.HEAD ? 0 : 1));
    }

    private static Map<Direction, VoxelShape> part(VoxelShape first, VoxelShape... others) {
        return Shapes.rotateHorizontal(Shapes.or(first, others));
    }
}
