package musicplugin.ytdlp;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

public final class MediaSourceKey {
    private static final Pattern YOUTUBE_ID = Pattern.compile("[a-zA-Z0-9_-]{11}");

    private MediaSourceKey() {}

    public static String fromUrl(String url) {
        URI uri = URI.create(url);
        if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme())
                || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("Expected an HTTP or HTTPS media URL");
        }

        String video = youtubeVideoId(uri);
        String identity = video == null ? url : "youtube:" + video;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String youtubeVideoId(URI uri) {
        if (uri.getRawUserInfo() != null || uri.getPort() != -1) {
            return null;
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getRawPath();
        return switch (host) {
            case "youtu.be" -> path.startsWith("/") ? validVideoId(path.substring(1)) : null;
            case "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com" -> {
                if (path.equals("/watch") && uri.getRawQuery() != null) {
                    for (String parameter : uri.getRawQuery().split("&")) {
                        if (parameter.startsWith("v=")) {
                            yield validVideoId(parameter.substring(2));
                        }
                    }
                }
                String[] parts = path.split("/", -1);
                if (parts.length == 3 && ("shorts".equals(parts[1]) || "live".equals(parts[1])
                        || "embed".equals(parts[1]))) {
                    yield validVideoId(parts[2]);
                }
                yield null;
            }
            default -> null;
        };
    }

    private static String validVideoId(String id) {
        return YOUTUBE_ID.matcher(id).matches() ? id : null;
    }
}
