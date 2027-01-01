package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class NinaWorldTest {
    private final UUID id = new UUID(42, 1);
    private final NinaWorld shared = new NinaWorld(id, "新大陆", false, false, true, true);
    private final NinaWorld isolated = new NinaWorld(new UUID(42, 2), "新天地", true, true, false, true);

    @BeforeAll
    static void initializeRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void visitKeepsReturnLocationSeparateFromBed() {
        var bed = LevelData.RespawnData.of(Level.OVERWORLD, new BlockPos(12, 65, -28), 20, 0);
        var visit = new WorldVisit(Level.NETHER, new Vec3(-9.5, 86, 102.5), 75, -10, GameType.SURVIVAL,
            Optional.of(new ServerPlayer.RespawnConfig(bed, false)));
        var saved = WorldVisit.CODEC.encodeStart(JsonOps.INSTANCE, visit).getOrThrow();
        assertEquals(visit, WorldVisit.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
    }

    @Test
    void dimensionIdsOnlyUseAssignedIdentity() {
        var renamed = new NinaWorld(id, "../test;other", true, true, true, true);
        assertEquals(shared.mainId(), renamed.mainId());
        assertEquals("nina_worlds:" + id + "_nether", renamed.netherId().toString());
        assertEquals("nina_worlds:" + id + "_end", renamed.endId().toString());
        assertTrue(shared.contains(renamed.endId()));
        assertFalse(shared.contains(isolated.mainId()));
        assertFalse(isolated.contains(isolated.netherId()));
        assertTrue(isolated.contains(isolated.endId()));
        assertFalse(shared.contains(Level.NETHER.identifier()));
        assertTrue(NinaWorld.HOME.contains(Level.END.identifier()));
    }

    @Test
    void displayNameRejectsFormattingAndInvisibleCharacters() {
        assertTrue(NinaWorld.validName("新大陆 2"));
        for (var name : List.of("", "  ", "a\n", "§a", "a\u202eb", "a\u200bb", "山".repeat(25))) {
            assertFalse(NinaWorld.validName(name));
        }
    }

    @Test
    void savedWorldsAndMenuPreserveModesAndOwnership() {
        var list = List.of(shared, isolated);
        var codec = NinaWorld.CODEC.listOf();
        var json = codec.encodeStart(JsonOps.INSTANCE, list).getOrThrow();
        assertEquals(list, codec.parse(JsonOps.INSTANCE, json).getOrThrow());
        var menu = new WorldPackets.Menu(List.of(NinaWorld.HOME, shared, isolated), id, false);
        var buffer = Unpooled.buffer();
        try {
            WorldPackets.Menu.CODEC.encode(buffer, menu);
            assertEquals(menu, WorldPackets.Menu.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void creationRequestBoundsInputAndKeepsBothPortalChoices() {
        var request = new WorldPackets.Create("我的世界", "123", 2, true, false, false, true);
        var buffer = Unpooled.buffer();
        try {
            WorldPackets.Create.CODEC.encode(buffer, request);
            assertEquals(request, WorldPackets.Create.CODEC.decode(buffer));
            assertThrows(RuntimeException.class, () -> WorldPackets.Create.CODEC.encode(buffer,
                new WorldPackets.Create("x".repeat(25), "", 0, false, false, true, true)));
        } finally {
            buffer.release();
        }
    }
}
