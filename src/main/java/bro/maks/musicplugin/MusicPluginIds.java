package bro.maks.musicplugin;

public final class MusicPluginIds {
    public static final String NAMESPACE = "musicplugin";
    public static final String TEST_SLOT_ID = "slot_001";

    private MusicPluginIds() {
    }

    public static String soundEventName(String musicId) {
        return "music." + musicId;
    }

    public static String soundEventId(String musicId) {
        return NAMESPACE + ":" + soundEventName(musicId);
    }
}
