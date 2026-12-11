package com.ninamc;

import java.util.List;

record WardrobeLook(int body, int face, int hair, int hairColor, int skinTone, int outfit) {
    static final List<String> OUTFITS = List.of("rainbow_crown", "midnight_black", "pink_blossom", "olive");
    static final WardrobeLook DEFAULT = new WardrobeLook(0, 0, 0, 1, 1, 0);
    private static final String PREFIX = "look_";

    static WardrobeLook decode(String id) {
        if (id.startsWith(PREFIX)) {
            if (id.length() != PREFIX.length() + Field.ALL.size()) {
                return null;
            }
            WardrobeLook look = DEFAULT;
            for (Field field : Field.ALL) {
                int value = id.charAt(PREFIX.length() + field.ordinal()) - '0';
                if (value < 0 || value >= field.size()) {
                    return null;
                }
                look = look.with(field, value);
            }
            return look;
        }
        boolean female = id.endsWith("_female");
        String outfit = female ? id.substring(0, id.length() - "_female".length()) : id;
        int index = OUTFITS.indexOf(outfit);
        return index < 0 ? null : new WardrobeLook(female ? 1 : 0, 0, female ? 2 : 0, 1, 1, index);
    }

    static boolean isCustom(String id) {
        return id.startsWith(PREFIX);
    }

    String id() {
        return new StringBuilder(PREFIX).append(body).append(face).append(hair).append(hairColor)
            .append(skinTone).append(outfit).toString();
    }

    String outfitId() {
        return OUTFITS.get(outfit);
    }

    int get(Field field) {
        return switch (field) {
            case BODY -> body;
            case FACE -> face;
            case HAIR -> hair;
            case HAIR_COLOR -> hairColor;
            case SKIN_TONE -> skinTone;
            case OUTFIT -> outfit;
        };
    }

    WardrobeLook with(Field field, int index) {
        return switch (field) {
            case BODY -> new WardrobeLook(index, face, hair, hairColor, skinTone, outfit);
            case FACE -> new WardrobeLook(body, index, hair, hairColor, skinTone, outfit);
            case HAIR -> new WardrobeLook(body, face, index, hairColor, skinTone, outfit);
            case HAIR_COLOR -> new WardrobeLook(body, face, hair, index, skinTone, outfit);
            case SKIN_TONE -> new WardrobeLook(body, face, hair, hairColor, index, outfit);
            case OUTFIT -> new WardrobeLook(body, face, hair, hairColor, skinTone, index);
        };
    }

    enum Baby {
        CURL("baby", "curl"),
        BLOND("baby_blond", "blond"),
        TUFTS("baby_tufts", "tufts"),
        SIDE_PART("baby_side_part", "side_part"),
        TWIN_BRAIDS("baby_twin_braids", "twin_braids"),
        RAINBOW_CROWN("baby_rainbow_crown", "rainbow_crown");

        static final List<Baby> ALL = List.of(values());

        private final String id;
        private final String name;

        Baby(String id, String name) {
            this.id = id;
            this.name = name;
        }

        static Baby find(String id) {
            for (Baby baby : ALL) {
                if (baby.id.equals(id)) {
                    return baby;
                }
            }
            return null;
        }

        String id() {
            return id;
        }

        String label() {
            return "nina_mc_mod.wardrobe.baby." + name;
        }
    }

    enum Field {
        BODY("body", List.of("male", "female")),
        FACE("face", List.of("gentle", "bright", "freckles", "bold")),
        HAIR("hair", List.of("short", "bob", "long", "twintails", "bun", "ponytail", "curls", "braid")),
        HAIR_COLOR("hair_color", List.of("black", "brown", "blonde", "rose")),
        SKIN_TONE("skin_tone", List.of("fair", "warm", "tan", "deep")),
        OUTFIT("outfit", OUTFITS);

        static final List<Field> ALL = List.of(values());

        private final String key;
        private final List<String> options;

        Field(String key, List<String> options) {
            this.key = key;
            this.options = options;
        }

        int size() {
            return options.size();
        }

        String label() {
            return "nina_mc_mod.wardrobe.field." + key;
        }

        String optionLabel(int index) {
            return "nina_mc_mod.wardrobe." + key + "." + options.get(index);
        }
    }
}
