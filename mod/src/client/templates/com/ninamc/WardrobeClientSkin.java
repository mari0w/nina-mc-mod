package com.ninamc;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import ${wardrobeSkinPackage}.PlayerSkin;

public final class WardrobeClientSkin {
    private static final Map<UUID, String> WORN = new HashMap<>();

    private WardrobeClientSkin() {
    }

    static void receive(Wardrobe.Worn payload) {
        if (Wardrobe.ORIGINAL.equals(payload.skin())) {
            WORN.remove(payload.player());
        } else if (Wardrobe.SKINS.contains(payload.skin())) {
            WORN.put(payload.player(), payload.skin());
        }
    }

    static void clear() {
        WORN.clear();
    }

    public static PlayerSkin resolve(UUID player, PlayerSkin original) {
        return option(WORN.getOrDefault(player, Wardrobe.ORIGINAL), original);
    }

    static PlayerSkin option(String id, PlayerSkin original) {
        if (Wardrobe.ORIGINAL.equals(id)) {
            return original;
        }
        var texture = Platform.id("entity/wardrobe/" + id);
        return ${wardrobeCreateSkin};
    }
}
