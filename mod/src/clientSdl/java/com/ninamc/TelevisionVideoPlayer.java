package com.ninamc;

import java.util.EnumMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

final class TelevisionVideoPlayer {
    static final int DISTANCE = 16;
    static final net.minecraft.resources.Identifier TEXTURE = Platform.id("television_video");
    private static final long RETRY_NANOS = 30_000_000_000L;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon()
        .name("Nina television").factory());
    private final EnumMap<TelevisionChannel, Long> retryAfter = new EnumMap<>(TelevisionChannel.class);
    private ClientLevel level;
    private Candidate nearest;
    private Candidate recent;
    private long recentUntil;
    private Selection playing;
    private Selection displayed;
    private int displayedFrame = -1;
    private BlockPos blocked;
    private long blockedUntil;
    private Future<Frame> pending;
    private TelevisionChannel loading;
    private TelevisionChannel cachedChannel;
    private TelevisionVideoFile cached;
    private DynamicTexture texture;

    record Selection(BlockPos pos, TelevisionChannel channel, long start) {
    }

    private record Candidate(Selection selection, Vec3 center, double distance) {
    }

    private record Frame(Selection selection, int frame, TelevisionVideoFile video, int[] pixels) {
    }

    void offer(ClientLevel world, Selection selection, Vec3 center, double distance) {
        if (world != level || distance > DISTANCE * DISTANCE
            || selection.pos.equals(blocked) && world.getGameTime() < blockedUntil) {
            return;
        }
        if (nearest == null || distance < nearest.distance) {
            nearest = new Candidate(selection, center, distance);
        }
    }

    boolean displays(Selection selection) {
        return selection.equals(playing) && selection.equals(displayed);
    }

    void tick(Minecraft client) {
        if (client.level != level) {
            clear(client);
            level = client.level;
        }
        if (nearest != null) {
            recent = nearest;
            // Several ticks can run between rendered frames on a slow client.
            recentUntil = level.getGameTime() + 3;
        }
        nearest = null;
        playing = recent != null && level.getGameTime() < recentUntil && visible(client, recent)
            ? recent.selection : null;
        collectFrame(client);
        if (playing == null || pending != null) {
            return;
        }

        var selected = playing;
        int frame = TelevisionChannel.frameAt(level.getGameTime(), selected.start);
        if (displays(selected) && displayedFrame == frame
            || System.nanoTime() < retryAfter.getOrDefault(selected.channel, Long.MIN_VALUE)) {
            return;
        }
        var previous = cachedChannel == selected.channel ? cached : null;
        var directory = client.gameDirectory.toPath().resolve("nina-television").resolve("v1");
        loading = selected.channel;
        pending = worker.submit(() -> {
            var video = previous == null ? TelevisionVideoFile.load(directory, selected.channel) : previous;
            return new Frame(selected, frame, video, video.decode(frame));
        });
    }

    private boolean visible(Minecraft client, Candidate candidate) {
        var selected = candidate.selection;
        if (!(level.getBlockEntity(selected.pos) instanceof TelevisionProgram program)
            || !program.getBlockState().getValue(BlockStateProperties.LIT)
            || program.channel() != selected.channel || program.startedAt() != selected.start) {
            return false;
        }
        var camera = client.gameRenderer.mainCamera().position();
        if (level.clip(new ClipContext(camera, candidate.center, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS) {
            return true;
        }
        blocked = selected.pos;
        blockedUntil = level.getGameTime() + 10;
        return false;
    }

    private void collectFrame(Minecraft client) {
        if (pending == null || !pending.isDone()) {
            return;
        }
        try {
            var result = pending.get();
            cachedChannel = result.selection.channel;
            cached = result.video;
            if (!result.selection.equals(playing)) {
                return;
            }
            if (texture == null) {
                texture = new DynamicTexture(() -> "Nina television", TelevisionChannel.WIDTH, TelevisionChannel.HEIGHT, false);
                client.getTextureManager().register(TEXTURE, texture);
            }
            var pixels = texture.getPixels();
            for (int y = 0; y < TelevisionChannel.HEIGHT; y++) {
                for (int x = 0; x < TelevisionChannel.WIDTH; x++) {
                    pixels.setPixel(x, y, result.pixels[y * TelevisionChannel.WIDTH + x]);
                }
            }
            texture.upload();
            displayed = result.selection;
            displayedFrame = result.frame;
        } catch (ExecutionException failure) {
            retryAfter.put(loading, System.nanoTime() + RETRY_NANOS);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
        } finally {
            pending = null;
        }
    }

    void clear(Minecraft client) {
        if (pending != null) {
            pending.cancel(true);
            pending = null;
        }
        cachedChannel = null;
        cached = null;
        blocked = null;
        nearest = null;
        recent = null;
        playing = null;
        displayed = null;
        displayedFrame = -1;
        if (texture != null) {
            client.getTextureManager().release(TEXTURE);
            texture = null;
        }
    }

    void close(Minecraft client) {
        clear(client);
        worker.shutdownNow();
    }
}
