package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

final class XiaobaiBedResourcesTest {
    @Test
    void craftsOneDogBedWithFivePlanksAndOneWool() throws IOException {
        var recipe = json("/data/nina_mc_mod/recipe/xiaobai_bed.json");
        assertEquals(List.of("PWP", "PPP"),
            recipe.getAsJsonArray("pattern").asList().stream().map(value -> value.getAsString()).toList());
        var ingredients = recipe.getAsJsonObject("key");
        assertEquals("#minecraft:planks", ingredients.get("P").getAsString());
        assertEquals("#minecraft:wool", ingredients.get("W").getAsString());
        assertEquals("nina_mc_mod:xiaobai_bed", recipe.getAsJsonObject("result").get("id").getAsString());
    }

    @Test
    void allFourOrientationsAndTheItemUseTheSameLowSingleBlockModel() throws IOException {
        String assets = "/assets/nina_mc_mod/";
        String model = "nina_mc_mod:block/xiaobai_bed";
        var variants = json(assets + "blockstates/xiaobai_bed.json").getAsJsonObject("variants");
        assertEquals(4, variants.size());
        for (String face : List.of("north", "east", "south", "west")) {
            assertEquals(model, variants.getAsJsonObject("facing=" + face).get("model").getAsString());
        }
        assertEquals(model, json(assets + "items/xiaobai_bed.json").getAsJsonObject("model").get("model").getAsString());
        var elements = json(assets + "models/block/xiaobai_bed.json").getAsJsonArray("elements");
        for (var element : elements) {
            var cube = element.getAsJsonObject();
            for (int axis = 0; axis < 3; axis++) {
                float min = cube.getAsJsonArray("from").get(axis).getAsFloat();
                float max = cube.getAsJsonArray("to").get(axis).getAsFloat();
                assertTrue(min >= 0 && min < max && max <= 16);
            }
        }
        var loot = json("/data/nina_mc_mod/loot_table/blocks/xiaobai_bed.json").getAsJsonArray("pools")
            .get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject();
        assertEquals("nina_mc_mod:xiaobai_bed", loot.get("name").getAsString());
    }

    private JsonObject json(String path) throws IOException {
        var input = getClass().getResourceAsStream(path);
        assertNotNull(input, path);
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
