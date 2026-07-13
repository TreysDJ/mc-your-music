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
                                @NotNull String bucketName,
                                @NotNull String accessKeyId,
                                @NotNull String secretAccessKey) {
        this.endpointProvider = Objects.requireNonNull(endpointProvider);
        this.bucketName = Objects.requireNonNull(bucketName);


        AwsBasicCredentials credentials = AwsBasicCredentials.create(
                accessKeyId,
                secretAccessKey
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
