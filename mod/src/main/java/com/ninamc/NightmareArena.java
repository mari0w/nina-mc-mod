package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

final class NightmareArena {
    static final int FLOOR = 72;
    static final int HALF_WIDTH = 14;
    static final int HALF_LENGTH = 16;

    private NightmareArena() {
    }

    static void build(ServerLevel level, int center) {
        BlockPos built = new BlockPos(center, FLOOR - 1, 0);
        if (level.getBlockState(built).is(Blocks.POLISHED_BLACKSTONE)) {
            return;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Block purpleGlass = colored("purple_stained_glass");
        for (int x = -HALF_WIDTH; x <= HALF_WIDTH; x++) {
            for (int z = -HALF_LENGTH; z <= HALF_LENGTH; z++) {
                boolean edge = Math.abs(x) == HALF_WIDTH || Math.abs(z) == HALF_LENGTH;
                boolean avenue = Math.abs(x) <= 2 || Math.abs(z) <= 2;
                boolean ring = Math.max(Math.abs(x), Math.abs(z)) == 8;
                boolean lamp = (ring && (x == 0 || z == 0 || Math.abs(x) == Math.abs(z)))
                    || (Math.abs(x) == 12 && z % 4 == 0) || (Math.abs(z) == 14 && x % 4 == 0);
                Block floor = lamp ? Blocks.SEA_LANTERN : edge || ring ? Blocks.CRYING_OBSIDIAN
                    : avenue ? Blocks.POLISHED_DEEPSLATE : (x + z) % 5 == 0
                        ? Blocks.CHISELED_DEEPSLATE : Blocks.DEEPSLATE_TILES;
                place(level, pos, center + x, FLOOR, z, floor);
                place(level, pos, center + x, FLOOR + 11, z, edge ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.TINTED_GLASS);
                if (edge) {
                    int along = Math.abs(x) == HALF_WIDTH ? z : x;
                    for (int y = 1; y <= 10; y++) {
                        Block wall = y == 4 && Math.floorMod(along, 4) == 0 ? Blocks.PEARLESCENT_FROGLIGHT
                            : along % 6 == 0 ? Blocks.POLISHED_BASALT
                            : y == 5 || y == 9 ? Blocks.POLISHED_BLACKSTONE_BRICKS
                            : y > 5 ? purpleGlass : Blocks.DEEPSLATE_BRICKS;
                        place(level, pos, center + x, FLOOR + y, z, wall);
                    }
                }
            }
        }

        for (int x : new int[] {-7, 7}) {
            for (int z : new int[] {-6, 6}) {
                for (int y = 1; y <= 5; y++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        place(level, pos, center + x + dx, FLOOR + y, z,
                            y == 4 && dx == 0 ? Blocks.SEA_LANTERN
                                : dx == 0 ? Blocks.POLISHED_BASALT : Blocks.POLISHED_BLACKSTONE_BRICKS);
                    }
                }
            }
        }
        for (int z : new int[] {-15, 15}) {
            Block trim = z > 0 ? colored("cyan_concrete") : colored("red_concrete");
            for (int x = -5; x <= 5; x++) {
                for (int y = 1; y <= 8; y++) {
                    if (Math.abs(x) >= 4 || y >= 6) {
                        place(level, pos, center + x, FLOOR + y, z, y == 7 ? trim
                            : y == 6 && Math.abs(x) <= 2 ? Blocks.SEA_LANTERN : Blocks.POLISHED_BLACKSTONE_BRICKS);
                    }
                }
            }
        }
        // Low side platforms reward sprint-jumps while the central route stays flat.
        for (int side : new int[] {-1, 1}) {
            for (int x = 10; x <= 12; x++) {
                for (int z = -3; z <= 3; z++) {
                    place(level, pos, center + side * x, FLOOR + 1, z,
                        Math.abs(z) == 3 ? Blocks.POLISHED_DEEPSLATE : Blocks.BLACKSTONE);
                }
            }
        }
        level.setBlock(built, Blocks.POLISHED_BLACKSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static Block colored(String name) {
        return BuiltInRegistries.BLOCK.getValue(Platform.minecraftId(name));
    }

    private static void place(ServerLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z, Block block) {
        level.setBlock(pos.set(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
