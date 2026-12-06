package bro.maks.musicplugin.ytdlp;

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.tukaani.xz.XZInputStream;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;

final class MediaTools {
    private static final String YT_DLP = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.11.23/";
    private static final String FFMPEG = "https://github.com/yt-dlp/FFmpeg-Builds/releases/download/latest/";
    private static final String DENO = "https://github.com/denoland/deno/releases/download/v2.6.10/";
    private static final long MAX_DOWNLOAD_BYTES = 256L * 1024 * 1024;
    private static final System.Logger LOGGER = System.getLogger(MediaTools.class.getName());

    private final Path directory;
    private final boolean autoInstall;
    private final String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
    private final boolean windows = os.startsWith("windows");
    private final String executableSuffix = windows ? ".exe" : "";

    MediaTools(Path directory, boolean autoInstall) {
        this.directory = directory;
        this.autoInstall = autoInstall;
    }

    synchronized Path ytDlp() throws IOException {
        String executable = "yt-dlp" + executableSuffix;
        Path installed = find(executable);
        if (installed != null) {
            return installed;
        }
        Release release = requireRelease("yt-dlp");
        return install(YT_DLP, release.ytDlp(), release.ytDlpHash(), Set.of(executable)).resolve(executable);
    }

    synchronized Path ffmpegDirectory() throws IOException {
        String ffmpeg = "ffmpeg" + executableSuffix;
        String ffprobe = "ffprobe" + executableSuffix;
        for (Path candidate : searchDirectories()) {
            if (isExecutable(candidate.resolve(ffmpeg)) && isExecutable(candidate.resolve(ffprobe))) {
                return candidate;
            }
        }

        Release release = requireRelease("FFmpeg");
        try (InputStream checksums = open(FFMPEG + "checksums.sha256")) {
            String contents = new String(checksums.readNBytes(32 * 1024), StandardCharsets.UTF_8);
            for (String line : contents.lines().toList()) {
                String[] fields = line.strip().split("\\s+", 2);
                if (fields.length == 2 && fields[0].matches("[a-f0-9]{64}")
                        && fields[1].equals(release.ffmpeg())) {
                    return install(FFMPEG, release.ffmpeg(), fields[0], Set.of(ffmpeg, ffprobe));
                }
            }
        }
        throw new IOException("No published SHA-256 checksum for " + release.ffmpeg());
    }

    synchronized Path deno() throws IOException {
        String executable = "deno" + executableSuffix;
        Path installed = find(executable);
        Release release = platformRelease();
        if (installed != null || !autoInstall || release == null) {
            return installed;
        }
        return install(DENO, release.deno(), release.denoHash(), Set.of(executable)).resolve(executable);
    }

    private Path find(String name) throws IOException {
        for (Path candidate : searchDirectories()) {
            Path file = candidate.resolve(name);
            if (isExecutable(file)) {
                return file;
            }
        }
        return null;
    }

    private List<Path> searchDirectories() throws IOException {
        var candidates = new ArrayList<Path>();
        candidates.add(Files.createDirectories(directory));
        try (var children = Files.list(directory)) {
            candidates.addAll(children.filter(Files::isDirectory)
                    .filter(child -> !child.getFileName().toString().startsWith("media-tool-")).sorted().toList());
        }
        String path = System.getenv("PATH");
        if (path != null) {
            for (String entry : path.split(Pattern.quote(File.pathSeparator))) {
                try {
                    Path candidate = Path.of(entry.replace("\"", ""));
                    if (candidate.isAbsolute()) {
                        candidates.add(candidate);
                    }
                } catch (InvalidPathException ignored) {
                    // Skip malformed PATH entries.
                }
            }
        }
        return candidates;
    }

    private boolean isExecutable(Path file) {
        return Files.isRegularFile(file) && (windows || Files.isExecutable(file));
    }

    private Release requireRelease(String tool) throws IOException {
        Release release = platformRelease();
        if (!autoInstall || release == null) {
            throw new IOException(tool + " is unavailable. Install it on PATH or put it in plugins/YourMusic/tools.");
        }
        return release;
    }

    private Release platformRelease() {
        String arch = System.getProperty("os.arch");
        boolean arm = arch.equals("aarch64") || arch.equals("arm64");
        if ((!arm && !arch.equals("amd64") && !arch.equals("x86_64")) || (!windows && !os.equals("linux"))) {
            return null;
        }
        if (windows) {
            return arm ? WINDOWS_ARM : WINDOWS_X64;
        }
        return arm ? LINUX_ARM : LINUX_X64;
    }

    private Path install(String base, String asset, String hash, Set<String> executables) throws IOException {
        Path target = directory.resolve(asset + "-" + hash.substring(0, 12));
        Path archive = Files.createTempFile(directory, "media-tool-", ".download");
        Path staging = Files.createTempDirectory(directory, "media-tool-");
        LOGGER.log(System.Logger.Level.INFO, "YourMusic is installing {0}", asset);
        try {
            download(base + asset, hash, archive);
            if (asset.endsWith(".zip")) {
                try (var zip = new ZipInputStream(Files.newInputStream(archive))) {
                    for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                        if (!entry.isDirectory()) {
                            extract(zip, entry.getName(), staging, executables);
                        }
                    }
                }
            } else if (asset.endsWith(".tar.xz")) {
                try (var tar = new TarArchiveInputStream(new XZInputStream(Files.newInputStream(archive)))) {
                    for (var entry = tar.getNextEntry(); entry != null; entry = tar.getNextEntry()) {
                        if (entry.isFile() && !entry.isLink() && !entry.isSymbolicLink()) {
                            extract(tar, entry.getName(), staging, executables);
                        }
                    }
                }
            } else {
                Files.move(archive, staging.resolve(executables.iterator().next()));
            }
            for (String executable : executables) {
                Path file = staging.resolve(executable);
                if (!Files.isRegularFile(file) || (!windows && !file.toFile().setExecutable(true))) {
                    throw new IOException("Could not install executable " + executable);
                }
            }
            Files.createDirectories(target);
            for (String executable : executables) {
                if (!isExecutable(target.resolve(executable))) {
                    Files.move(staging.resolve(executable), target.resolve(executable),
                            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            return target;
        } finally {
            Files.deleteIfExists(archive);
            for (String executable : executables) {
                Files.deleteIfExists(staging.resolve(executable));
            }
            Files.deleteIfExists(staging);
        }
    }

    private static void extract(InputStream source, String entry, Path staging, Set<String> executables) throws IOException {
        String name = entry.substring(entry.lastIndexOf('/') + 1);
        if (executables.contains(name)) {
            copyBounded(source, staging.resolve(name));
        }
    }

    private static void download(String url, String hash, Path target) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (var input = new DigestInputStream(open(url), digest)) {
            copyBounded(input, target);
        }
        if (!HexFormat.of().formatHex(digest.digest()).equals(hash)) {
            throw new IOException("SHA-256 verification failed for " + url);
        }
    }

    private static InputStream open(String url) throws IOException {
        var connection = URI.create(url).toURL().openConnection();
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(20_000);
        connection.setRequestProperty("User-Agent", "YourMusic");
        return connection.getInputStream();
    }

    private static void copyBounded(InputStream input, Path target) throws IOException {
        long remaining = MAX_DOWNLOAD_BYTES;
        long start = System.nanoTime();
        try (var output = Files.newOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            for (int count; (count = input.read(buffer)) != -1; ) {
                remaining -= count;
                if (remaining < 0 || Thread.currentThread().isInterrupted()
                        || System.nanoTime() - start > TimeUnit.MINUTES.toNanos(5)) {
                    throw new IOException("Media tool installation interrupted or exceeded its limits");
                }
                output.write(buffer, 0, count);
            }
        }
    }

    private record Release(String ytDlp, String ytDlpHash, String ffmpeg, String deno, String denoHash) {}

    private static final Release WINDOWS_X64 = new Release(
            "yt-dlp.exe", "622ed48023cac1daa52a3bf3a6ac38f03514de214b5f0fa069389fd0f6d17e5c",
            "ffmpeg-master-latest-win64-gpl.zip",
            "deno-x86_64-pc-windows-msvc.zip", "6b26d272c2107ca63474c5702c824132a4a3e4469463edf0f327b9b5a5f5f854");
    private static final Release WINDOWS_ARM = new Release(
            "yt-dlp_arm64.exe", "9bb324203d02970b70dab6c9f6a48bd5ff185db7859d562cdacd1dc655ccb72a",
            "ffmpeg-master-latest-winarm64-gpl.zip",
            "deno-aarch64-pc-windows-msvc.zip", "8af2f9445ca3c83d7e26b09515e7ec64323a869040b313428ed9b1b165cdcc24");
    private static final Release LINUX_X64 = new Release(
            "yt-dlp_linux", "249ddb058234276bc449b9cd9492aad9f133bda5923c61a9e39983ae114ef17d",
            "ffmpeg-master-latest-linux64-gpl.tar.xz",
            "deno-x86_64-unknown-linux-gnu.zip", "a7c9d5c1f93bfaabe03c3c0583a8c88caf695db3cec4dea2938440038609f225");
    private static final Release LINUX_ARM = new Release(
            "yt-dlp_linux_aarch64", "fb847a2e4a9ddc8cf5fcfb4bb7f42ba8969ecf72068def0278074f9d300bd13c",
            "ffmpeg-master-latest-linuxarm64-gpl.tar.xz",
            "deno-aarch64-unknown-linux-gnu.zip", "ad4031b16b193997cd40d2bf68c9af8b5148e0f39c1e975cfbb6d60ecec19496");
}
