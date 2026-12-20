package com.ninamc;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

/** Use vanilla movement and collisions, not repeated teleports or position snapping. */
public final class HandHoldingClient {
    private HandHoldingClient() {}

    public record Walk(Vec2 movement, Input input) {}

    public static Walk follow(Input manual) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || ClientPlatform.screen(client) != null || manual.shift()) {
            return null;
        }
        var link = PlayerHandHolding.link(player);
        var leader = PlayerHandHolding.partner(player);
        if (link == null || link.leading() || leader == null || !player.isAlive() || !leader.isAlive()
            || player.isPassenger() || player.isSleeping() || player.getAbilities().flying
            || player.distanceToSqr(leader) > HandHoldingMotion.MAX_DISTANCE * HandHoldingMotion.MAX_DISTANCE) {
            return null;
        }
        var position = player.position();
        var destination = HandHoldingMotion.destination(leader.position(), leader.getYRot(), link.leftSide(), false);
        var offset = destination.subtract(position);
        // When the side is blocked, walk behind the leader through a narrow doorway.
        if (!player.level().noCollision(player, player.getBoundingBox().move(offset.x, 0, offset.z))) {
            destination = HandHoldingMotion.destination(leader.position(), leader.getYRot(), link.leftSide(), true);
            offset = destination.subtract(position);
        }
        Vec2 movement = HandHoldingMotion.movement(offset, player.getYRot());
        boolean moving = movement.lengthSquared() > 0;
        boolean jump = moving && player.onGround() && offset.y > 0.45 && offset.y <= 1.3;
        // Match the leader's sprint when catching up. Keep the follower's camera independent.
        boolean sprint = movement.y > 0.8f && (leader.isSprinting() || player.distanceToSqr(leader) > 4);
        Input input = new Input(movement.y > 0, movement.y < 0, movement.x > 0, movement.x < 0,
            manual.jump() || jump, false, sprint);
        return new Walk(movement, input);
    }
}
