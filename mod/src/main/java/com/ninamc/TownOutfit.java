package com.ninamc;

import java.util.List;

enum TownOutfit {
    TEA_APRON("tea_apron"),
    CAFE_APRON("cafe_apron"),
    TOY_CLERK("toy_clerk"),
    RECEPTION_UNIFORM("reception_uniform"),
    NURSE_SCRUBS("nurse_scrubs"),
    STREET_COAT("street_coat"),
    STREET_CARDIGAN("street_cardigan"),
    STREET_PUFFER("street_puffer"),
    STREET_PULLOVER("street_pullover"),
    VISITOR_JACKET("visitor_jacket"),
    VISITOR_SWEATER("visitor_sweater");

    private static final List<TownOutfit> STREET = List.of(STREET_COAT, STREET_CARDIGAN, STREET_PUFFER, STREET_PULLOVER);
    private static final List<TownOutfit> VISITORS = List.of(VISITOR_JACKET, VISITOR_SWEATER);

    private final String textureName;

    TownOutfit(String textureName) {
        this.textureName = textureName;
    }

    String textureName() {
        return textureName;
    }

    static int variantCount(TownProfile.Role role) {
        return switch (role) {
            case SHOPPER -> STREET.size();
            case VISITOR -> VISITORS.size();
            default -> 1;
        };
    }

    static TownOutfit select(TownProfile.Role role, int variant) {
        return switch (role) {
            case TEA -> TEA_APRON;
            case CAFE -> CAFE_APRON;
            case TOYS -> TOY_CLERK;
            case RECEPTION -> RECEPTION_UNIFORM;
            case NURSE -> NURSE_SCRUBS;
            case SHOPPER -> STREET.get(variant);
            case VISITOR -> VISITORS.get(variant);
        };
    }
}
