package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

final class PrismheartOreResourcesTest {
    private static final String WORLDGEN = "/worldgen/";
    private static final String VANILLA = "/data/minecraft";
    private static final String NINA = "/data/nina_mc_mod";
    private static final String ORE = "nina_mc_mod:prismheart_ore";

    @Test
    void placesVeinsWithTheSameFrequencyAndHeightAsIron() throws IOException {
        for (String suffix : List.of("upper", "middle", "small")) {
            String directory = WORLDGEN + "placed_feature/";
            JsonObject iron = json(VANILLA + directory + "ore_iron_" + suffix + ".json");
            JsonObject prismheart = json(NINA + directory + "ore_prismheart_" + suffix + ".json");
            assertEquals(iron.get("placement"), prismheart.get("placement"), suffix);
            assertEquals("nina_mc_mod:ore_prismheart" + ("small".equals(suffix) ? "_small" : ""),
                prismheart.get("feature").getAsString());
        }
    }

    @Test
    void usesIronVeinSizesAndReplacementRulesForTheCurrentGameVersion() throws IOException {
        boolean modern = getClass().getResource(VANILLA + WORLDGEN + "feature/ore_iron.json") != null;
        String directory = WORLDGEN + (modern ? "feature/" : "configured_feature/");
        for (String suffix : List.of("", "_small")) {
            JsonObject expected = json(VANILLA + directory + "ore_iron" + suffix + ".json");
            JsonObject config = modern ? expected : expected.getAsJsonObject("config");
            for (var entry : config.getAsJsonArray("targets")) {
                JsonObject target = entry.getAsJsonObject();
                if (modern) {
                    target.addProperty("state", ORE);
                } else {
                    target.getAsJsonObject("state").addProperty("Name", ORE);
                }
            }
            assertEquals(expected, json(NINA + directory + "ore_prismheart" + suffix + ".json"));
        }
    }

    @Test
    void blockAndInventoryModelsUseTheSameTexture() throws IOException {
        String assets = "/assets/nina_mc_mod/";
        String model = "nina_mc_mod:block/prismheart_ore";
        assertEquals(model, json(assets + "blockstates/prismheart_ore.json").getAsJsonObject("variants")
            .getAsJsonObject("").get("model").getAsString());
        assertEquals(model, json(assets + "items/prismheart_ore.json").getAsJsonObject("model")
            .get("model").getAsString());
        assertEquals(model, json(assets + "models/block/prismheart_ore.json").getAsJsonObject("textures")
            .get("all").getAsString());
        try (var input = getClass().getResourceAsStream(assets + "textures/block/prismheart_ore.png")) {
            assertNotNull(input);
            var texture = ImageIO.read(input);
            assertEquals(32, texture.getWidth());
            assertEquals(32, texture.getHeight());
        }
    }

    @Test
    void dropsOnlyTheDecorativeBlockAndDoesNotJoinChainMining() throws IOException {
        var pools = json(NINA + "/loot_table/blocks/prismheart_ore.json").getAsJsonArray("pools");
        assertEquals(1, pools.size());
        var pool = pools.get(0).getAsJsonObject();
        assertEquals(1, pool.get("rolls").getAsInt());
        var entries = pool.getAsJsonArray("entries");
        assertEquals(1, entries.size());
        var item = entries.get(0).getAsJsonObject();
        assertEquals("minecraft:item", item.get("type").getAsString());
        assertEquals(ORE, item.get("name").getAsString());
        var chainOres = json(NINA + "/tags/block/chain_ores.json").getAsJsonArray("values");
        assertFalse(chainOres.asList().stream().anyMatch(value -> ORE.equals(value.getAsString())));
    }

    @Test
    void usesTheCurrentGameVersionsExplosionDropCondition() throws IOException {
        var vanilla = json(VANILLA + "/loot_table/blocks/cobblestone.json").getAsJsonArray("pools").get(0)
            .getAsJsonObject();
        var decorative = json(NINA + "/loot_table/blocks/prismheart_ore.json").getAsJsonArray("pools").get(0)
            .getAsJsonObject();
        String condition = vanilla.has("condition") ? "condition" : "conditions";
        assertEquals(vanilla.get(condition), decorative.get(condition));
    }

    private JsonObject json(String path) throws IOException {
        var input = getClass().getResourceAsStream(path);
        assertNotNull(input, path);
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
