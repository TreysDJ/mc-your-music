package bro.maks.musicplugin.resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;

import org.jetbrains.annotations.NotNull;

import bro.maks.musicplugin.MusicPluginIds;

public class ResourcePackService {
    private final Path srcResourcePackFolder;
    private final Path dstResourcePackFolder;

    public ResourcePackService(@NotNull Path srcResourcePackFolderl, @NotNull Path dstResourcePackFolder) {
        this.srcResourcePackFolder = Objects.requireNonNull(srcResourcePackFolderl);
        this.dstResourcePackFolder = Objects.requireNonNull(dstResourcePackFolder);
    }

    public void createTrackPack(@NotNull String musicId, @NotNull Path oggFile) {
        Objects.requireNonNull(musicId);
        Objects.requireNonNull(oggFile);

        Path packFolder = srcResourcePackFolder
                .resolve(musicId);

        try {
            Files.createDirectories(packFolder);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create resourcepack folder", e);
        }

        writePackMC(packFolder);
        writeSoundJSON(packFolder, musicId);
        copySoundFile(packFolder, musicId, oggFile);
    }

    public void writePackMC(@NotNull Path packFolder) {
        Objects.requireNonNull(packFolder);

        String packmc = """
                {
                  "pack": {
                    "description": "for ogg files",
                    "min_format": [84, 0],
                    "max_format": [84, 0]
                  }
                }
                """.formatted(84.0);

        try {
            Files.writeString(packFolder.resolve("pack.mcmeta"), packmc);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create packMcMeta", e);
        }
    }

    public void writeSoundJSON(@NotNull Path packFolder, @NotNull String musicId) {
        Objects.requireNonNull(packFolder);
        Objects.requireNonNull(musicId);

        Path namespaceFolder = packFolder
                .resolve("assets")
                .resolve(MusicPluginIds.NAMESPACE);

        try {
            Files.createDirectories(namespaceFolder);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create namespaceFolder", e);
        }

        String soundJSON = """
                {
                    "%s": {
                        "sounds": [
                            {
                                "name": "%s:music/%s",
                                "stream": true
                            }
                        ]
                    }
                }
                """.formatted(MusicPluginIds.soundEventName(MusicPluginIds.TEST_SLOT_ID), MusicPluginIds.NAMESPACE, musicId);

        try {
            Files.writeString(namespaceFolder.resolve("sounds.json"), soundJSON);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create sounds.json", e);
        }
    }

    private void copySoundFile(@NotNull Path packFolder, @NotNull String musicId, @NotNull Path oggFile) {
        Objects.requireNonNull(packFolder);
        Objects.requireNonNull(musicId);
        Objects.requireNonNull(oggFile);

        if (!Files.isRegularFile(oggFile)) {
            try {
                throw new IOException("Ogg file does not exist or is not a file: " + oggFile);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        Path soundsFolder = packFolder
                .resolve("assets")
                .resolve(MusicPluginIds.NAMESPACE)
                .resolve("sounds")
                .resolve("music");

        try {
            Files.createDirectories(soundsFolder);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create the directory for soundsFolder", e);
        }

        Path targetFile = soundsFolder.resolve(musicId + ".ogg");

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
