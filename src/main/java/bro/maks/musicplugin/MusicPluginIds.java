package bro.maks.musicplugin;

public final class MusicPluginIds {
    public static final String NAMESPACE = "musicplugin";

    private MusicPluginIds() {
    }

    public static String soundEventName(int musicId) {
        return "music." + musicId;
    }

    public static String soundEventId(int musicId) {
        return NAMESPACE + ":" + soundEventName(musicId);
    }

    public static String songTitleKey(int musicId) {
        return "jukebox_song." + NAMESPACE + "." + musicId;
    }
}
