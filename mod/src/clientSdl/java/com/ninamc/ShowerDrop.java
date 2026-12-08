package com.ninamc;

import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;

final class ShowerDrop extends SingleQuadParticle {
    private ShowerDrop(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite, RandomSource random) {
        super(level, x, y, z, sprite);
        setParticleSpeed((random.nextFloat() - 0.5) * 0.009, -0.15 - random.nextFloat() * 0.08,
            (random.nextFloat() - 0.5) * 0.009);
        quadSize = 0.046F + random.nextFloat() * 0.022F;
        gravity = 0.38F;
        friction = 0.98F;
        lifetime = 18;
        setSize(0.02F, 0.02F);
    }

    static void register() {
        ParticleProviderRegistry.getInstance().register(Shower.DROP, sprites ->
            (type, level, x, y, z, dx, dy, dz, random) -> new ShowerDrop(level, x, y, z, sprites.get(random), random));
    }

    @Override
    public FacingCameraMode getFacingCameraMode() {
        return FacingCameraMode.LOOKAT_Y;
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        if (onGround) {
            remove();
        }
    }
}
