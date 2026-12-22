package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

final class KitchenRecipesTest {
    private static final String ASSETS = "/assets/nina_mc_mod/";
    private static final String DATA = "/data/nina_mc_mod/";

    @Test
    void everyRecipeHasADistinctExactInputAndAcceptsIngredientsInAnyOrder() {
        assertEquals(21, KitchenRecipes.ALL.size());
        var names = new HashSet<String>();
        for (var recipe : KitchenRecipes.ALL) {
            assertTrue(names.add(recipe.key()));
            assertTrue(recipe.ingredients().values().stream().mapToInt(Integer::intValue).sum() <= CookingBatch.SIZE);
            var partial = new LinkedHashMap<String, Integer>();
            for (String key : recipe.ingredients().keySet().stream().toList().reversed()) {
                for (int count = 1; count <= recipe.ingredients().get(key); count++) {
                    partial.put(key, count);
                    assertTrue(KitchenRecipes.possible(recipe.kind(), partial).contains(recipe));
                }
            }
            assertEquals(recipe, KitchenRecipes.exact(recipe.kind(), partial));
            for (var other : KitchenRecipes.forKind(recipe.kind())) {
                if (other != recipe) {
                    assertFalse(other.accepts(partial), "Ambiguous recipe: " + recipe.key() + " / " + other.key());
                }
            }
            for (var kind : KitchenRecipes.Kind.values()) {
                if (kind != recipe.kind()) {
                    assertNull(KitchenRecipes.exact(kind, partial), recipe.key());
                }
            }
        }
    }

    @Test
    void tomatoEggsRequireBothEggsAndSeasoningsAndRejectAnExtraItem() {
        var recipe = KitchenRecipes.find("tomato_eggs");
        var partial = new LinkedHashMap<>(recipe.ingredients());
        partial.put("egg", 1);
        assertNull(KitchenRecipes.exact(KitchenRecipes.Kind.WOK, partial));
        assertTrue(KitchenRecipes.possible(KitchenRecipes.Kind.WOK, partial).contains(recipe));
        partial.put("egg", 2);
        assertEquals(recipe, KitchenRecipes.exact(KitchenRecipes.Kind.WOK, partial));
        partial.put("egg", 3);
        assertFalse(KitchenRecipes.possible(KitchenRecipes.Kind.WOK, partial).contains(recipe));
        partial.put("egg", 2);
        partial.put("beef", 1);
        assertTrue(KitchenRecipes.possible(KitchenRecipes.Kind.WOK, partial).isEmpty());
        assertNull(KitchenRecipes.exact(KitchenRecipes.Kind.PAN, recipe.ingredients()));
    }

    @Test
    void catalogueAgreesWithRuntimeAndEveryNewItemHasAnIcon() throws IOException {
        var catalogue = json(DATA + "kitchen/catalog.json");
        var en = json(ASSETS + "lang/en_us.json");
        var zh = json(ASSETS + "lang/zh_cn.json");
        for (String group : new String[]{"crops", "items", "dishes"}) {
            for (var value : catalogue.getAsJsonArray(group)) {
                var entry = value.getAsJsonObject();
                String key = entry.get("key").getAsString();
                assertTrue(en.has("item.nina_mc_mod.kitchen_" + key), key);
                assertTrue(zh.has("item.nina_mc_mod.kitchen_" + key), key);
                verifyIcon(key);
                if (group.equals("crops")) {
                    verifyIcon(key + "_seeds");
                    assertNotNull(getClass().getResource(DATA + "recipe/kitchen_" + key + "_seeds.json"));
                    assertNotNull(getClass().getResource(DATA + "loot_table/blocks/kitchen_" + key + "_crop.json"));
                    assertEquals(4, json(ASSETS + "blockstates/kitchen_" + key + "_crop.json")
                        .getAsJsonObject("variants").size());
                }
                if (group.equals("dishes")) {
                    var recipe = KitchenRecipes.find(key);
                    assertNotNull(recipe, key);
                    assertEquals(recipe.kind().name(), entry.get("vessel").getAsString());
                    assertEquals(recipe.serving().name(), entry.get("serving").getAsString());
                    assertEquals(recipe.seconds(), entry.get("seconds").getAsInt());
                    assertEquals(recipe.nutrition(), entry.get("nutrition").getAsInt());
                    Map<String, Integer> ingredients = new LinkedHashMap<>();
                    entry.getAsJsonObject("ingredients").entrySet().forEach(e -> ingredients.put(e.getKey(), e.getValue().getAsInt()));
                    assertEquals(recipe.ingredients(), ingredients);
                }
            }
        }
    }

    @Test
    void cookwareHasAllOrientationsAndStagesAndCraftingResources() throws IOException {
        for (var kind : KitchenRecipes.Kind.values()) {
            var variants = json(ASSETS + "blockstates/kitchen_" + kind.key + ".json").getAsJsonObject("variants");
            assertEquals(16, variants.size());
            for (int stage = 0; stage <= 3; stage++) {
                var model = json(ASSETS + "models/block/kitchen/" + kind.key + "_" + stage + ".json");
                assertTrue(model.getAsJsonArray("elements").size() > 8);
                for (var part : model.getAsJsonArray("elements")) {
                    var element = part.getAsJsonObject();
                    var from = element.getAsJsonArray("from");
                    var to = element.getAsJsonArray("to");
                    for (int axis = 0; axis < 3; axis++) {
                        assertTrue(from.get(axis).getAsDouble() >= 0);
                        assertTrue(to.get(axis).getAsDouble() <= 16);
                        assertTrue(from.get(axis).getAsDouble() < to.get(axis).getAsDouble());
                    }
                    for (var face : element.getAsJsonObject("faces").entrySet()) {
                        String key = face.getValue().getAsJsonObject().get("texture").getAsString().substring(1);
                        String texture = model.getAsJsonObject("textures").get(key).getAsString().replace("nina_mc_mod:", "");
                        assertNotNull(getClass().getResource(ASSETS + "textures/" + texture + ".png"), texture);
                    }
                }
            }
            assertNotNull(getClass().getResource(DATA + "recipe/kitchen_" + kind.key + ".json"));
            assertNotNull(getClass().getResource(ASSETS + "items/kitchen_" + kind.key + ".json"));
        }
    }

    private void verifyIcon(String key) throws IOException {
        assertNotNull(getClass().getResource(ASSETS + "items/kitchen_" + key + ".json"), key);
        try (var stream = getClass().getResourceAsStream(ASSETS + "textures/item/kitchen_" + key + ".png")) {
            assertNotNull(stream, key);
            var icon = ImageIO.read(stream);
            assertEquals(32, icon.getWidth());
            assertEquals(32, icon.getHeight());
        }
    }

    private JsonObject json(String path) throws IOException {
        var stream = getClass().getResourceAsStream(path);
        assertNotNull(stream, path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
