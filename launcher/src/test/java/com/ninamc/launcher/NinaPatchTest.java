package com.ninamc.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NinaPatchTest {
    private static final int MAGIC = 0x4e504431;

    @TempDir
    Path temp;

    @Test
    void rebuildsTheArchiveAroundTheRecompressedModEntry() throws IOException {
        byte[] base = randomBytes();
        byte[] changed = Arrays.copyOf(base, base.length + 375);
        Arrays.fill(changed, 4511, 5600, (byte) 9);
        Path installed = archive("previous.jar", base, false);
        Path latest = archive("latest.jar", changed, false);
        Path patch = NinaPatch.create(installed, latest, temp.resolve("assets"));
        assertNotNull(patch);
        try (var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(patch)))) {
            assertEquals(MAGIC, in.readInt());
            assertEquals(changed.length, in.readInt());
        }
        assertTrue(Files.size(patch) < Files.size(latest) / 5);

        Path rebuilt = temp.resolve("rebuilt.jar");
        NinaPatch.apply(installed, patch, rebuilt, (int) Files.size(latest));
        assertEquals(-1, Files.mismatch(latest, rebuilt));
    }

    @Test
    void createsAnOrdinaryPatchWhenTheArchiveStoresTheModUncompressed() throws IOException {
        byte[] base = randomBytes();
        byte[] changed = base.clone();
        Arrays.fill(changed, 4511, 5600, (byte) 9);
        Path installed = archive("previous.jar", base, true);
        Path latest = archive("latest.jar", changed, true);
        Path patch = NinaPatch.create(installed, latest, temp.resolve("assets"));
        assertNotNull(patch);
        try (var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(patch)))) {
            assertEquals(MAGIC, in.readInt());
            assertEquals(0, in.readInt());
        }
        assertTrue(Files.size(patch) < Files.size(latest) / 5);
        Path rebuilt = temp.resolve("rebuilt.jar");
        NinaPatch.apply(installed, patch, rebuilt, (int) Files.size(latest));
        assertEquals(-1, Files.mismatch(latest, rebuilt));
    }

    @Test
    void skipsAChangeWhenThePatchWouldBeLargerThanTheFullFile() throws IOException {
        Path empty = archive("empty.jar", null, false);
        Path directory = temp.resolve("assets");
        assertNull(NinaPatch.create(empty, empty, directory));
        try (var entries = Files.list(directory)) {
            assertEquals(0, entries.count());
        }
    }

    @Test
    void rejectsMalformedContentAndOutOfRangeCopyAndLiteralCommands() throws IOException {
        Path installed = archive("previous.jar", randomBytes(), false);
        Path patch = temp.resolve("patch.gz");
        Path rebuilt = temp.resolve("rebuilt.jar");
        for (int[] words : List.of(
                new int[]{0, 0},
                new int[]{MAGIC, 0, 0},
                new int[]{MAGIC, 0, 9, 0},
                new int[]{MAGIC, 0, -9},
                new int[]{MAGIC, 0, 8, Integer.MAX_VALUE},
                new int[]{MAGIC, 0, 8, -1},
                new int[]{MAGIC, 0, -8, 1},
                new int[]{MAGIC, 0, 8, 0, 1},
                new int[]{MAGIC, -1, 0, 8},
                new int[]{MAGIC, NinaPatch.MAX_PACKAGE_SIZE + 1, 0, 8},
                new int[]{MAGIC, 64, -1, 8},
                new int[]{MAGIC, 64, 9, 8},
                new int[]{MAGIC, 64, 0, 0},
                new int[]{MAGIC, 64, 5, 4})) {
            try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(patch)))) {
                for (int word : words) {
                    out.writeInt(word);
                }
            }
            assertThrows(IOException.class, () -> NinaPatch.apply(installed, patch, rebuilt, 8), Arrays.toString(words));
        }
    }

    private Path archive(String name, byte[] mod, boolean stored) throws IOException {
        Path file = temp.resolve(name);
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            if (mod != null) {
                var entry = new ZipEntry("mods/Nina.jar");
                if (stored) {
                    var crc = new CRC32();
                    crc.update(mod);
                    entry.setMethod(ZipEntry.STORED);
                    entry.setSize(mod.length);
                    entry.setCrc(crc.getValue());
                }
                zip.putNextEntry(entry);
                zip.write(mod);
                zip.closeEntry();
            }
        }
        return file;
    }

    private static byte[] randomBytes() {
        byte[] bytes = new byte[100_000];
        new Random(27).nextBytes(bytes);
        return bytes;
    }
}
