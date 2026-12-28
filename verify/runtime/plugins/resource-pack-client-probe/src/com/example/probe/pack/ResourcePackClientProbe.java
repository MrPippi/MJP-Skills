package com.example.probe.pack;

import com.example.probe.player.ClientProbe;
import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The delivery of paper-resource-pack to a real client (verify/client, scenario resource-pack). The probe hosts the
 * pack itself: a language file that renames dirt, so the client can tell which version is applied.
 */
public final class ResourcePackClientProbe extends ClientProbe {

    /** A hash the client has never seen, so it cannot take the pack from its cache. */
    private static final String WRONG_HASH = "0".repeat(40);

    private HttpServer host;
    private volatile byte[] zip = pack(1);

    /** Before the template's onEnable, which reads the config and downloads the pack to hash it. */
    @Override
    public void onLoad() {
        try {
            host = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            host.createContext("/pack.zip", exchange -> {
                byte[] body = zip;
                exchange.getResponseHeaders().add("Content-Type", "application/zip");
                exchange.sendResponseHeaders(200, body.length);
                try (var out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            host.start();
            writeConfig("");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void onDisable() {
        host.stop(0);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        check("the server knows that the pack is loaded at join", event.getPlayer().hasResourcePack());
    }

    @Override
    protected void open(Player player, String page) {
        try {
            switch (page) {
                case "update" -> zip = pack(2);
                case "broken" -> {
                    zip = pack(3);
                    writeConfig(WRONG_HASH);
                }
                default -> throw new IllegalArgumentException("Unknown page: " + page);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        getServer().dispatchCommand(getServer().getConsoleSender(), "packreload");
    }

    @EventHandler
    public void onKick(PlayerKickEvent event) {
        String reason = PlainTextComponentSerializer.plainText().serialize(event.reason());
        log("kicked: " + reason);
        check("a required pack that cannot be loaded disconnects the player", reason.contains("but the download failed"));
        later(20L, this::finish);
    }

    /** Not used: the scenario ends with the kick. */
    @Override
    protected void judge(Player player) {
        throw new IllegalStateException("The client said \"done\", but it should have been kicked");
    }

    private void writeConfig(String sha1) throws IOException {
        Path folder = getDataFolder().toPath().resolveSibling("PackDelivery");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("config.yml"), """
                pack:
                  name: main
                  url: "http://127.0.0.1:%d/pack.zip"
                  sha1: "%s"
                  required: true
                  prompt: "<gold>Custom items need this pack."
                """.formatted(host.getAddress().getPort(), sha1));
    }

    private static byte[] pack(int version) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            add(out, "pack.mcmeta", """
                    {"pack": {"description": "Runtime check", "min_format": [97, 0], "max_format": [97, 1]}}""");
            add(out, "assets/minecraft/lang/en_us.json", """
                    {"block.minecraft.dirt": "Packed Dirt %d"}""".formatted(version));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static void add(ZipOutputStream out, String name, String content) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(content.getBytes(StandardCharsets.UTF_8));
        out.closeEntry();
    }
}
