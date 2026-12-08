package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class FurnitureModelFacesTest {
    private static final String SHELF_LIGHT = "shop/street_showcase_light/shelf";
    private static final String SURGICAL_LAMP = "furniture/ceiling_lamp/hospital_surgical/part_0";

    @Test
    void removesOverlappingFacesFromFurniturePlacedInDanny() throws IOException {
        for (String path : List.of(SHELF_LIGHT, SHELF_LIGHT + "_off",
            "shop/street_shop_pendant/brass", "shop/street_showcase/straight",
            "shop/street_layered_shelf/drawers", "shop/street_market_interior/modular_cooler",
            "kitchen_cabinet_single", "furniture/refrigerator/glass_single_lower",
            "furniture/refrigerator/glass_single_upper", SURGICAL_LAMP, SURGICAL_LAMP + "_lit")) {
            JsonArray elements = elements(path);
            assertFalse(elements.isEmpty(), path);
            assertDisjoint(elements, "west", 0, false, path);
            assertDisjoint(elements, "east", 0, true, path);
            assertDisjoint(elements, "down", 1, false, path);
            assertDisjoint(elements, "up", 1, true, path);
            assertDisjoint(elements, "north", 2, false, path);
            assertDisjoint(elements, "south", 2, true, path);
        }
    }

    @Test
    void retainsLampEmissionOnlyWhenLit() throws IOException {
        assertTrue(hasEmissiveFace(elements(SHELF_LIGHT)));
        assertFalse(hasEmissiveFace(elements(SHELF_LIGHT + "_off")));
        assertTrue(hasEmissiveFace(elements(SURGICAL_LAMP + "_lit")));
        assertFalse(hasEmissiveFace(elements(SURGICAL_LAMP)));
    }

    private static boolean hasEmissiveFace(JsonArray elements) {
        return elements.asList().stream().map(element -> element.getAsJsonObject())
            .anyMatch(element -> element.has("light_emission") && !element.getAsJsonObject("faces").isEmpty());
    }

    private static void assertDisjoint(JsonArray elements, String direction, int axis, boolean high, String path) {
        int u = (axis + 1) % 3;
        int v = (axis + 2) % 3;
        var faces = new ArrayList<Face>();
        for (var entry : elements) {
            JsonObject element = entry.getAsJsonObject();
            if (element.has("rotation") || !element.getAsJsonObject("faces").has(direction)) {
                continue;
            }
            var from = element.getAsJsonArray("from");
            var to = element.getAsJsonArray("to");
            var face = new Face((high ? to : from).get(axis).getAsFloat(), from.get(u).getAsFloat(),
                from.get(v).getAsFloat(), to.get(u).getAsFloat(), to.get(v).getAsFloat());
            for (var other : faces) {
                assertFalse(face.overlaps(other), path + " " + direction + " " + face + " " + other);
            }
            faces.add(face);
        }
    }

    private static JsonArray elements(String path) throws IOException {
        try (var input = FurnitureModelFacesTest.class.getResourceAsStream(
            "/assets/nina_mc_mod/models/block/" + path + ".json")) {
            assertNotNull(input, path);
            try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("elements");
            }
        }
    }

    private record Face(float plane, float left, float bottom, float right, float top) {
        private boolean overlaps(Face other) {
            return plane == other.plane
                && Math.max(left, other.left) < Math.min(right, other.right)
                && Math.max(bottom, other.bottom) < Math.min(top, other.top);
        }
    }
}
