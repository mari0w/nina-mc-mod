package com.ninamc;

import com.ninamc.mixin.NinaNetworkChannelAccessor;
import com.ninamc.mixin.NinaServerConnectionAccessor;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.storage.LevelResource;

/** Offers the world's bundled resource pack to remote players on a published LAN world. */
public final class LanWorldResources implements ModInitializer {
    private static final int MAX_PACK_BYTES = 250 * 1024 * 1024;
    private static final Map<MinecraftServer, Map<InetAddress, PackHost>> HOSTS = new ConcurrentHashMap<>();

    @Override
    public void onInitialize() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> offer(handler, server));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> removeOffers(handler, server));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            var hosts = HOSTS.remove(server);
            if (hosts != null) {
                hosts.values().forEach(PackHost::close);
            }
        });
    }

    private static void offer(ServerGamePacketListenerImpl handler, MinecraftServer server) {
        if (server.isDedicatedServer() || !server.isPublished() || server.getServerResourcePack().isPresent()) {
            return;
        }
        var connection = ((NinaServerConnectionAccessor) handler).ninaConnection();
        if (connection.isMemoryConnection()
                || !(connection.getRemoteAddress() instanceof InetSocketAddress peer)
                || !localPeer(peer.getAddress())) {
            return;
        }
        var channel = ((NinaNetworkChannelAccessor) connection).ninaNetworkChannel();
        if (channel == null || !(channel.localAddress() instanceof InetSocketAddress local)
                || local.getAddress().isLinkLocalAddress()) {
            return;
        }
        Path pack = server.getWorldPath(LevelResource.MAP_RESOURCE_FILE);
        if (!Files.isRegularFile(pack)) {
            return;
        }
        var interfaces = HOSTS.computeIfAbsent(server, unused -> new HashMap<>());
        PackHost host = interfaces.get(local.getAddress());
        if (host == null) {
            try {
                host = new PackHost(local.getAddress(), pack);
                interfaces.put(local.getAddress(), host);
            } catch (IOException e) {
                NinaMod.LOGGER.warn("Could not start LAN world resource sharing", e);
                return;
            }
        }
        PackHost target = host;
        UUID owner = handler.player.getUUID();
        target.io.execute(() -> {
            try {
                Asset asset = target.asset();
                server.execute(() -> {
                    if (HOSTS.get(server) != interfaces || !connection.isConnected()
                            || server.getPlayerList().getPlayer(owner) != handler.player) {
                        return;
                    }
                    var packet = target.offer(owner, peer.getAddress(), asset);
                    handler.send(packet);
                });
            } catch (IOException e) {
                NinaMod.LOGGER.warn("Could not read the bundled LAN world resource pack", e);
            }
        });
    }

    private static boolean localPeer(InetAddress address) {
        byte[] bytes = address.getAddress();
        return address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc;
    }

    private static void removeOffers(ServerGamePacketListenerImpl handler, MinecraftServer server) {
        var hosts = HOSTS.get(server);
        if (hosts == null) {
            return;
        }
        UUID owner = handler.player.getUUID();
        hosts.values().forEach(host -> host.offers.values().removeIf(offer -> offer.owner().equals(owner)));
    }

    private record Asset(FileTime modified, byte[] content, String sha1, UUID id) {}
    private record Offer(UUID owner, InetAddress peer, Asset asset) {}

    private static final class PackHost {
        private final Path pack;
        private final HttpServer http;
        private final ExecutorService io;
        private final Map<String, Offer> offers = new ConcurrentHashMap<>();
        private Asset snapshot;

        PackHost(InetAddress local, Path pack) throws IOException {
            this.pack = pack;
            http = HttpServer.create(new InetSocketAddress(local, 0), 4);
            io = Executors.newVirtualThreadPerTaskExecutor();
            http.createContext("/", this::download);
            http.setExecutor(io);
            http.start();
        }

        synchronized Asset asset() throws IOException {
            BasicFileAttributes attr = Files.readAttributes(pack, BasicFileAttributes.class);
            if (!attr.isRegularFile() || attr.size() == 0 || attr.size() > MAX_PACK_BYTES) {
                throw new IOException("World resource pack size is outside the supported range");
            }
            if (snapshot != null && snapshot.modified().equals(attr.lastModifiedTime())
                    && snapshot.content().length == attr.size()) {
                return snapshot;
            }
            byte[] data;
            try (var input = Files.newInputStream(pack)) {
                data = input.readNBytes(MAX_PACK_BYTES + 1);
            }
            if (data.length != attr.size()) {
                throw new IOException("World resource pack changed as it was being read");
            }
            try {
                byte[] digest = MessageDigest.getInstance("SHA-1").digest(data);
                snapshot = new Asset(attr.lastModifiedTime(), data, HexFormat.of().formatHex(digest),
                        UUID.nameUUIDFromBytes(digest));
                return snapshot;
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
        }

        ClientboundResourcePackPushPacket offer(UUID owner, InetAddress peer, Asset asset) {
            String path = "/world-pack/" + UUID.randomUUID() + ".zip";
            var address = http.getAddress();
            String host = address.getAddress().getHostAddress();
            if (host.indexOf(':') >= 0) {
                host = "[" + host + "]";
            }
            String url = URI.create("http://" + host + ":" + address.getPort() + path).toASCIIString();
            offers.put(path, new Offer(owner, peer, asset));
            return new ClientboundResourcePackPushPacket(asset.id(), url, asset.sha1(), false,
                    Optional.of(Component.translatableWithFallback("nina_mc_mod.lan.world_resources",
                            "此局域网世界有专用模型和贴图。接受资源包后即可正常显示。")));
        }

        private void download(HttpExchange exchange) throws IOException {
            try (exchange) {
                var offer = offers.get(exchange.getRequestURI().getRawPath());
                if (offer == null || !offer.peer().equals(exchange.getRemoteAddress().getAddress())) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                var method = exchange.getRequestMethod();
                byte[] data = offer.asset().content();
                exchange.getResponseHeaders().set("Content-Type", "application/zip");
                if ("GET".equals(method)) {
                    exchange.sendResponseHeaders(200, data.length);
                    exchange.getResponseBody().write(data);
                } else if ("HEAD".equals(method)) {
                    exchange.getResponseHeaders().set("Content-Length", Integer.toString(data.length));
                    exchange.sendResponseHeaders(200, -1);
                } else {
                    exchange.getResponseHeaders().set("Allow", "GET, HEAD");
                    exchange.sendResponseHeaders(405, -1);
                }
            }
        }

        void close() {
            http.stop(0);
            io.shutdownNow();
            offers.clear();
        }
    }
}
