package bro.maks.musicplugin.ytdlp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;


public class YtDlpService {
    private final Path downloadFolder;
    private final Logger logger = LoggerFactory.getLogger(YtDlpService.class.getCanonicalName());

    public YtDlpService(@NotNull Path downloadFolder) {
        this.downloadFolder = Objects.requireNonNull(downloadFolder);
    }

    @NotNull
    public Path downloadAudio(@NotNull String link, @NotNull Integer musicID) {
        Objects.requireNonNull(link);
        Objects.requireNonNull(musicID);

        ProcessBuilder processBuilder = new ProcessBuilder(
                "yt-dlp",
                "--cookies",
                "cookies.txt",
                "--no-playlist",
                "-x",
                "--audio-format",
                "vorbis",
                "-o",
                String.valueOf(musicID),
                link
        );

        processBuilder.directory(downloadFolder.toFile());
        processBuilder.redirectErrorStream(true);

        Process process;
        try {
            process = processBuilder.start();
        } catch (IOException e) {
            throw new RuntimeException("Couldn't start the process", e);
        }

        String output;
        try {
            output = new String(
                    process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8
            );
        } catch (IOException e) {
            throw new RuntimeException("Couldn't read the stdout of the process", e);
        }

        //logger.info("Process stdout: {}", output);

        int exitCode;
        try {
            exitCode = process.waitFor();
        } catch (InterruptedException e) {
            throw new RuntimeException("yt dlp process was interrupted", e);
        }

        if (exitCode != 0) {
            logger.error("Couldn't download the video: stderr={}", exitCode);
            throw new RuntimeException("Couldn't download the video: exitCode=" + exitCode);
        }

        Path filepath = downloadFolder.resolve(musicID + ".ogg");
        if (!Files.exists(filepath)) {
            throw new RuntimeException("yt-dlp finished, but file was not found: " + filepath);
        }
        return filepath;
    }

    @NotNull
    public MediaInfo getInfo(@NotNull String link) {
        Objects.requireNonNull(link);

        ProcessBuilder processBuilder = new ProcessBuilder(
                "yt-dlp",
                "--cookies",
                "cookies.txt",
                "--dump-json",
                "--no-playlist",
                link
        );

        processBuilder.directory(downloadFolder.toFile());
        Process process;
        try {
            process = processBuilder.start();
        } catch (IOException e) {
            throw new RuntimeException("Couldn't start the process", e);
        }

        String stdout;
        try {
            stdout = new String(
                    process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8
            );
        } catch (IOException e) {
            throw new RuntimeException("Couldn't read the stdout of the process", e);
        }

        //logger.info("Process stdout: {}", stdout);

        String stderr;
        try {
            stderr = new String(
                    process.getErrorStream().readAllBytes(),
                    StandardCharsets.UTF_8
            );
        } catch (IOException e) {
            throw new RuntimeException("Couldn't read the stderror of the process", e);
        }

        try {
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                logger.error("Couldn't download the video: stderr={}", stderr);
                throw new RuntimeException("Couldn't read the info of media: exitCode=" + exitCode);
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }

        ObjectMapper objectMapper = new ObjectMapper();
        JsonNode root;
        try {
            root = objectMapper.readTree(stdout);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Couldn't read the stderror of the process", e);
        }

        String autor = root.get("channel").asText();
        String title = root.get("title").asText();
        int duration = root.get("duration").asInt();

        return new MediaInfo(autor, title, duration);
    }
}
