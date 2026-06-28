package bro.maks.musicplugin.ytdlp;

import java.util.Objects;

import org.jetbrains.annotations.NotNull;

public class MediaInfo {
    private final String autor;
    private final String title;
    private final Integer duration;

    public MediaInfo(@NotNull String autor, @NotNull String title, @NotNull Integer duration) {
        this.autor = Objects.requireNonNull(autor);
        this.title = Objects.requireNonNull(title);
        this.duration = Objects.requireNonNull(duration);
    }

    public String getAutor() {
        return autor;
    }

    public String getTitle() {
        return title;
    }

    public Integer getDuration() {
        return duration;
    }
}