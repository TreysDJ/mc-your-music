package bro.maks.musicplugin.sql;

public class TrackData {
    private final int id;
    private final String title;
    private final int duration;

    public TrackData (int id, String title, int duration) {
        this.id = id;
        this.title = title;
        this.duration = duration;
    }


    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public int getDuration() {
        return duration;
    }
}
