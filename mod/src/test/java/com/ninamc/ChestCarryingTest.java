package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class ChestCarryingTest {
    @TempDir
    Path temporary;

    @Test
    void preservesBothHalvesInOrderAfterReloading() throws IOException {
        CompoundTag left = chestContents("Left supplies", 3);
        CompoundTag right = chestContents("Right supplies", 41);
        Path saved = temporary.resolve("carried-chest.nbt");
        try (var output = new DataOutputStream(Files.newOutputStream(saved))) {
            NbtIo.write(ChestCarrying.Contents.pack(List.of(left, right)), output);
        }
        try (var input = new DataInputStream(Files.newInputStream(saved))) {
            var reloaded = NbtIo.read(input, NbtAccounter.unlimitedHeap());
            assertEquals(List.of(left, right), ChestCarrying.Contents.unpack(reloaded));
        }
    }

    @Test
    void keepsPreviouslyCarriedSingleChestsReadable() {
        CompoundTag single = chestContents("Previously carried", 17);
        assertEquals(List.of(single), ChestCarrying.Contents.unpack(single));
        assertSame(single, ChestCarrying.Contents.pack(List.of(single)));
    }

    @Test
    void refusesAnIncompletePair() {
        CompoundTag malformed = ChestCarrying.Contents.pack(List.of());
        assertTrue(ChestCarrying.Contents.unpack(malformed).isEmpty());
    }

    private static CompoundTag chestContents(String name, int count) {
        var item = new CompoundTag();
        item.putString("id", "minecraft:iron_ingot");
        item.putByte("Slot", (byte) 0);
        item.putInt("count", count);
        var items = new ListTag();
        items.add(item);
        var data = new CompoundTag();
        data.putString("CustomName", name);
        data.put("Items", items);
        return data;
    }
}
