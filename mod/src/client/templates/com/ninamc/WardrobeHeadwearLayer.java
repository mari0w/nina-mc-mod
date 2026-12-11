package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import ${wardrobePlayerModelPackage}.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.${wardrobeLayerCollector};
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.${identifier};

public final class WardrobeHeadwearLayer extends RenderLayer<${wardrobeAvatarState}, PlayerModel> {
    private static final ${identifier} TEXTURE = Platform.id("textures/entity/wardrobe/headwear.png");
    private static final java.util.List<${identifier}> HAIR_TEXTURES = java.util.List.of(
        Platform.id("textures/entity/wardrobe/hair_black.png"), TEXTURE,
        Platform.id("textures/entity/wardrobe/hair_blonde.png"), Platform.id("textures/entity/wardrobe/hair_rose.png"));
    private static final ModelPart HEADWEAR = bakeHeadwear();

    public WardrobeHeadwearLayer(RenderLayerParent<${wardrobeAvatarState}, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void ${wardrobeLayerMethod}(PoseStack poses, ${wardrobeLayerCollector} collector, int light, ${wardrobeAvatarState} state,
                                      float headYaw, float headPitch) {
        if (state.isInvisible) {
            return;
        }
        String id = WardrobeClientSkin.wardrobeId(state.skin);
        WardrobeLook.Baby baby = WardrobeLook.Baby.find(id);
        WardrobeLook look = WardrobeLook.decode(id);
        if (look == null && baby == null) {
            return;
        }
        boolean babyCrown = baby == WardrobeLook.Baby.RAINBOW_CROWN;
        var headwear = baby != null ? switch (baby) {
            case TUFTS -> HEADWEAR.getChild("baby_tufts");
            case TWIN_BRAIDS -> HEADWEAR.getChild("baby_twin_braids");
            case RAINBOW_CROWN -> HEADWEAR.getChild("crown");
            default -> null;
        } : switch (look.outfitId()) {
            case "rainbow_crown" -> HEADWEAR.getChild("crown");
            case "midnight_black" -> HEADWEAR.getChild("fedora");
            case "pink_blossom" -> HEADWEAR.getChild("sunhat");
            default -> null;
        };
        boolean showHat = headwear != null && (baby != null && !babyCrown || state.showHat && !HospitalClient.bandaged(state))
            && state.headEquipment.isEmpty() && state.wornHeadType == null && state.headItem.isEmpty();
        var hair = look == null ? null : switch (look.hair()) {
            case 1 -> HEADWEAR.getChild("bob");
            case 2 -> HEADWEAR.getChild("long_hair");
            case 3 -> HEADWEAR.getChild("twintails");
            case 4 -> HEADWEAR.getChild("bun");
            case 5 -> HEADWEAR.getChild("ponytail");
            case 6 -> HEADWEAR.getChild("curls");
            case 7 -> HEADWEAR.getChild("braid");
            default -> null;
        };
        if (!showHat && hair == null) {
            return;
        }
        poses.pushPose();
        getParentModel().root().translateAndRotate(poses);
        getParentModel().head.translateAndRotate(poses);
        if (hair != null) {
            draw(hair, HAIR_TEXTURES.get(look.hairColor()), poses, collector, light);
        }
        if (showHat) {
            if (babyCrown) {
                float crownHeight = .68f;
                poses.translate(0, (crownHeight - 1) * .5f, 0);
                poses.scale(1, crownHeight, 1);
            }
            draw(headwear, baby == WardrobeLook.Baby.TUFTS ? HAIR_TEXTURES.getFirst() : TEXTURE, poses, collector, light);
        }
        poses.popPose();
    }

    private static void draw(ModelPart part, ${identifier} texture, PoseStack poses, ${wardrobeLayerCollector} collector, int light) {
        var renderType = ${wardrobeCutoutRenderType};
        ${wardrobeLayerDraw}
    }

    private static ModelPart bakeHeadwear() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        crown(root);
        feltHat(root, false);
        feltHat(root, true);
        hair(root);
        alternateHair(root);
        var tufts = CubeListBuilder.create();
        Material.DARK_HAIR.box(tufts, -2.69f, -8f - WardrobeBabyModel.TOP_TUFT_HEIGHT, -2.63f, 1.20f,
            WardrobeBabyModel.TOP_TUFT_HEIGHT + .12f, 1.52f);
        Material.HAIR.box(tufts, -1.39f, -9.16f, -2.25f, .98f, 1.28f, 1.18f);
        Material.LIGHT_HAIR.box(tufts, -.23f, -8.74f, -2.07f, .75f, .86f, .86f);
        root.addOrReplaceChild("baby_tufts", tufts, PartPose.ZERO);
        babyBraids(root);
        return LayerDefinition.create(mesh, 256, 256).bakeRoot();
    }

    private static void babyBraids(PartDefinition root) {
        var pair = root.addOrReplaceChild("baby_twin_braids", CubeListBuilder.create(), PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            var braid = CubeListBuilder.create();
            Material.DARK_HAIR.box(braid, -.88f, -.6f, -.76f, 1.76f, 1.22f, 1.53f);
            for (int link = 0; link < 3; link++) {
                float width = 1.8f - link * .26f;
                float y = .38f + link * 1.12f;
                float twist = (link % 2 == 0 ? side : -side) * .18f;
                Material.HAIR.box(braid, -width / 2 + twist, y, -.72f, width, 1.22f, 1.44f);
                Material.LIGHT_HAIR.box(braid, twist - width * .32f, y + .18f, -.81f, width * .51f, .56f, .14f);
            }
            Material.ROSE.box(braid, -.59f, 3.51f, -.72f, 1.18f, .55f, 1.37f);
            Material.BLUSH.box(braid, side * .53f - .33f, 3.6f, -.67f, .66f, .4f, .74f);
            Material.DARK_HAIR.box(braid, -.47f, 3.98f, -.58f, .94f, .8f, 1.09f);
            pair.addOrReplaceChild(side < 0 ? "left_braid" : "right_braid", braid,
                PartPose.offsetAndRotation(side * 3.84f, -5.06f, -1.8f, -.18f, 0f, -side * .21f));
        }
    }

    private static void alternateHair(PartDefinition root) {
        var bun = CubeListBuilder.create();
        Material.DARK_HAIR.box(bun, -.90f, -8.49f, .69f, 2.06f, 1.30f, 2.43f);
        Material.HAIR.box(bun, -1.68f, -9.86f, .23f, 3.61f, 2.25f, 3.33f);
        Material.LIGHT_HAIR.box(bun, -1.17f, -10.67f, .82f, 2.62f, .92f, 2.15f);
        Material.LIGHT_HAIR.box(bun, -.72f, -9.82f, .09f, .59f, 1.31f, .36f);
        root.addOrReplaceChild("bun", bun, PartPose.offsetAndRotation(0, 0, 0, 0, .17f, 0));

        var ponytail = CubeListBuilder.create();
        Material.DARK_HAIR.box(ponytail, -.84f, -1.08f, -.20f, 1.68f, 2.17f, 2.35f);
        Material.HAIR.box(ponytail, -1.38f, -.52f, 1.31f, 2.76f, 4.12f, 2.70f);
        Material.LIGHT_HAIR.box(ponytail, -.85f, .06f, 3.96f, .75f, 3.30f, .35f);
        Material.HAIR.box(ponytail, -1.20f, 3.41f, 1.61f, 2.43f, 4.08f, 2.16f);
        Material.DARK_HAIR.box(ponytail, -.74f, 7.36f, 1.98f, 1.54f, 1.06f, 1.36f);
        root.addOrReplaceChild("ponytail", ponytail, PartPose.offsetAndRotation(2.35f, -5.66f, 3.40f, .15f, -.37f, -.37f));

        var curls = CubeListBuilder.create();
        Material.HAIR.box(curls, -4.69f, -7.71f, .84f, 9.38f, 4.78f, 4.11f);
        Material.DARK_HAIR.box(curls, -3.74f, -3.11f, 3.43f, 7.59f, 1.40f, 1.30f);
        for (int direction : new int[]{-1, 1}) {
            float x = direction < 0 ? -5.03f : 3.29f;
            Material.HAIR.box(curls, x, -6.98f, -3.56f, 1.74f, 4.19f, 4.90f);
            Material.LIGHT_HAIR.box(curls, x + .27f, -6.58f, -3.84f, 1.26f, 2.29f, .55f);
            Material.HAIR.box(curls, x + .32f, -3.0f, -2.83f, 1.25f, 1.22f, 3.77f);
        }
        root.addOrReplaceChild("curls", curls, PartPose.ZERO);

        var braid = root.addOrReplaceChild("braid", CubeListBuilder.create(), PartPose.ZERO);
        for (int link = 0; link < 5; link++) {
            var strand = CubeListBuilder.create();
            float width = 2.21f - link * .17f;
            Material.HAIR.box(strand, -.5f * width, 0, -1.01f, width, 2.48f, 1.63f);
            Material.LIGHT_HAIR.box(strand, -.34f * width, .24f, -1.13f, .58f, 1.64f, .26f);
            Material.DARK_HAIR.box(strand, -.43f * width, 2.04f, -1.12f, width * .84f, .38f, .27f);
            braid.addOrReplaceChild("strand_" + link, strand,
                PartPose.offsetAndRotation(-3.47f + link * .19f, -4.38f + link * 2.04f, -3.86f - link * .07f,
                    .06f, 0, link % 2 == 0 ? -.19f : .22f));
        }
    }

    private static void hair(PartDefinition root) {
        var locks = CubeListBuilder.create();
        Material.LIGHT_HAIR.box(locks, -4.35f, -7.0f, 1.9f, 8.7f, 5.5f, 3.65f);
        Material.HAIR.box(locks, -4.25f, -4.7f, 3.23f, 8.5f, 10.0f, 2.95f);
        Material.HAIR.box(locks, -3.35f, 5.29f, 3.43f, 6.7f, 2.55f, 2.6f);
        Material.DARK_HAIR.box(locks, -2.15f, 7.83f, 3.71f, 4.3f, 1.62f, 2.2f);
        Material.LIGHT_HAIR.box(locks, -3.1f, -3.4f, 6.17f, 1.0f, 8.55f, .28f);
        Material.LIGHT_HAIR.box(locks, 1.75f, -2.7f, 6.18f, .78f, 9.85f, .27f);
        var hair = root.addOrReplaceChild("long_hair", locks, PartPose.ZERO);
        for (int direction : new int[]{-1, 1}) {
            var sideLock = CubeListBuilder.create();
            Material.HAIR.box(sideLock, -1.24f, 0, -1, 2.48f, 7.54f, 2.55f);
            Material.LIGHT_HAIR.box(sideLock, -.95f, .7f, -1.18f, .76f, 5.17f, .4f);
            Material.DARK_HAIR.box(sideLock, -.97f, 7.5f, -.92f, 1.9f, 2.16f, 2.18f);
            Material.HAIR.box(sideLock, -.62f, 9.6f, -.77f, 1.3f, 1.17f, 1.78f);
            hair.addOrReplaceChild(direction < 0 ? "left_lock" : "right_lock", sideLock,
                PartPose.offsetAndRotation(direction * 3.41f, -5.8f, -3.06f, -.03f, 0, direction * -.07f));
        }
        var bob = CubeListBuilder.create();
        Material.HAIR.box(bob, -4.27f, -6.4f, 2.77f, 8.54f, 6.82f, 2.10f);
        Material.DARK_HAIR.box(bob, -3.85f, .40f, 3.03f, 7.70f, .87f, 1.6f);
        var tails = root.addOrReplaceChild("twintails", CubeListBuilder.create(), PartPose.ZERO);
        var bobHair = root.addOrReplaceChild("bob", bob, PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            var sideBob = CubeListBuilder.create();
            Material.HAIR.box(sideBob, -.95f, 0, -1.39f, 1.90f, 5.68f, 3.02f);
            Material.LIGHT_HAIR.box(sideBob, -.38f, .3f, -1.53f, .70f, 4.34f, .28f);
            Material.DARK_HAIR.box(sideBob, -.87f, 5.57f, -1.23f, 1.74f, .75f, 2.8f);
            bobHair.addOrReplaceChild("lock_" + side, sideBob,
                PartPose.offsetAndRotation(side * 3.48f, -6.0f, -2.36f, .08f, 0, side * -.09f));
            var tail = CubeListBuilder.create();
            Material.DARK_HAIR.box(tail, -1.27f, 0, -1.28f, 2.54f, 1.42f, 2.56f);
            Material.HAIR.box(tail, -1.48f, 1.12f, -1.35f, 2.96f, 5.25f, 2.82f);
            Material.LIGHT_HAIR.box(tail, -.75f, 1.75f, -1.51f, .72f, 3.48f, .32f);
            Material.HAIR.box(tail, -.92f, 6.14f, -.93f, 1.84f, 1.36f, 2.17f);
            tails.addOrReplaceChild("tail_" + side, tail,
                PartPose.offsetAndRotation(side * 4.36f, -5.86f, 2.25f, -.14f, 0, side * -.26f));
        }
    }

    private static void crown(PartDefinition root) {
        var band = CubeListBuilder.create();
        for (int side : new int[]{-1, 1}) {
            float rim = side < 0 ? -5.1f : 4.12f;
            Material.ANTIQUE_GOLD.box(band, -5.08f, -8.29f, rim, 10.16f, 1.23f, .98f);
            Material.ANTIQUE_GOLD.box(band, rim, -8.28f, -4.13f, .98f, 1.22f, 8.26f);
            Material.GOLD.box(band, -5, -8.94f, rim + .05f, 10, .75f, .9f);
            Material.GOLD.box(band, rim + .05f, -8.94f, -4.1f, .9f, .75f, 8.2f);
        }
        var crown = root.addOrReplaceChild("crown", band, PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            var sidePeak = CubeListBuilder.create();
            Material.GOLD.box(sidePeak, -1.18f, -1.78f, -.46f, 2.36f, 1.78f, .92f);
            Material.GOLD.box(sidePeak, -.72f, -2.2f, -.43f, 1.44f, .57f, .86f);
            Material.LIGHT_GOLD.box(sidePeak, -.52f, -2.72f, -.49f, 1.04f, .61f, .98f);
            crown.addOrReplaceChild(side < 0 ? "left_peak" : "right_peak", sidePeak,
                PartPose.offsetAndRotation(side * 4.58f, -8.48f, 0, 0, 1.5708f, 0));
            for (int point = -1; point <= 1; point++) {
                var peak = CubeListBuilder.create();
                float height = point == 0 ? 3.69f : 2.57f;
                Material.GOLD.box(peak, -1.29f, -1.95f, -.51f, 2.58f, 1.95f, 1.02f);
                Material.GOLD.box(peak, -.94f, -height, -.45f, 1.88f, height - 1.84f, .9f);
                Material.LIGHT_GOLD.box(peak, -.62f, -height-.78f, -.6f, 1.24f, .93f, 1.2f);
                Material.RUBY.box(peak, -.58f, -1.19f, side < 0 ? -.72f : .36f, 1.16f, .85f, .36f);
                crown.addOrReplaceChild("peak_" + side + "_" + point, peak,
                    PartPose.offsetAndRotation(point * 3.08f, -8.46f, side * 4.59f, side * -.045f, 0, point * .105f));
            }
        }
    }

    private static void feltHat(PartDefinition root, boolean pink) {
        Material felt = pink ? Material.ROSE : Material.CHARCOAL;
        Material bandColor = pink ? Material.BERRY : Material.BLACK;
        Material trim = pink ? Material.BLUSH : Material.SLATE;
        var brim = CubeListBuilder.create();
        octagonal(brim, bandColor, pink ? 14.35f : 12.85f, 11.25f, -8.33f, .65f);
        octagonal(brim, felt, pink ? 14.58f : 13.03f, 11.40f, -8.67f, .35f);
        octagonal(brim, trim, pink ? 14.25f : 12.78f, 11.08f, -8.77f, .11f);
        var hat = root.addOrReplaceChild(pink ? "sunhat" : "fedora", brim,
            pink ? PartPose.offsetAndRotation(0, 0, 0, -.035f, 0, -.055f) : PartPose.ZERO);
        var top = CubeListBuilder.create();
        octagonal(top, felt, 8.72f, 8.45f, -10.6f, 2.12f);
        octagonal(top, bandColor, 9.03f, 8.72f, -9.35f, .68f);
        octagonal(top, felt, pink ? 7.45f : 7.63f, 7.37f, -11.53f, 1.30f);
        octagonal(top, pink ? trim : felt, 5.68f, 5.85f, pink ? -12.13f : -11.77f, pink ? .67f : .31f);
        if (!pink) {
            trim.box(top, -2.53f, -11.82f, -.61f, 5.06f, .13f, 1.23f);
        }
        hat.addOrReplaceChild("top", top, PartPose.ZERO);
        if (pink) {
            var petals = CubeListBuilder.create();
            Material.LEAF.box(petals, -1.97f, .49f, .14f, 1.69f, .91f, .54f);
            Material.PETAL.box(petals, -.49f, -1.92f, 0, .99f, 3.7f, .62f);
            Material.PETAL.box(petals, -1.67f, -.53f, -.02f, 3.34f, 1.04f, .70f);
            Material.GOLD.box(petals, -.53f, -.51f, -.24f, 1.05f, 1.02f, .32f);
            hat.addOrReplaceChild("flower", petals, PartPose.offsetAndRotation(-3.02f, -10.58f, -4.32f, -.14f, .54f, -.31f));
        }
    }

    private static void octagonal(CubeListBuilder builder, Material color, float width, float depth, float y, float height) {
        color.box(builder, -width / 2, y, -depth * .23f, width, height, depth * .46f);
        for (int side : new int[]{-1, 1}) {
            float corner = side < 0 ? -depth * .40f : depth * .23f;
            float tip = side < 0 ? -depth / 2 : depth * .40f;
            color.box(builder, -width * .43f, y, corner, width * .86f, height, depth * .17f);
            color.box(builder, -width * .31f, y, tip, width * .62f, height, depth * .10f);
        }
    }

    private enum Material {
        ANTIQUE_GOLD, GOLD, LIGHT_GOLD, RUBY,
        BLACK, CHARCOAL, SLATE, BERRY,
        ROSE, BLUSH, PETAL, LEAF,
        DARK_HAIR, HAIR, LIGHT_HAIR;

        void box(CubeListBuilder builder, float x, float y, float z, float width, float height, float depth) {
            builder.texOffs(ordinal() % 4 * 64, ordinal() / 4 * 32).addBox(x, y, z, width, height, depth);
        }
    }
}
