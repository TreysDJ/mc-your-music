package musicplugin.resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.ZipFile;

import org.jetbrains.annotations.NotNull;

import musicplugin.MusicPluginIds;
import com.fasterxml.jackson.databind.ObjectMapper;

public class ResourcePackService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final Path srcResourcePackFolder;
    private final Path dstResourcePackFolder;
    private final int radius;

    public ResourcePackService(@NotNull Path srcResourcePackFolder, @NotNull Path dstResourcePackFolder, int radius) {
        this.srcResourcePackFolder = Objects.requireNonNull(srcResourcePackFolder);
        this.dstResourcePackFolder = Objects.requireNonNull(dstResourcePackFolder);
        this.radius = radius;
    }

    public void createTrackPack(@NotNull Integer musicId, @NotNull Path oggFile, String title) {
        Objects.requireNonNull(musicId);
        Objects.requireNonNull(oggFile);

        Path packFolder = srcResourcePackFolder
                .resolve(String.valueOf(musicId));

        try {
            Files.createDirectories(packFolder);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create resourcepack folder", e);
        }

        writePackMC(packFolder);
        writeSoundDefinition(musicId);
        copySoundFile(packFolder, musicId, oggFile);
        writeTrackTitle(musicId, title);
    }

    public boolean writeTrackTitle(int musicId, String title) {
        Path packFolder = srcResourcePackFolder.resolve(Integer.toString(musicId));
        if (!Files.isRegularFile(packFolder.resolve("pack.mcmeta"))) {
            return false;
        }
        Path languageFile = packFolder.resolve("assets").resolve(MusicPluginIds.NAMESPACE)
                .resolve("lang").resolve("en_us.json");
        try {
            String languageJson = JSON.writeValueAsString(Map.of(MusicPluginIds.songTitleKey(musicId), title));
            if (Files.isRegularFile(languageFile) && Files.readString(languageFile).equals(languageJson)) {
                return false;
            }
            Files.createDirectories(languageFile.getParent());
            Files.writeString(languageFile, languageJson);
            return true;
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't write resource pack title for track " + musicId, e);
        }
    }

    private void writePackMC(Path packFolder) {
        String packmc = """
                {
                  "pack": {
                    "description": "for ogg files",
                    "min_format": [104, 0],
                    "max_format": [104, 0]
                  }
                }
                """;

        try {
            Path file = packFolder.resolve("pack.mcmeta");
            if (!Files.isRegularFile(file) || !Files.readString(file).equals(packmc)) {
                Files.writeString(file, packmc);
            }
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create packMcMeta", e);
        }
    }

    public boolean writeSoundDefinition(int musicId) {
        Path namespaceFolder = srcResourcePackFolder.resolve(Integer.toString(musicId))
                .resolve("assets")
                .resolve(MusicPluginIds.NAMESPACE);

        try {
            Files.createDirectories(namespaceFolder);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create namespaceFolder", e);
        }

        // The client plays jukebox events at volume 4. A multiplier of .25 keeps attenuation_distance in blocks.
        String soundJSON = """
                {
                    "%s": {
                        "sounds": [
                            {
                                "name": "%s:music/%s",
                                "stream": true,
                                "volume": 0.25,
                                "attenuation_distance": %d
                            }
                        ]
                    }
                }
                """.formatted(MusicPluginIds.soundEventName(musicId), MusicPluginIds.NAMESPACE, musicId, radius);

        try {
            Path file = namespaceFolder.resolve("sounds.json");
            if (Files.isRegularFile(file) && Files.readString(file).equals(soundJSON)) {
                return false;
            }
            Files.writeString(file, soundJSON);
            return true;
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create sounds.json", e);
        }
    }

    private static String soundEntry(int musicId) {
        return "assets/" + MusicPluginIds.NAMESPACE + "/sounds/music/" + musicId + ".ogg";
    }

    public Path soundFile(int musicId) {
        return srcResourcePackFolder.resolve(Integer.toString(musicId)).resolve(soundEntry(musicId));
    }

    public void deleteTrackFiles(int musicId) throws IOException {
        Files.deleteIfExists(dstResourcePackFolder.resolve(musicId + ".zip"));
        Path source = srcResourcePackFolder.resolve(Integer.toString(musicId));
        if (Files.notExists(source, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        List<Path> paths;
        try (var files = Files.walk(source)) {
            paths = files.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path path : paths) {
            Files.deleteIfExists(path);
        }
    }

    public boolean hasTrackAudio(int musicId, Path publishedZip) throws IOException {
        try (var zip = new ZipFile(publishedZip.toFile())) {
            var audio = zip.getEntry(soundEntry(musicId));
            return audio != null && !audio.isDirectory() && audio.getSize() > 0;
        }
    }

    public void recoverTrackSource(int musicId, Path publishedZip) throws IOException {
        Path sound = soundFile(musicId);
        if (!Files.isRegularFile(sound)) {
            Files.createDirectories(sound.getParent());
            try (var zip = new ZipFile(publishedZip.toFile())) {
                var entry = zip.getEntry(soundEntry(musicId));
                if (entry == null || entry.isDirectory()) {
                    throw new IOException("Missing track audio in " + publishedZip);
                }
                Path temporary = Files.createTempFile(sound.getParent(), "recover-", ".tmp");
                try (var input = zip.getInputStream(entry)) {
                    Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(temporary, sound, StandardCopyOption.ATOMIC_MOVE);
                } finally {
                    Files.deleteIfExists(temporary);
                }
            }
        }
        writePackMC(srcResourcePackFolder.resolve(Integer.toString(musicId)));
    }

    public boolean hasCurrentMetadata(int musicId, Path publishedZip) throws IOException {
        String namespace = "assets/" + MusicPluginIds.NAMESPACE + "/";
        Path pack = srcResourcePackFolder.resolve(Integer.toString(musicId));
        try (var zip = new ZipFile(publishedZip.toFile())) {
            return matches(zip, pack, "pack.mcmeta")
                    && matches(zip, pack, namespace + "sounds.json")
                    && matches(zip, pack, namespace + "lang/en_us.json");
        }
    }

    private static boolean matches(ZipFile zip, Path pack, String name) throws IOException {
        var entry = zip.getEntry(name);
        if (entry == null) {
            return false;
        }
        byte[] expected = Files.readAllBytes(pack.resolve(name));
        try (var input = zip.getInputStream(entry)) {
            return Arrays.equals(expected, input.readNBytes(expected.length + 1));
        }
    }

    private void copySoundFile(Path packFolder, int musicId, Path oggFile) {
        if (!Files.isRegularFile(oggFile)) {
            try {
                throw new IOException("Ogg file does not exist or is not a file: " + oggFile);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        Path targetFile = packFolder.resolve(soundEntry(musicId));

        try {
            Files.createDirectories(targetFile.getParent());
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create the directory for soundsFolder", e);
        }

        try {
            Files.copy(
                    oggFile,
                    targetFile,
                    StandardCopyOption.REPLACE_EXISTING
            );
        } catch (IOException e) {
            throw new RuntimeException("Couldn't copy ogg file from " + oggFile + " to " + targetFile, e);
        }
    }

    public Path getSrc() {
        return srcResourcePackFolder;
    }

    public Path getDst() {
        return dstResourcePackFolder;
    }
}
