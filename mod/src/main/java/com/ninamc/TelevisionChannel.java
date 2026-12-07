package com.ninamc;

import java.util.List;

enum TelevisionChannel {
    LOGO("logo", ""),
    BIG_BUCK_BUNNY("big-buck-bunny", "2cd59b2fa781a5da0929283c0db0d5dbcd32b3275a669d8d6a613bcc4d4d3d71"),
    SINTEL("sintel", "b6a83b339dbebc73287e03e6601dc5d5128c389ccb5d73fcaf9ced5baf85f82a");

    static final int WIDTH = 320;
    static final int HEIGHT = 180;
    static final int FPS = 12;
    static final int FRAMES = 144;
    private static final List<TelevisionChannel> CHANNELS = List.of(values());

    final String id;
    final String sha256;

    TelevisionChannel(String id, String sha256) {
        this.id = id;
        this.sha256 = sha256;
    }

    TelevisionChannel next() {
        return CHANNELS.get((ordinal() + 1) % CHANNELS.size());
    }

    static TelevisionChannel fromId(String id) {
        for (var channel : CHANNELS) {
            if (channel.id.equals(id)) {
                return channel;
            }
        }
        return LOGO;
    }

    String label() {
        return "nina_mc_mod.furniture.television.channel." + id;
    }

    static int frameAt(long gameTime, long startedAt) {
        // Reduce in server ticks before multiplying. Each clip loops every twelve seconds.
        long period = FRAMES * 20 / FPS;
        long elapsed = Math.max(0, gameTime - startedAt);
        return (int) ((elapsed % period) * FPS / 20);
    }
}
