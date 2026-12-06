package bro.maks.musicplugin.storageProvider;

import bro.maks.musicplugin.resource.ResourcePackHasher;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LocalHttpStorage implements StorageProvider {
    private final Path storageDir;
    private final String publicBaseUrl;
    private final HttpServer server;
    private final ExecutorService executor;

    public LocalHttpStorage(Path storageDir, String bindHost, int port, String publicBaseUrl) throws IOException {
        this.storageDir = storageDir.toAbsolutePath().normalize();
        Files.createDirectories(this.storageDir);
        URI base = URI.create(publicBaseUrl);
        if (base.getHost() == null || base.getRawQuery() != null || base.getRawFragment() != null
                || !("http".equalsIgnoreCase(base.getScheme()) || "https".equalsIgnoreCase(base.getScheme()))) {
            throw new IllegalArgumentException("Invalid storage public-url: " + publicBaseUrl);
        }
        this.publicBaseUrl = publicBaseUrl.endsWith("/") ? publicBaseUrl : publicBaseUrl + "/";

        this.server = HttpServer.create(new InetSocketAddress(bindHost, port), 0);
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        this.server.setExecutor(executor);
        this.server.createContext("/files/", this::handleRequest);
        this.server.start();
    }

    private void handleRequest(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            String rawName = exchange.getRequestURI().getPath().substring("/files/".length());
            Path file = storageDir.resolve(rawName).normalize();

            // Защита от выхода за пределы директории
            if (!file.startsWith(storageDir) || !Files.isRegularFile(file)) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, Files.size(file));
            try (OutputStream os = exchange.getResponseBody()) {
                Files.copy(file, os);
            }
        }
    }

    @Override
    public URI upload(String fileName, Path localFile) {
        Path target = storageDir.resolve(fileName).normalize();
        if (!target.startsWith(storageDir)) {
            throw new IllegalArgumentException("Invalid file name: " + fileName);
        }

        try {
            Path temporary = Files.createTempFile(storageDir, "publishing-", ".tmp");
            try {
                Files.copy(localFile, temporary, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return packUri(fileName);
    }

    @Override
    public Optional<PublishedPack> findPack(String fileName) {
        Path file = storageDir.resolve(fileName).normalize();
        if (!file.startsWith(storageDir) || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        return Optional.of(new PublishedPack(packUri(fileName), ResourcePackHasher.sha1Hex(file), file));
    }

    private URI packUri(String fileName) {
        return URI.create(publicBaseUrl + "files/" + fileName);
    }

    @Override
    public void delete(String fileName) {
        Path target = storageDir.resolve(fileName).normalize();
        if (!target.startsWith(storageDir)) {
            throw new IllegalArgumentException("Invalid file name: " + fileName);
        }

        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void close() {
        server.stop(1);
        executor.shutdown();
    }
}
