package bro.maks.musicplugin.object;

import java.net.URI;

import org.jetbrains.annotations.NotNull;

public interface S3EndpointProvider {

    @NotNull
    URI endpointOverride();

    @NotNull
    String region();

    @NotNull
    URI getPublicURL(@NotNull String bucketName, @NotNull String key);
}
