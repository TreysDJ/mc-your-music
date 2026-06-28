package bro.maks.musicplugin.object;

import java.io.File;
import java.net.URI;
import java.util.Objects;

import org.jetbrains.annotations.NotNull;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

public class ObjectStorageService {

    private final S3EndpointProvider endpointProvider;
    private final String bucketName;
    private final S3Client s3Client;

    public ObjectStorageService(@NotNull S3EndpointProvider endpointProvider,
                                @NotNull String bucketName) {
        this.endpointProvider = Objects.requireNonNull(endpointProvider);
        this.bucketName = Objects.requireNonNull(bucketName);
        String AWS_ACCESS_KEY_ID = Objects.requireNonNull(System.getenv("AWS_ACCESS_KEY_ID"), "AWS_ACCESS_KEY_ID must be provided");
        String AWS_SECRET_ACCESS_KEY = Objects.requireNonNull(System.getenv("AWS_SECRET_ACCESS_KEY"), "AWS_SECRET_ACCESS_KEY must be provided");
        AwsBasicCredentials credentials = AwsBasicCredentials.create(
                AWS_ACCESS_KEY_ID,
                AWS_SECRET_ACCESS_KEY
        );
        this.s3Client = S3Client.builder()
                .credentialsProvider(StaticCredentialsProvider.create(credentials))
                .endpointOverride(endpointProvider.endpointOverride())
                .region(Region.of(endpointProvider.region()))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(false)
                        .build())
                .build();
    }

    public URI upload(@NotNull File file,
                      @NotNull String contentType,
                      @NotNull String key) {
        Objects.requireNonNull(file);

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(contentType)
                .build();
        s3Client.putObject(request, RequestBody.fromFile(file));

        return endpointProvider.getPublicURL(bucketName, key);
    }
}
