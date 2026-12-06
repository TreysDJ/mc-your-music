package bro.maks.musicplugin.storageProvider;

import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;

public interface StorageProvider extends AutoCloseable {
    URI upload(String fileName, Path LocalFile);
    Optional<PublishedPack> findPack(String fileName);
    void delete(String fileName);

    record PublishedPack(URI uri, String sha1, Path file) {}

    @Override
    void close();
}
