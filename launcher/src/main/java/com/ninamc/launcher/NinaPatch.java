package com.ninamc.launcher;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipFile;

final class NinaPatch {
    static final String PREFIX = "Nina-from-";
    static final String SUFFIX = ".patch.gz";
    static final int MAX_PACKAGE_SIZE = 64 * 1024 * 1024;
    private static final int MAGIC = 0x4e504431; // NPD1
    private static final int BLOCK = 64;
    private static final long HASH_BASE = 257;
    private static final long OUTGOING_FACTOR = outgoingFactor();
    private static final String MOD_ENTRY = "mods/Nina.jar";

    private NinaPatch() {
    }

    public static void main(String[] args) throws IOException {
        Path patch = create(Path.of(args[0]), Path.of(args[1]), Path.of(args[2]));
        System.out.println(patch == null ? "The full Nina.jar is smaller. No patch was created." : patch);
    }

    static Path create(Path installed, Path replacement, Path directory) throws IOException {
        byte[] base = readPackage(installed);
        byte[] target = readPackage(replacement);
        byte[] baseMod = readMod(installed);
        byte[] targetMod = readMod(replacement);
        byte[] compressedMod = targetMod == null ? new byte[0] : deflate(targetMod);
        // Compare the actual ZIP payload. Some JDKs or ZIP writers may use a different encoding.
        int modOffset = baseMod == null ? -1 : findPayload(target, compressedMod);

        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, ".nina-patch-", ".tmp");
        Path rebuilt = Files.createTempFile(directory, ".nina-check-", ".jar");
        try {
            try (var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temporary))))) {
                out.writeInt(MAGIC);
                if (modOffset < 0) {
                    out.writeInt(0);
                    writeSection(out, base, target, 0, target.length);
                } else {
                    out.writeInt(targetMod.length);
                    out.writeInt(modOffset);
                    out.writeInt(compressedMod.length);
                    var baseIndex = index(base);
                    writeSection(out, base, baseIndex, target, 0, modOffset);
                    writeSection(out, baseMod, targetMod, 0, targetMod.length);
                    writeSection(out, base, baseIndex, target, modOffset + compressedMod.length, target.length);
                }
            }
            if (Files.size(temporary) >= target.length) {
                return null;
            }
            apply(installed, temporary, rebuilt, target.length);
            if (Files.mismatch(replacement, rebuilt) != -1) {
                throw new IOException("生成的补丁无法还原完整的 Nina.jar。");
            }
            Path patch = directory.resolve(PREFIX + NinaUpdateInstaller.sha256(installed) + SUFFIX);
            return Files.move(temporary, patch, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
            Files.deleteIfExists(rebuilt);
        }
    }

    static void apply(Path installed, Path patch, Path replacement, int targetSize) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(patch))));
             var out = new BufferedOutputStream(Files.newOutputStream(replacement))) {
            if (in.readInt() != MAGIC) {
                throw invalidPatch();
            }
            int modSize = in.readInt();
            byte[] base = readPackage(installed);
            if (modSize == 0) {
                applySection(in, out, base, targetSize);
            } else {
                int prefixSize = in.readInt();
                int compressedSize = in.readInt();
                if (modSize < 0 || modSize > MAX_PACKAGE_SIZE || prefixSize < 0 || prefixSize > targetSize
                        || compressedSize <= 0 || compressedSize > targetSize - prefixSize) {
                    throw invalidPatch();
                }
                byte[] baseMod = readMod(installed);
                if (baseMod == null) {
                    throw invalidPatch();
                }
                applySection(in, out, base, prefixSize);
                var deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
                try {
                    var compressed = new DeflaterOutputStream(out, deflater);
                    applySection(in, compressed, baseMod, modSize);
                    compressed.finish();
                } finally {
                    deflater.end();
                }
                applySection(in, out, base, targetSize - prefixSize - compressedSize);
            }
            if (in.read() != -1) {
                throw invalidPatch();
            }
        }
        if (Files.size(replacement) != targetSize) {
            throw invalidPatch();
        }
    }

    private static void applySection(DataInputStream in, OutputStream out, byte[] base, int remaining) throws IOException {
        byte[] buffer = new byte[8192];
        while (remaining > 0) {
            int command = in.readInt();
            if (command == 0 || command > remaining || command < -remaining) {
                throw invalidPatch();
            }
            if (command > 0) {
                int offset = in.readInt();
                if (offset < 0 || offset > base.length - command) {
                    throw invalidPatch();
                }
                out.write(base, offset, command);
            } else {
                for (int left = -command; left > 0;) {
                    int length = Math.min(left, buffer.length);
                    in.readFully(buffer, 0, length);
                    out.write(buffer, 0, length);
                    left -= length;
                }
            }
            remaining -= Math.abs(command);
        }
    }

    // Each section is a list of signed lengths. A positive length copies from the given offset.
    // A negative length embeds that many literal bytes. The section size determines where it ends.
    private static void writeSection(DataOutputStream out, byte[] base, byte[] target, int start, int end) throws IOException {
        writeSection(out, base, index(base), target, start, end);
    }

    private static void writeSection(DataOutputStream out, byte[] base, Map<Long, Integer> index, byte[] target, int start,
                                     int end) throws IOException {
        int literal = start;
        int position = start;
        long hash = position + BLOCK <= end ? hash(target, position) : 0;
        while (position + BLOCK <= end) {
            Integer match = index.get(hash);
            if (match != null && Arrays.equals(base, match, match + BLOCK, target, position, position + BLOCK)) {
                int first = position;
                int offset = match;
                while (first > literal && offset > 0 && target[first - 1] == base[offset - 1]) {
                    first--;
                    offset--;
                }
                int length = position + BLOCK - first;
                int limit = Math.min(base.length - offset, end - first);
                while (length < limit && base[offset + length] == target[first + length]) {
                    length++;
                }
                writeLiteral(out, target, literal, first);
                out.writeInt(length);
                out.writeInt(offset);
                position = first + length;
                literal = position;
                hash = position + BLOCK <= end ? hash(target, position) : 0;
            } else {
                if (position + BLOCK == end) {
                    break;
                }
                hash = (hash - (target[position] & 255) * OUTGOING_FACTOR) * HASH_BASE + (target[position + BLOCK] & 255);
                position++;
            }
        }
        writeLiteral(out, target, literal, end);
    }

    private static void writeLiteral(DataOutputStream out, byte[] target, int start, int end) throws IOException {
        if (end > start) {
            out.writeInt(start - end);
            out.write(target, start, end - start);
        }
    }

    private static Map<Long, Integer> index(byte[] source) {
        var blocks = new HashMap<Long, Integer>();
        for (int offset = 0; offset + BLOCK <= source.length; offset += BLOCK) {
            blocks.putIfAbsent(hash(source, offset), offset);
        }
        return blocks;
    }

    private static long hash(byte[] data, int offset) {
        long hash = 0;
        for (int i = 0; i < BLOCK; i++) {
            hash = HASH_BASE * hash + (data[offset + i] & 255);
        }
        return hash;
    }

    private static long outgoingFactor() {
        long factor = 1;
        for (int i = 1; i < BLOCK; i++) {
            factor *= HASH_BASE;
        }
        return factor;
    }

    private static int findPayload(byte[] jar, byte[] payload) {
        if (payload.length < BLOCK) {
            return -1;
        }
        int last = jar.length - payload.length;
        for (int i = 0; i <= last; i++) {
            if (jar[i] == payload[0] && Arrays.equals(jar, i, i + BLOCK, payload, 0, BLOCK)
                    && Arrays.equals(jar, i, i + payload.length, payload, 0, payload.length)) {
                return i;
            }
        }
        return -1;
    }

    private static byte[] deflate(byte[] data) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try (var compressed = new DeflaterOutputStream(bytes, deflater)) {
            compressed.write(data);
        } finally {
            deflater.end();
        }
        return bytes.toByteArray();
    }

    private static byte[] readMod(Path jar) throws IOException {
        try (var zip = new ZipFile(jar.toFile())) {
            var entry = zip.getEntry(MOD_ENTRY);
            if (entry != null && entry.getSize() > 0 && entry.getSize() <= MAX_PACKAGE_SIZE) {
                try (var in = zip.getInputStream(entry)) {
                    byte[] data = in.readNBytes((int) entry.getSize() + 1);
                    if (data.length == entry.getSize()) {
                        return data;
                    }
                }
            }
            return null;
        }
    }

    private static byte[] readPackage(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) {
            byte[] data = in.readNBytes(MAX_PACKAGE_SIZE + 1);
            if (data.length == 0 || data.length > MAX_PACKAGE_SIZE) {
                throw new IOException("Nina.jar 的大小超出更新包范围。");
            }
            return data;
        }
    }

    private static IOException invalidPatch() {
        return new IOException("Nina 增量补丁格式无效。");
    }
}
