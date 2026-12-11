package musicplugin.datapack;

import musicplugin.MusicPluginIds;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class JukeboxDataPack {
    public static final int SLOT_COUNT = 1024;

    private JukeboxDataPack() {}

    public static void prepare(Path pack) throws IOException {
        Path songs = Files.createDirectories(pack.resolve("data")
                .resolve(MusicPluginIds.NAMESPACE).resolve("jukebox_song"));
        writeIfChanged(pack.resolve("pack.mcmeta"), """
                {
                  "pack": {
                    "description": "YourMusic jukebox songs",
                    "min_format": [121, 0],
                    "max_format": [121, 0]
                  }
                }
                """);
        for (int id = 1; id <= SLOT_COUNT; id++) {
            writeIfChanged(songs.resolve(id + ".json"), """
                    {
                      "sound_event": {"sound_id": "%s"},
                      "description": {"translate": "%s", "fallback": "YourMusic"},
                      "length_in_seconds": 480.0,
                      "comparator_output": 1
                    }
                    """.formatted(MusicPluginIds.soundEventId(id), MusicPluginIds.songTitleKey(id)));
        }
    }

    private static void writeIfChanged(Path path, String content) throws IOException {
        if (!Files.isRegularFile(path) || !Files.readString(path).equals(content)) {
            Files.writeString(path, content);
        }
    }
}
