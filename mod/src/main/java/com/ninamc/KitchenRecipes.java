package com.ninamc;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class KitchenRecipes {
    enum Kind {
        PAN("frying_pan"), WOK("wok"), STEAMER("steamer"), SOUP("soup_pot");

        final String key;

        Kind(String key) {
            this.key = key;
        }
    }

    enum Serving { PLATE, BOWL }

    record Recipe(String key, Kind kind, Serving serving, int seconds, int nutrition,
                  Map<String, Integer> ingredients) {
        boolean accepts(Map<String, Integer> input) {
            return input.entrySet().stream().allMatch(entry -> entry.getValue() > 0
                && entry.getValue() <= ingredients.getOrDefault(entry.getKey(), 0));
        }

        boolean matches(Map<String, Integer> input) {
            return ingredients.equals(input);
        }
    }

    static final List<Recipe> ALL = List.of(
        recipe("tomato_eggs", Kind.WOK, Serving.PLATE, 7, 7, "tomato_pieces", 1, "egg", 2, "oil", 1, "salt", 1),
        recipe("pepper_pork", Kind.WOK, Serving.PLATE, 8, 8, "pepper_strips", 1, "pork_slices", 1, "soy_sauce", 1, "oil", 1, "salt", 1),
        recipe("braised_pork", Kind.WOK, Serving.PLATE, 14, 10, "pork_slices", 2, "soy_sauce", 1, "sugar", 1, "cooking_wine", 1, "ginger", 1, "water_bucket", 1),
        recipe("garlic_cabbage", Kind.WOK, Serving.PLATE, 6, 6, "napa_cabbage", 1, "garlic", 1, "oil", 1, "salt", 1),
        recipe("vinegar_potato", Kind.WOK, Serving.PLATE, 7, 6, "potato_strips", 1, "pepper_strips", 1, "vinegar", 1, "oil", 1, "salt", 1),
        recipe("egg_fried_rice", Kind.WOK, Serving.PLATE, 8, 9, "steamed_rice", 1, "egg", 1, "carrot", 1, "scallion", 1, "oil", 1, "salt", 1),
        recipe("mapo_tofu", Kind.WOK, Serving.PLATE, 8, 8, "tofu", 1, "pork_slices", 1, "bean_paste", 1, "oil", 1, "salt", 1, "starch", 1),
        recipe("fried_egg", Kind.PAN, Serving.PLATE, 5, 4, "egg", 1, "oil", 1, "salt", 1),
        recipe("pan_salmon", Kind.PAN, Serving.PLATE, 7, 8, "salmon", 1, "oil", 1, "salt", 1),
        recipe("pan_steak", Kind.PAN, Serving.PLATE, 8, 9, "beef", 1, "oil", 1, "salt", 1),
        recipe("garlic_chicken", Kind.PAN, Serving.PLATE, 8, 8, "chicken", 1, "garlic", 1, "oil", 1, "salt", 1),
        recipe("scallion_pancake", Kind.PAN, Serving.PLATE, 7, 7, "flour", 1, "scallion", 1, "oil", 1, "salt", 1),
        recipe("steamed_egg", Kind.STEAMER, Serving.BOWL, 9, 7, "egg", 2, "water_bucket", 1, "salt", 1, "scallion", 1),
        recipe("steamed_fish", Kind.STEAMER, Serving.PLATE, 10, 9, "cod", 1, "ginger", 1, "scallion", 1, "soy_sauce", 1, "cooking_wine", 1, "water_bucket", 1),
        recipe("steamed_rice", Kind.STEAMER, Serving.BOWL, 9, 5, "rice", 2, "water_bucket", 1),
        recipe("steamed_buns", Kind.STEAMER, Serving.PLATE, 9, 6, "flour", 2, "water_bucket", 1),
        recipe("radish_pork_soup", Kind.SOUP, Serving.BOWL, 13, 9, "white_radish", 1, "pork_slices", 1, "ginger", 1, "salt", 1, "water_bucket", 1),
        recipe("tomato_egg_soup", Kind.SOUP, Serving.BOWL, 9, 7, "tomato_pieces", 1, "egg", 1, "water_bucket", 1, "salt", 1, "scallion", 1),
        recipe("chicken_mushroom_soup", Kind.SOUP, Serving.BOWL, 13, 10, "chicken", 1, "brown_mushroom", 1, "ginger", 1, "water_bucket", 1, "salt", 1),
        recipe("cabbage_tofu_soup", Kind.SOUP, Serving.BOWL, 11, 7, "napa_cabbage", 1, "tofu", 1, "salt", 1, "water_bucket", 1),
        recipe("rice_porridge", Kind.SOUP, Serving.BOWL, 10, 5, "rice", 1, "water_bucket", 1, "salt", 1)
    );

    private KitchenRecipes() {
    }

    private static Recipe recipe(String key, Kind kind, Serving serving, int seconds, int nutrition,
                                 Object... pairs) {
        Map<String, Integer> ingredients = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            ingredients.put((String) pairs[i], (Integer) pairs[i + 1]);
        }
        return new Recipe(key, kind, serving, seconds, nutrition, Collections.unmodifiableMap(ingredients));
    }

    static List<Recipe> forKind(Kind kind) {
        return ALL.stream().filter(recipe -> recipe.kind() == kind).toList();
    }

    static List<Recipe> possible(Kind kind, Map<String, Integer> input) {
        return forKind(kind).stream().filter(recipe -> recipe.accepts(input)).toList();
    }

    static Recipe exact(Kind kind, Map<String, Integer> input) {
        return forKind(kind).stream().filter(recipe -> recipe.matches(input)).findFirst().orElse(null);
    }

    static Recipe find(String key) {
        return ALL.stream().filter(recipe -> recipe.key().equals(key)).findFirst().orElse(null);
    }
}
