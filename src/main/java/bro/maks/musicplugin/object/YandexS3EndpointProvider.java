package bro.maks.musicplugin.object;

import java.net.URI;
import java.util.Objects;

import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

public class YandexS3EndpointProvider implements S3EndpointProvider {

    private final URI endpoint;
    private final String region;

    private static final String PUBLIC_URL_TEMPLATE = "https://storage.yandexcloud.net/%s/%s";

    public YandexS3EndpointProvider(@NotNull URI endpoint, @NotNull String region) {
        this.endpoint = Objects.requireNonNull(endpoint);
        this.region = Objects.requireNonNull(region);
    }

    @Override
    public @NonNull URI endpointOverride() {
        return endpoint;
    }

    @Override
    public @NonNull String region() {
        return region;
    }

    @Override
    public @NotNull URI getPublicURL(@NotNull String bucketName, @NotNull String key) {
        Objects.requireNonNull(bucketName);
        Objects.requireNonNull(key);
        return URI.create(PUBLIC_URL_TEMPLATE.formatted(bucketName, key));
    }
}
