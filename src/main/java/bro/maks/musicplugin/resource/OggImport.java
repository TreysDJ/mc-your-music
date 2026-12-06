package bro.maks.musicplugin.resource;

import org.gagravarr.ogg.OggFile;
import org.gagravarr.vorbis.VorbisFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

public record OggImport(Path file, int duration) {
    public static OggImport read(Path folder, String filename) {
        if (!filename.matches("[\\p{L}\\p{N}_. -]+\\.[oO][gG][gG]")) {
            throw new IllegalArgumentException("Expected a single .ogg filename from the YourMusic import directory");
        }
        Path file = folder.resolve(filename);
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 32L * 1024 * 1024) {
                throw new IOException("Missing OGG file or file exceeds 32 MiB: " + file);
            }
            try (var input = new BufferedInputStream(Files.newInputStream(file));
                 var vorbis = new VorbisFile(new OggFile(input))) {
                long samples = 0;
                for (var packet = vorbis.getNextAudioPacket(); packet != null; packet = vorbis.getNextAudioPacket()) {
                    samples = Math.max(samples, packet.getGranulePosition());
                }
                int rate = vorbis.getInfo().getSampleRate();
                if (samples <= 0 || rate <= 0) {
                    throw new IOException("Unable to read Ogg Vorbis duration");
                }
                return new OggImport(file, (int) Math.ceil((double) samples / rate));
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not import Ogg Vorbis file " + filename, e);
        }
    }
}
