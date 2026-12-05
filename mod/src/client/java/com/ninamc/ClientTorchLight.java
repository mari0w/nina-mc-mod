package com.ninamc;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LightChunkGetter;

public final class ClientTorchLight {
    private static final byte TORCH_LIGHT = 14;
    private static final int STATIONARY_REFRESH_TICKS = 4;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static volatile LightField active;
    private static int stationaryTicks;

    private ClientTorchLight() {
    }

    static void tick(Minecraft client) {
        var level = client.level;
        var player = client.player;
        var previous = active;
        if (level == null || player == null || !player.isAlive() || player.isSpectator()
            || !(player.getMainHandItem().is(Items.TORCH) || player.getOffhandItem().is(Items.TORCH))) {
            if (previous != null) {
                update(level, previous, null);
            }
            return;
        }

        var origin = BlockPos.containing(player.getEyePosition());
        if (previous != null && previous.level() == level && previous.origin().equals(origin)
            && ++stationaryTicks < STATIONARY_REFRESH_TICKS) {
            return;
        }

        stationaryTicks = 0;
        update(level, previous, new LightField(level, origin, spread(level, origin)));
    }

    public static int at(LightChunkGetter chunks, BlockPos pos) {
        var field = active;
        return field != null && field.level().getChunkSource() == chunks ? field.brightness().get(pos.asLong()) : 0;
    }

    private static Long2ByteOpenHashMap spread(ClientLevel level, BlockPos origin) {
        var brightness = new Long2ByteOpenHashMap();
        if (!level.isLoaded(origin)) {
            return brightness;
        }

        var pending = new LongArrayFIFOQueue();
        var position = new BlockPos.MutableBlockPos();
        brightness.put(origin.asLong(), TORCH_LIGHT);
        pending.enqueue(origin.asLong());
        while (!pending.isEmpty()) {
            long current = pending.dequeueLong();
            int light = brightness.get(current);
            var state = level.getBlockState(position.set(current));
            for (var direction : DIRECTIONS) {
                long neighbor = BlockPos.offset(current, direction);
                int neighborLight = brightness.get(neighbor);
                if (light - 1 <= neighborLight || !level.isLoaded(position.set(neighbor))) {
                    continue;
                }
                int transmitted = light - ClientPlatform.lightDampening(state, level.getBlockState(position), direction);
                if (transmitted > neighborLight) {
                    brightness.put(neighbor, (byte) transmitted);
                    if (transmitted > 1) {
                        pending.enqueue(neighbor);
                    }
                }
            }
        }
        return brightness;
    }

    private static void update(ClientLevel level, LightField previous, LightField next) {
        active = next;
        var oldLight = previous != null && previous.level() == level ? previous.brightness() : null;
        var newLight = next != null ? next.brightness() : null;
        if (oldLight == null && newLight == null) {
            return;
        }

        var dirtySections = new LongOpenHashSet();
        if (oldLight != null) {
            collectChangedSections(oldLight, newLight, dirtySections);
        }
        if (newLight != null) {
            collectChangedSections(newLight, oldLight, dirtySections);
        }
        for (var sections = dirtySections.iterator(); sections.hasNext();) {
            long section = sections.nextLong();
            int x = SectionPos.x(section);
            int y = SectionPos.y(section);
            int z = SectionPos.z(section);
            level.setSectionRangeDirty(x, y, z, x, y, z);
        }
    }

    private static void collectChangedSections(Long2ByteOpenHashMap light, Long2ByteOpenHashMap other,
                                                LongOpenHashSet sections) {
        for (var entries = light.long2ByteEntrySet().fastIterator(); entries.hasNext();) {
            var entry = entries.next();
            long pos = entry.getLongKey();
            if (other != null && entry.getByteValue() <= other.get(pos)) {
                continue;
            }
            int x = BlockPos.getX(pos);
            int y = BlockPos.getY(pos);
            int z = BlockPos.getZ(pos);
            for (int sx = (x - 1) >> 4; sx <= (x + 1) >> 4; sx++) {
                for (int sy = (y - 1) >> 4; sy <= (y + 1) >> 4; sy++) {
                    for (int sz = (z - 1) >> 4; sz <= (z + 1) >> 4; sz++) {
                        sections.add(SectionPos.asLong(sx, sy, sz));
                    }
                }
            }
        }
    }

    private record LightField(ClientLevel level, BlockPos origin, Long2ByteOpenHashMap brightness) {
    }
}
