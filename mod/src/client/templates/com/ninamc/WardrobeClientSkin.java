package com.ninamc;

import com.ninamc.core.FacialExpression;
import com.ninamc.core.FacialExpression.Gaze;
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
        } else if (Wardrobe.canWear(payload.skin())) {
            WORN.put(payload.player(), payload.skin());
        }
    }

    static void clear() {
        WORN.clear();
        WardrobeSkinTextures.clear();
    }

    public static PlayerSkin resolve(UUID player, PlayerSkin original) {
        return option(WORN.getOrDefault(player, Wardrobe.ORIGINAL), original);
    }

    static PlayerSkin option(String id, PlayerSkin original) {
        if (Wardrobe.ORIGINAL.equals(id)) {
            return original;
        }
        var texture = Platform.id("entity/wardrobe/" + id);
        if (WardrobeLook.isCustom(id) && !WardrobeSkinTextures.prepare(id, Platform.id("textures/" + texture.getPath() + ".png"))) {
            return original;
        }
        return ${wardrobeCreateSkin};
    }

    public static PlayerSkin express(PlayerSkin original, FacialExpression expression, Gaze gaze) {
        String id = wardrobeId(original);
        if (Wardrobe.ORIGINAL.equals(id)) {
            return original;
        }
        String variant = id + "__face_" + expression.ordinal() + "_" + gaze.ordinal();
        var texture = Platform.id("entity/wardrobe/" + variant);
        if (!WardrobeSkinTextures.prepare(id, variant, Platform.id("textures/" + texture.getPath() + ".png"), expression, gaze)) {
            return original;
        }
        return ${wardrobeCreateSkin};
    }

    public static boolean isBaby(PlayerSkin skin) {
        return WardrobeLook.Baby.find(wardrobeId(skin)) != null;
    }

    static String wardrobeId(PlayerSkin skin) {
        var texture = ${wardrobeSkinTexture};
        String path = texture.getPath();
        String directory = "textures/entity/wardrobe/";
        if (texture.getNamespace().equals(NinaMod.MOD_ID) && path.startsWith(directory) && path.endsWith(".png")) {
            String id = path.substring(directory.length(), path.length() - 4);
            int variant = id.indexOf("__face_");
            return variant == -1 ? id : id.substring(0, variant);
        }
        return Wardrobe.ORIGINAL;
    }
}
