package bro.maks.musicplugin.resource;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class ResourcePackHasher {

    private ResourcePackHasher() {
    }

    public static byte[] sha1Bytes(Path zipPath) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");

            try (InputStream in = Files.newInputStream(zipPath)) {
                byte[] buffer = new byte[8192];
                int read;

                while ((read = in.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }

            return digest.digest();
        } catch (IOException e) {
            throw new RuntimeException("Failed to read resource pack zip: " + zipPath, e);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-1 is not available", e);
        }
    }

    public static String sha1Hex(Path zipPath) {
        byte[] hash = sha1Bytes(zipPath);

        StringBuilder sb = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            sb.append(String.format("%02x", b));
        }

        return sb.toString();
    }

    public static String sha1Hex(File zipFile) {
        return sha1Hex(zipFile.toPath());
    }
}
