package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
    void saveDataRoundTripsNamedAndDefaultStations() {
        var points = List.of(stone(1, 4, "河边小屋"), stone(2, -72, ""));
        var codec = WaystoneData.CODEC.listOf();
        var encoded = codec.encodeStart(JsonOps.INSTANCE, points).getOrThrow();

        assertEquals(points, codec.parse(JsonOps.INSTANCE, encoded).getOrThrow());
    }

    private static WaystoneData stone(int id, int x, String name) {
        return new WaystoneData(new UUID(0, id), new BlockPos(x, 64, 4), name);
    }
}
