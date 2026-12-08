package com.draftflow.storage;

import com.draftflow.core.port.ObjectStoragePort;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;

@Service
@EnableConfigurationProperties(StorageProperties.class)
@ConditionalOnProperty(prefix = "draftflow.storage", name = "enabled", havingValue = "true")
public class S3ObjectStorageService implements ObjectStoragePort {

    private final StorageProperties properties;
    private final S3Presigner presigner;

    public S3ObjectStorageService(StorageProperties properties) {
        this.properties = properties;
        S3Presigner.Builder builder = S3Presigner.builder()
                .region(Region.of(properties.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(properties.getAccessKey(), properties.getSecretKey())))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(properties.isPathStyleAccess())
                        .build());
        if (properties.getEndpoint() != null && !properties.getEndpoint().isBlank()) {
            builder.endpointOverride(URI.create(properties.getEndpoint()));
        }
        this.presigner = builder.build();
    }

    @Override
    public boolean isConfigured() {
        return properties.getBucket() != null && !properties.getBucket().isBlank();
    }

    @Override
    public Optional<String> generatePresignedUploadUrl(String storageKey, String contentType) {
        PutObjectRequest objectRequest = PutObjectRequest.builder()
                .bucket(properties.getBucket())
                .key(storageKey)
                .contentType(contentType)
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(properties.getPresignTtlMinutes()))
                .putObjectRequest(objectRequest)
                .build();

        return Optional.of(presigner.presignPutObject(presignRequest).url().toString());
    }

    @Override
    public Optional<String> generatePresignedDownloadUrl(String storageKey) {
        GetObjectRequest objectRequest = GetObjectRequest.builder()
                .bucket(properties.getBucket())
                .key(storageKey)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(properties.getPresignTtlMinutes()))
                .getObjectRequest(objectRequest)
                .build();

        return Optional.of(presigner.presignGetObject(presignRequest).url().toString());
    }

    @PreDestroy
    void close() {
        presigner.close();
    }
}
