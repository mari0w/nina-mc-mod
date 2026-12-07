package com.ninamc;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

final class TelevisionVideoFile {
    private static final String MEDIA = "https://raw.githubusercontent.com/mari0w/nina-mc-mod/main/media/television/v1/";
    private static final int MAX_BYTES = 1024 * 1024;
    private static final int SIGNATURE = 0x4e545631;

    private final byte[] content;
    private final int[] offsets = new int[TelevisionChannel.FRAMES];
    private final int[] sizes = new int[TelevisionChannel.FRAMES];

    private TelevisionVideoFile(byte[] content) throws IOException {
        this.content = content;
        var input = ByteBuffer.wrap(content);
        if (input.remaining() < 12 || input.getInt() != SIGNATURE || input.getShort() != TelevisionChannel.WIDTH
            || input.getShort() != TelevisionChannel.HEIGHT || input.getShort() != TelevisionChannel.FPS
            || input.getShort() != TelevisionChannel.FRAMES) {
            throw new IOException("Invalid Nina television clip header");
        }
        for (int i = 0; i < offsets.length; i++) {
            if (input.remaining() < Short.BYTES) {
                throw new IOException("Truncated Nina television clip");
            }
            int size = Short.toUnsignedInt(input.getShort());
            if (size == 0 || size > input.remaining()) {
                throw new IOException("Invalid Nina television frame size");
            }
            offsets[i] = input.position();
            sizes[i] = size;
            input.position(input.position() + size);
        }
        if (input.hasRemaining()) {
            throw new IOException("Unexpected trailing data in Nina television clip");
        }
    }

    static TelevisionVideoFile load(Path directory, TelevisionChannel channel) throws IOException {
        var file = directory.resolve(channel.id + ".ntv");
        byte[] bytes = null;
        try (var cached = Files.newInputStream(file)) {
            var saved = cached.readNBytes(MAX_BYTES + 1);
            if (matches(saved, channel)) {
                bytes = saved;
            }
        } catch (IOException unavailable) {
            // The clip can still play if the local cache is unavailable.
        }
        if (bytes == null) {
            bytes = download(channel);
            save(directory, file, bytes);
        }
        return new TelevisionVideoFile(bytes);
    }

    private static boolean matches(byte[] bytes, TelevisionChannel channel) {
        if (bytes.length > MAX_BYTES) {
            return false;
        }
        try {
            return channel.sha256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static byte[] download(TelevisionChannel channel) throws IOException {
        var connection = (HttpURLConnection) URI.create(MEDIA + channel.id + ".ntv").toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5_000);
        connection.setReadTimeout(5_000);
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK || connection.getContentLengthLong() > MAX_BYTES) {
                throw new IOException("Nina television clip is unavailable");
            }
            try (var stream = connection.getInputStream()) {
                var bytes = stream.readNBytes(MAX_BYTES + 1);
                if (!matches(bytes, channel)) {
                    throw new IOException("Nina television clip failed verification");
                }
                return bytes;
            }
        } finally {
            connection.disconnect();
        }
    }

    private static void save(Path directory, Path file, byte[] bytes) {
        try {
            Files.createDirectories(directory);
            var temporary = Files.createTempFile(directory, "clip-", ".tmp");
            try {
                Files.write(temporary, bytes);
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException unavailable) {
            // Playback only needs the verified bytes already in memory.
        }
    }

    int[] decode(int frame) throws IOException {
        var reader = ImageIO.getImageReadersByFormatName("JPEG").next();
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content, offsets[frame], sizes[frame]))) {
            reader.setInput(input, true, true);
            if (reader.getWidth(0) != TelevisionChannel.WIDTH || reader.getHeight(0) != TelevisionChannel.HEIGHT) {
                throw new IOException("Invalid Nina television frame");
            }
            var image = reader.read(0);
            return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        } finally {
            reader.dispose();
        }
    }
}
