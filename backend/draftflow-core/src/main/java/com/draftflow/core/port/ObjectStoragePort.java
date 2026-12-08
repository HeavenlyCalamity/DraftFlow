package com.draftflow.core.port;

import java.util.Optional;

/**
 * Port for generating presigned object-storage URLs without coupling core to S3 SDKs.
 */
public interface ObjectStoragePort {

    boolean isConfigured();

    Optional<String> generatePresignedUploadUrl(String storageKey, String contentType);

    Optional<String> generatePresignedDownloadUrl(String storageKey);
}
