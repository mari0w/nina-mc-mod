package com.ninamc;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

final class ClientShowerParticles {
    private static final int RADIUS = 16;
    private static final int INTERVAL = 2;
    private static final int DROPS_PER_BURST = 2;
    private final Map<ChunkPos, Set<BlockPos>> runningHeads = new HashMap<>();
    private ClientLevel trackedLevel;

    void chunkLoaded(ClientLevel level, LevelChunk chunk) {
        trackLevel(level);
        var chunkPos = chunk.getPos();
        Set<BlockPos> heads = new HashSet<>();
        var sections = chunk.getSections();
        int startX = chunkPos.getMinBlockX();
        int startZ = chunkPos.getMinBlockZ();
        for (int index = 0; index < sections.length; index++) {
            var section = sections[index];
            if (!section.maybeHas(Shower::isRunningHead)) {
                continue;
            }
            int startY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
            for (int y = 0; y < SectionPos.SECTION_SIZE; y++) {
                for (int z = 0; z < SectionPos.SECTION_SIZE; z++) {
                    for (int x = 0; x < SectionPos.SECTION_SIZE; x++) {
                        if (Shower.isRunningHead(section.getBlockState(x, y, z))) {
                            heads.add(new BlockPos(startX + x, startY + y, startZ + z));
                        }
                    }
                }
            }
        }
        if (heads.isEmpty()) {
            runningHeads.remove(chunkPos);
        } else {
            runningHeads.put(chunkPos, heads);
        }
    }

    void chunkUnloaded(ClientLevel level, LevelChunk chunk) {
        if (level == trackedLevel) {
            runningHeads.remove(chunk.getPos());
        }
    }

    void blockChanged(ClientLevel level, BlockPos pos, BlockState previous, BlockState current) {
        boolean wasRunning = Shower.isRunningHead(previous);
        boolean isRunning = Shower.isRunningHead(current);
        if (wasRunning == isRunning) {
            return;
        }
        trackLevel(level);
        var chunk = new ChunkPos(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        if (isRunning) {
            runningHeads.computeIfAbsent(chunk, ignored -> new HashSet<>()).add(pos.immutable());
        } else {
            var heads = runningHeads.get(chunk);
            if (heads != null) {
                heads.remove(pos);
                if (heads.isEmpty()) {
                    runningHeads.remove(chunk);
                }
            }
        }
    }

    void tick(Minecraft client) {
        var level = client.level;
        trackLevel(level);
        if (level == null || client.player == null || runningHeads.isEmpty() || level.getGameTime() % INTERVAL != 0) {
            return;
        }
        Vec3 eye = client.player.getEyePosition();
        int minX = SectionPos.blockToSectionCoord((int) Math.floor(eye.x - RADIUS));
        int minZ = SectionPos.blockToSectionCoord((int) Math.floor(eye.z - RADIUS));
        int maxX = SectionPos.blockToSectionCoord((int) Math.floor(eye.x + RADIUS));
        int maxZ = SectionPos.blockToSectionCoord((int) Math.floor(eye.z + RADIUS));
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                var heads = runningHeads.get(new ChunkPos(x, z));
                if (heads != null) {
                    for (var pos : heads) {
                        if (eye.distanceToSqr(Vec3.atCenterOf(pos)) <= RADIUS * RADIUS) {
                            var state = level.getBlockState(pos);
                            if (Shower.isRunningHead(state)) {
                                emit(level, pos, state.getValue(BlockStateProperties.HORIZONTAL_FACING));
                            }
                        }
                    }
                }
            }
        }
    }

    private void trackLevel(ClientLevel level) {
        if (trackedLevel != level) {
            trackedLevel = level;
            runningHeads.clear();
        }
    }

    private static void emit(ClientLevel level, BlockPos pos, Direction facing) {
        var random = level.getRandom();
        double x = pos.getX() + 0.5 + facing.getStepX() * 0.055;
        double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.055;
        for (int drop = 0; drop < DROPS_PER_BURST; drop++) {
            level.addParticle(ClientPlatform.showerParticle(), x + (random.nextDouble() - 0.5) * 0.13,
                pos.getY() + 0.535, z + (random.nextDouble() - 0.5) * 0.13, 0, -0.18, 0);
        }
    }
}
