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
        String skin = WardrobeClientSkin.wardrobeId(state.skin);
        if (Wardrobe.ORIGINAL.equals(skin)) {
            return;
        }
        var headwear = switch (Wardrobe.outfit(skin)) {
            case "rainbow_crown" -> HEADWEAR.getChild("crown");
            case "midnight_black" -> HEADWEAR.getChild("fedora");
            case "pink_blossom" -> HEADWEAR.getChild("sunhat");
            default -> null;
        };
        boolean showHat = headwear != null && state.showHat && state.headEquipment.isEmpty()
            && state.wornHeadType == null && state.headItem.isEmpty();
        boolean showHair = Wardrobe.isFemale(skin);
        if (!showHat && !showHair) {
            return;
        }
        poses.pushPose();
        getParentModel().root().translateAndRotate(poses);
        getParentModel().head.translateAndRotate(poses);
        if (showHair) {
            draw(HEADWEAR.getChild("long_hair"), poses, collector, light);
        }
        if (showHat) {
            draw(headwear, poses, collector, light);
        }
        poses.popPose();
    }

    private static void draw(ModelPart part, PoseStack poses, ${wardrobeLayerCollector} collector, int light) {
        var renderType = ${wardrobeCutoutRenderType};
        ${wardrobeLayerDraw}
    }

    private static ModelPart bakeHeadwear() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        crown(root);
        feltHat(root, false);
        feltHat(root, true);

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
        return LayerDefinition.create(mesh, 256, 256).bakeRoot();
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
