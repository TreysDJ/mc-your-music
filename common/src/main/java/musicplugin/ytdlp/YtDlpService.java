package musicplugin.ytdlp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.gagravarr.ogg.OggFile;
import org.gagravarr.vorbis.VorbisFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class YtDlpService {
    private static final int MAX_METADATA_BYTES = 2 * 1024 * 1024;
    private static final ObjectMapper JSON = new ObjectMapper();
    private final Path downloadFolder;
    private final Path cookiesFile;
    private final MediaTools tools;

    public YtDlpService(Path downloadFolder, boolean autoInstall) throws IOException {
        this.downloadFolder = Files.createDirectories(downloadFolder).toAbsolutePath();
        this.cookiesFile = this.downloadFolder.resolve("cookies.txt");
        this.tools = new MediaTools(this.downloadFolder.resolveSibling("tools"), autoInstall);
    }

    public Path downloadAudio(String link, int musicId) {
        run(link, 180, false, "-x", "--audio-format", "vorbis", "-o", musicId + ".%(ext)s");

        Path file = downloadFolder.resolve(musicId + ".ogg");
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("yt-dlp did not produce " + file);
        }
        return file;
    }

    public void deleteDownloadedAudio(int musicId) throws IOException {
        Files.deleteIfExists(downloadFolder.resolve(musicId + ".ogg"));
    }

    public boolean ensureMono(Path audio) throws IOException {
        if (isMono(audio)) {
            return false;
        }

        Path ffmpeg = tools.ffmpegDirectory().resolve(
                System.getProperty("os.name").startsWith("Windows") ? "ffmpeg.exe" : "ffmpeg");
        Path converted = Files.createTempFile(audio.getParent(), "mono-", ".ogg");
        Process process = null;
        try {
            process = new ProcessBuilder(ffmpeg.toString(), "-nostdin", "-loglevel", "error", "-y",
                    "-i", audio.toAbsolutePath().toString(), "-map", "0:a:0", "-ac", "1",
                    "-c:a", "libvorbis", "-q:a", "5", converted.toAbsolutePath().toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.INHERIT)
                    .start();
            if (!process.waitFor(180, TimeUnit.SECONDS) || process.exitValue() != 0 || !isMono(converted)) {
                throw new IOException("FFmpeg could not convert " + audio + " to mono Vorbis");
            }
            Files.move(converted, audio, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Mono conversion interrupted", e);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
            deleteOutput(converted);
        }
    }

    private static boolean isMono(Path file) throws IOException {
        try (var input = new BufferedInputStream(Files.newInputStream(file));
             var vorbis = new VorbisFile(new OggFile(input))) {
            return vorbis.getInfo().getChannels() == 1;
        }
    }

    public MediaInfo getInfo(String link) {
        try {
            JsonNode root = JSON.readTree(run(link, 30, true, "--dump-json", "--skip-download"));
            JsonNode duration = root.path("duration");
            if (!duration.isNumber() || !duration.canConvertToInt() || duration.asDouble() <= 0) {
                throw new IllegalStateException("Media has no valid duration");
            }
            return new MediaInfo(
                    root.path("channel").asText(root.path("uploader").asText("Неизвестен")),
                    root.path("title").asText("Без названия"),
                    (int) Math.ceil(duration.asDouble())
            );
        } catch (IOException e) {
            throw new IllegalStateException("Could not parse yt-dlp metadata", e);
        }
    }

    private String run(String link, long timeoutSeconds, boolean captureJson, String... options) {
        URI uri = URI.create(link);
        if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme())
                || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("Expected an HTTP or HTTPS media URL");
        }

        Path stdout = null;
        Path stderr = null;
        Process process = null;
        try {
            List<String> command = new ArrayList<>(List.of(tools.ytDlp().toString(), "--no-playlist"));
            if (!captureJson) {
                command.addAll(List.of("--ffmpeg-location", tools.ffmpegDirectory().toString()));
            }
            String host = uri.getHost().toLowerCase(java.util.Locale.ROOT);
            if (host.equals("youtu.be") || host.equals("youtube.com") || host.endsWith(".youtube.com")) {
                Path deno = tools.deno();
                if (deno != null) {
                    command.addAll(List.of("--js-runtimes", "deno:" + deno));
                }
            }
            if (Files.isRegularFile(cookiesFile)) {
                command.addAll(List.of("--cookies", cookiesFile.toString()));
            }
            command.addAll(List.of(options));
            command.addAll(List.of("--", link));
            stderr = Files.createTempFile(downloadFolder, "yt-dlp-", ".err");
            ProcessBuilder builder = new ProcessBuilder(command)
                    .directory(downloadFolder.toFile())
                    .redirectError(stderr.toFile());
            if (captureJson) {
                stdout = Files.createTempFile(downloadFolder, "yt-dlp-", ".json");
                builder.redirectOutput(stdout.toFile());
            } else {
                builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            }

            process = builder.start();
            process.getOutputStream().close();
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                throw new IllegalStateException("yt-dlp timed out after " + timeoutSeconds + " seconds");
            }
            if (process.exitValue() != 0) {
                try (InputStream error = Files.newInputStream(stderr)) {
                    String message = new String(error.readNBytes(4096), StandardCharsets.UTF_8);
                    throw downloadFailure(process.exitValue(), message);
                }
            }
            if (!captureJson) {
                return "";
            }
            try (InputStream output = Files.newInputStream(stdout)) {
                byte[] result = output.readNBytes(MAX_METADATA_BYTES + 1);
                if (result.length > MAX_METADATA_BYTES) {
                    throw new IllegalStateException("yt-dlp metadata exceeds the maximum size");
                }
                return new String(result, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not prepare or run yt-dlp", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("yt-dlp was interrupted", e);
        } finally {
            if (process != null && process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            deleteOutput(stdout);
            deleteOutput(stderr);
        }
    }

    private IllegalStateException downloadFailure(int exitCode, String output) {
        if (output.contains("[youtube]") && output.contains("Sign in to confirm")) {
            Path serverDirectory = Path.of("").toAbsolutePath();
            Path displayPath = cookiesFile.startsWith(serverDirectory) ? serverDirectory.relativize(cookiesFile) : cookiesFile;
            return new RequestRejected("YouTube запросил вход. Администратор может добавить или обновить "
                    + displayPath + ". Можно попробовать позже или выбрать другой источник.");
        }
        if (output.contains("HTTP Error 429")) {
            return new RequestRejected("Источник ограничил число запросов (HTTP 429). Попробуйте позже.");
        }
        return new IllegalStateException("yt-dlp exited with code " + exitCode + ": " + output);
    }

    public static final class RequestRejected extends IllegalStateException {
        private RequestRejected(String message) {
            super(message);
        }
    }

    private static void deleteOutput(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            path.toFile().deleteOnExit();
        }
    }
}
