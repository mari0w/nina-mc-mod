package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class TownProfileTest {
    private static final TownProfile.Stop ENTRY = stop("entry", 0, TownProfile.Activity.ENTRY, "");
    private static final TownProfile.Stop WINDOW = stop("window", 2, TownProfile.Activity.LOOK, "");
    private static final TownProfile.Stop ORDER = stop("order", 4, TownProfile.Activity.ORDER, "tea");
    private static final TownProfile.Stop PICKUP = stop("pickup", 6, TownProfile.Activity.PICKUP, "tea");
    private static final TownProfile.Stop BENCH = stop("bench", 8, TownProfile.Activity.REST, "");
    private static final TownProfile.Area AREA = new TownProfile.Area("street", Vec3.ZERO,
        new TownProfile.Anchor(BlockPos.ZERO, Platform.id("street_town_paving")), 6, List.of(TownProfile.Role.SHOPPER),
        List.of(ENTRY, WINDOW, ORDER, PICKUP, BENCH), List.of(new TownProfile.Edge("entry", "window"),
            new TownProfile.Edge("window", "order"), new TownProfile.Edge("order", "pickup"),
            new TownProfile.Edge("order", "bench")), List.of());

    @Test
    void shoppersChooseMoreThanOnePurpose() {
        var random = RandomSource.create(2);
        Set<TownProfile.Stop> chosen = new HashSet<>();
        var reachable = AREA.routes(ENTRY, (from, to) -> true);
        for (int i = 0; i < 80; i++) {
            chosen.add(AREA.select(random, TownProfile.Role.SHOPPER, i % 3, ENTRY, List.of(), reachable, stop -> true));
        }
        assertEquals(Set.of(WINDOW, ORDER, BENCH), chosen);
    }

    @Test
    void pickupFollowsAnOrderAtTheSameShop() {
        var random = RandomSource.create(4);
        assertNull(AREA.select(random, TownProfile.Role.SHOPPER, 1, ENTRY, List.of(),
            AREA.routes(ENTRY, (from, to) -> true), PICKUP::equals));
        assertEquals(PICKUP, AREA.select(random, TownProfile.Role.SHOPPER, 1, ORDER, List.of(),
            AREA.routes(ORDER, (from, to) -> true), PICKUP::equals));
    }

    @Test
    void unavailableDestinationsAndClosedRoutesAreSkipped() {
        var reachable = AREA.routes(ENTRY, (from, to) -> !from.equals(WINDOW) || !to.equals(ORDER));
        assertFalse(reachable.containsKey(ORDER));
        assertFalse(reachable.containsKey(BENCH));
        assertNull(AREA.select(RandomSource.create(9), TownProfile.Role.SHOPPER, 1, ENTRY, List.of(), reachable,
            stop -> !stop.equals(WINDOW)));
    }

    @Test
    void uniformsAreDistinctFromResidentAndVisitorClothes() {
        Set<TownOutfit> looks = new HashSet<>();
        for (var role : TownProfile.Role.values()) {
            for (int variant = 0; variant < TownOutfit.variantCount(role); variant++) {
                var outfit = TownOutfit.select(role, variant);
                assertTrue(looks.add(outfit));
                assertTrue(getClass().getResource("/assets/nina_mc_mod/textures/entity/town/" + outfit.textureName() + ".png") != null);
            }
        }
        assertEquals(TownOutfit.values().length, looks.size());
    }

    private static TownProfile.Stop stop(String id, int x, TownProfile.Activity activity, String venue) {
        return new TownProfile.Stop(id, new Vec3(x, 0, 0), activity, venue, 0, 0, Vec3.ZERO);
    }
}
