package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

final class WaystoneDataTest {
    @Test
    void frequentDestinationsComeFirstAndOriginIsExcluded() {
        var home = stone(1, 0, "Home");
        var cabin = stone(2, 1, "Cabin");
        var mine = stone(3, 2, "Mine");
        var garden = stone(4, 3, "Garden");
        var stations = List.of(garden, mine, home, cabin);

        assertEquals(List.of(mine, cabin, garden),
            WaystoneData.ordered(stations, home.id(), Map.of(home.id(), 13, mine.id(), 7, cabin.id(), 2)));
        assertEquals(List.of(cabin, garden, mine), WaystoneData.ordered(stations, home.id(), Map.of()));
    }

    @Test
    void identicalNamesUseCoordinatesAsStableTieBreaker() {
        var first = stone(1, 1, "cabin");
        var second = stone(2, 4, "Cabin");
        var origin = stone(3, 5, "");

        assertEquals(List.of(first, second), WaystoneData.ordered(List.of(second, first, origin), origin.id(), Map.of()));
    }

    @Test
    void namesKeepChineseCharactersAndCanResetToEmpty() {
        assertEquals("林间小屋", WaystoneData.cleanName("  林间\u202E小\n屋  "));
        assertEquals("", WaystoneData.cleanName(" \n\t "));
        assertEquals("山".repeat(32), WaystoneData.cleanName("山".repeat(40)));
        assertEquals("山".repeat(31), WaystoneData.cleanName("山".repeat(31) + "🏡"));
        assertEquals("山".repeat(30) + "🏡", WaystoneData.cleanName("山".repeat(30) + "🏡"));
    }

    @Test
    void saveDataRoundTripsSameCoordinatesAcrossDimensions() {
        var home = stone(1, 4, "河边小屋");
        var nether = new WaystoneData(new UUID(0, 2), Level.NETHER, home.pos(), "下界营地");
        var end = new WaystoneData(new UUID(0, 3), Level.END, home.pos(), "");
        var points = List.of(home, nether, end);
        var codec = WaystoneData.CODEC.listOf();
        var encoded = codec.encodeStart(JsonOps.INSTANCE, points).getOrThrow();

        assertEquals(points, codec.parse(JsonOps.INSTANCE, encoded).getOrThrow());
    }

    @Test
    void legacySaveWithoutDimensionKeepsTheOverworldStation() {
        var home = stone(1, 4, "河边小屋");
        var encoded = WaystoneData.CODEC.encodeStart(JsonOps.INSTANCE, home).getOrThrow().getAsJsonObject();
        encoded.remove("dimension");

        assertEquals(home, WaystoneData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
    }

    @Test
    void menuSendsTheDimensionOfEachDestination() {
        var home = stone(1, 4, "家");
        var target = new WaystoneData(new UUID(0, 2), Level.NETHER, home.pos(), "下界");
        var menu = new WaystonePackets.Menu(home, List.of(target), true);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            WaystonePackets.Menu.CODEC.encode(buffer, menu);
            assertEquals(menu, WaystonePackets.Menu.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    private static WaystoneData stone(int id, int x, String name) {
        return new WaystoneData(new UUID(0, id), Level.OVERWORLD, new BlockPos(x, 64, 4), name);
    }
}
