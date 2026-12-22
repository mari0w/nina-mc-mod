package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.JarURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Check the bundled vanilla and Nina ordinary crafting recipes, including tags and mirrors. */
final class KitchenCraftingCollisionTest {
    private final Map<String, Set<String>> tags = new HashMap<>();

    private record Craft(String id, List<List<Set<String>>> pattern, List<Set<String>> ingredients) {
        boolean shaped() { return pattern != null; }
    }

    @Test
    void kitchenCraftsDoNotOverlapOrdinaryVanillaOrNinaCrafts() throws Exception {
        var paths = new ArrayList<String>();
        paths.addAll(recipePaths("minecraft", "crafting_table"));
        paths.addAll(recipePaths("nina_mc_mod", "kitchen_oil"));
        assertTrue(paths.size() > 100, "Check actual vanilla and Nina recipe resources.");
        List<Craft> recipes = new ArrayList<>();
        for (String path : paths) {
            var value = read(path);
            if (value == null || !value.has("type")) continue;
            var type = value.get("type").getAsString();
            if ("minecraft:crafting_shapeless".equals(type)) {
                var inputs = new ArrayList<Set<String>>();
                value.getAsJsonArray("ingredients").forEach(e -> inputs.add(options(e)));
                recipes.add(new Craft(path, null, inputs));
            } else if ("minecraft:crafting_shaped".equals(type)) {
                var key = value.getAsJsonObject("key");
                List<List<Set<String>>> grid = new ArrayList<>();
                for (var row : value.getAsJsonArray("pattern")) {
                    List<Set<String>> cells = new ArrayList<>();
                    for (char c : row.getAsString().toCharArray()) {
                        cells.add(c == ' ' ? Set.of() : options(key.get(String.valueOf(c))));
                    }
                    grid.add(cells);
                }
                grid = trim(grid);
                recipes.add(new Craft(path, grid, grid.stream().flatMap(List::stream).filter(c -> !c.isEmpty()).toList()));
            }
        }
        var kitchen = recipes.stream().filter(r -> r.id().startsWith("/data/nina_mc_mod/recipe/kitchen_")).toList();
        assertTrue(kitchen.size() >= 28);
        for (Craft a : kitchen) {
            for (Craft b : recipes) {
                if (!a.id().equals(b.id())) {
                    assertFalse(overlap(a, b), "Same crafting input: " + a.id() + " / " + b.id());
                }
            }
        }
    }

    private static List<String> recipePaths(String namespace, String witness) throws Exception {
        String prefix = "/data/" + namespace + "/recipe/";
        var url = KitchenCraftingCollisionTest.class.getResource(prefix + witness + ".json");
        assertNotNull(url, prefix);
        List<String> result = new ArrayList<>();
        if ("jar".equals(url.getProtocol())) {
            var connection = (JarURLConnection) url.openConnection();
            try (var jar = new java.util.jar.JarFile(Path.of(connection.getJarFileURL().toURI()).toFile())) {
                jar.stream().filter(e -> e.getName().startsWith(prefix.substring(1)) && e.getName().endsWith(".json"))
                    .forEach(e -> result.add("/" + e.getName()));
            }
        } else {
            Path directory = Path.of(url.toURI()).getParent();
            try (var paths = Files.walk(directory)) {
                paths.filter(p -> p.toString().endsWith(".json")).forEach(p ->
                    result.add(prefix + directory.relativize(p).toString().replace('\\', '/')));
            }
        }
        return result;
    }

    private static JsonObject read(String path) throws IOException {
        try (var stream = KitchenCraftingCollisionTest.class.getResourceAsStream(path)) {
            if (stream == null) return null;
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }

    private Set<String> options(JsonElement entry) {
        if (entry == null) return Set.of();
        if (entry.isJsonArray()) {
            var result = new HashSet<String>();
            entry.getAsJsonArray().forEach(e -> result.addAll(options(e)));
            return result;
        }
        if (entry.isJsonObject()) {
            var object = entry.getAsJsonObject();
            if (object.has("item")) return options(object.get("item"));
            if (object.has("tag")) return tag(object.get("tag").getAsString());
            if (object.has("id")) return options(object.get("id"));
            return Set.of();
        }
        if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) return Set.of();
        String id = entry.getAsString();
        return id.startsWith("#") ? tag(id.substring(1)) : Set.of(id.contains(":") ? id : "minecraft:" + id);
    }

    private Set<String> tag(String id) {
        String name = id.contains(":") ? id : "minecraft:" + id;
        if (tags.containsKey(name)) return tags.get(name);
        var values = new HashSet<String>();
        tags.put(name, values);
        var parts = name.split(":", 2);
        try {
            var file = read("/data/" + parts[0] + "/tags/item/" + parts[1] + ".json");
            if (file != null && file.has("values")) {
                file.getAsJsonArray("values").forEach(e -> values.addAll(options(e)));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        if (values.isEmpty()) values.add("#" + name);
        return values;
    }

    private static List<List<Set<String>>> trim(List<List<Set<String>>> grid) {
        if (grid.isEmpty()) return grid;
        int firstRow=0, lastRow=grid.size()-1, firstCol=0, lastCol=grid.getFirst().size()-1;
        while (firstRow < lastRow && grid.get(firstRow).stream().allMatch(Set::isEmpty)) firstRow++;
        while (lastRow > firstRow && grid.get(lastRow).stream().allMatch(Set::isEmpty)) lastRow--;
        while (firstCol < lastCol && columnEmpty(grid, firstCol)) firstCol++;
        while (lastCol > firstCol && columnEmpty(grid, lastCol)) lastCol--;
        List<List<Set<String>>> result = new ArrayList<>();
        for (int row=firstRow; row<=lastRow; row++) result.add(grid.get(row).subList(firstCol,lastCol+1));
        return result;
    }

    private static boolean columnEmpty(List<List<Set<String>>> grid,int column) {
        return grid.stream().allMatch(r -> r.get(column).isEmpty());
    }

    private static boolean overlap(Craft a, Craft b) {
        if (a.ingredients().size() != b.ingredients().size()) return false;
        if (a.shaped() && b.shaped()) {
            if (a.pattern().size() != b.pattern().size() || a.pattern().getFirst().size() != b.pattern().getFirst().size()) return false;
            return aligned(a.pattern(), b.pattern(), false) || aligned(a.pattern(), b.pattern(), true);
        }
        return match(a.ingredients(), b.ingredients(), 0, new boolean[b.ingredients().size()]);
    }

    private static boolean aligned(List<List<Set<String>>> a, List<List<Set<String>>> b, boolean mirror) {
        int width=a.getFirst().size();
        for (int row=0;row<a.size();row++) for (int col=0;col<width;col++) {
            if (!compatible(a.get(row).get(col), b.get(row).get(mirror?width-1-col:col))) return false;
        }
        return true;
    }

    private static boolean compatible(Set<String> a,Set<String> b) {
        if(a.isEmpty() || b.isEmpty()) return a.isEmpty() && b.isEmpty();
        return !Collections.disjoint(a,b);
    }

    private static boolean match(List<Set<String>> a,List<Set<String>> b,int index,boolean[] used) {
        if (index == a.size()) return true;
        for (int i=0;i<b.size();i++) if (!used[i] && compatible(a.get(index),b.get(i))) {
            used[i]=true;
            if (match(a,b,index+1,used)) return true;
            used[i]=false;
        }
        return false;
    }
}
