package com.draftflow.storage;

import com.draftflow.core.port.ObjectStoragePort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@EnableConfigurationProperties(StorageProperties.class)
@ConditionalOnMissingBean(S3ObjectStorageService.class)
public class NoOpObjectStorageService implements ObjectStoragePort {

    @Override
    public boolean isConfigured() {
        return false;
    }

    @Override
    public Optional<String> generatePresignedUploadUrl(String storageKey, String contentType) {
        return Optional.empty();
    }

    @Override
    public Optional<String> generatePresignedDownloadUrl(String storageKey) {
        return Optional.empty();
    }
}
