package bro.maks.musicplugin.datapack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

import org.bukkit.Bukkit;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import bro.maks.musicplugin.MusicPluginIds;
import io.papermc.paper.datapack.Datapack;

public class DataPackService {
    private static final String DATA_PACK_NAME = "YourMusic";

    private final Logger logger = LoggerFactory.getLogger(DataPackService.class);

    private final Path srcDataPackFolder;
    private final Path dstDataPackFolder;

    public DataPackService(@NotNull Path srcDataPackFolder, @NotNull Path dstDataPackFolder) {
        this.srcDataPackFolder = Objects.requireNonNull(srcDataPackFolder);
        this.dstDataPackFolder = Objects.requireNonNull(dstDataPackFolder);
    }

    public void ensureEnabled() {
        Path packFolder = persistentDataPackFolder();

        try {
            Files.createDirectories(packFolder);
            writePackMcMeta(packFolder);
            for (int i = 1; i <= 1024; i++) {
                writeJukeboxSoundJSON(packFolder, i, "YourMusic test slot", 480);
            }
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create persistent datapack:" + packFolder, e);
        }

        Bukkit.getDatapackManager().refreshPacks();

        String packId = "file/" + DATA_PACK_NAME;
        Datapack pack = Bukkit.getDatapackManager().getPack(packId);
        if (pack == null) {
            throw new IllegalStateException("Couldn't find datapack after refresh: " + packId);
        }

        if (!pack.isEnabled()) {
            logger.info("Enabling datapack: {}", packId);
            pack.setEnabled(true);
        } else {
            logger.info("Datapack is already enabled: {}", packId);
        }
    }

    private void writePackMcMeta(@NotNull Path dataPackFolder) {
        Objects.requireNonNull(dataPackFolder);
        String packMcmeta = """
                {
                  "pack": {
                    "description": "MusicPlugin generated datapack",
                    "min_format": [101, 1],
                    "max_format": 101
                  }
                }
                """;

        try {
            Files.writeString(
                    dataPackFolder.resolve("pack.mcmeta"),
                    packMcmeta
            );
        } catch (IOException e) {
            throw new RuntimeException("Couldn't write packMcMeta", e);
        }
    }

    private void writeJukeboxSoundJSON(@NotNull Path dataPackFolder, @NotNull Integer musicId, @NotNull String title, @NotNull Integer duration) {
        Path jukeboxSoundFolder = dataPackFolder
                .resolve("data")
                .resolve(MusicPluginIds.NAMESPACE)
                .resolve("jukebox_song");

        try {
            Files.createDirectories(jukeboxSoundFolder);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't create jukebox sound folder", e);
        }

        String jukeboxSongJson = """
                {
                  "sound_event": {
                    "sound_id": "%s"
                  },
                  "description": {
                    "text": "%s"
                  },
                  "length_in_seconds": %d.0,
                  "comparator_output": 1
                }
                """.formatted(MusicPluginIds.soundEventId(musicId), escapeJson(title), duration);

        try {
            Files.writeString(jukeboxSoundFolder.resolve(musicId + ".json"), jukeboxSongJson, StandardOpenOption.CREATE);
        } catch (IOException e) {
            throw new RuntimeException("Couldn't write jukebox soundJSON", e);
        }
    }

    private static String escapeJson(String title) {
        return title.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private Path persistentDataPackFolder() {
        return dstDataPackFolder.resolve(DATA_PACK_NAME);
    }

    public Path getSrc() {
        return srcDataPackFolder;
    }

    public Path getDst() {
        return dstDataPackFolder;
    }
}
