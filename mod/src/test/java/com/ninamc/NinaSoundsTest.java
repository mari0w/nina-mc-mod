package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

final class NinaSoundsTest {
    private static final String ASSETS = "/assets/nina_mc_mod/";

    @Test
    void allXiaobaiSoundsUseLocalMonoClipsWithBothSubtitles() throws IOException {
        assertSounds("xiaobai", Set.of("xiaobai.greet", "xiaobai.pet", "xiaobai.guard", "xiaobai.bite", "xiaobai.hurt",
            "xiaobai.settle", "xiaobai.breath", "xiaobai.wake", "xiaobai.sniff"));
    }

    @Test
    void waystoneChargeAndArrivalUseLocalMonoClipsWithBothSubtitles() throws IOException {
        assertSounds("waystone", Set.of("waystone.charge", "waystone.arrive"));
    }

    @Test
    void hospitalSoundsUseLocalMonoClipsWithBothSubtitles() throws IOException {
        assertSounds("hospital", Set.of("hospital.celebration", "hospital.heartbeat"));
    }

    private void assertSounds(String group, Set<String> expected) throws IOException {
        var sounds = json("sounds.json");
        var keys = sounds.keySet().stream().filter(key -> key.startsWith(group + ".")).collect(Collectors.toSet());
        assertEquals(expected, keys);
        var chinese = json("lang/zh_cn.json");
        var english = json("lang/en_us.json");
        for (String key : keys) {
            var definition = sounds.getAsJsonObject(key);
            String subtitle = definition.get("subtitle").getAsString();
            assertTrue(chinese.has(subtitle), subtitle);
            assertTrue(english.has(subtitle), subtitle);
            var clips = definition.getAsJsonArray("sounds");
            assertTrue(!clips.isEmpty(), key);
            for (var clip : clips) {
                String id = clip.getAsString();
                assertTrue(id.startsWith("nina_mc_mod:" + group + "/"), id);
                assertMonoOgg(id.substring("nina_mc_mod:".length()));
            }
        }
    }

    private void assertMonoOgg(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream(ASSETS + "sounds/" + path + ".ogg")) {
            assertNotNull(stream, path);
            byte[] header = stream.readNBytes(310);
            assertTrue(header.length >= 64, path);
            assertEquals("OggS", new String(header, 0, 4, StandardCharsets.US_ASCII), path);
            int packet = 27 + Byte.toUnsignedInt(header[26]);
            assertEquals("vorbis", new String(header, packet + 1, 6, StandardCharsets.US_ASCII), path);
            assertEquals(1, header[packet + 11], path);
        }
    }

    private JsonObject json(String path) throws IOException {
        var stream = getClass().getResourceAsStream(ASSETS + path);
        assertNotNull(stream, path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
