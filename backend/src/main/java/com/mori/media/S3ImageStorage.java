package com.mori.media;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** Stores images in an S3-compatible bucket (AWS S3, Cloudflare R2, MinIO). Created only when mori.media.enabled. */
@Component
@ConditionalOnProperty(prefix = "mori.media", name = "enabled", havingValue = "true")
public class S3ImageStorage implements ImageStorage {

    private final S3Client client;
    private final String bucket;

    public S3ImageStorage(MediaProperties props) {
        require(props.bucket(), "MEDIA_S3_BUCKET");
        require(props.accessKey(), "MEDIA_S3_ACCESS_KEY");
        require(props.secretKey(), "MEDIA_S3_SECRET_KEY");
        require(props.publicBaseUrl(), "MEDIA_PUBLIC_BASE_URL");
        this.bucket = props.bucket();
        var builder = S3Client.builder()
                .region(Region.of(props.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(props.accessKey(), props.secretKey())))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(props.pathStyle()).build());
        if (props.endpoint() != null && !props.endpoint().isBlank()) {
            builder.endpointOverride(URI.create(props.endpoint()));
        }
        this.client = builder.build();
    }

    private static void require(String value, String envName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("MEDIA_ENABLED=true but " + envName + " is not set");
        }
    }

    @Override
    public void put(String key, String contentType, byte[] data) {
        client.putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType(contentType)
                        .cacheControl("public, max-age=31536000, immutable")
                        .build(),
                RequestBody.fromBytes(data));
    }

    @PreDestroy
    void close() {
        client.close();
    }
}
