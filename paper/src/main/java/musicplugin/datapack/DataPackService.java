package musicplugin.datapack;

import musicplugin.MusicPluginIds;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;

import java.io.IOException;
import java.nio.file.Path;

public class DataPackService {
    public static final int SLOT_COUNT = JukeboxDataPack.SLOT_COUNT;

    static void prepare(Path pack) throws IOException {
        JukeboxDataPack.prepare(pack);
    }

    public boolean hasSong(int slot) {
        return slot >= 1 && slot <= SLOT_COUNT
                && Registry.JUKEBOX_SONG.get(new NamespacedKey(MusicPluginIds.NAMESPACE, Integer.toString(slot))) != null;
    }
}
