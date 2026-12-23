package com.doghood.attachments.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Private S3-compatible object storage. Objects are never public: the only read
 * path is a short-lived presigned URL generated after an owner check.
 * The bucket is created lazily on first upload, so contexts that never upload
 * (health check, auth-only tests) do not require a running object store.
 */
@Service
public class S3StorageService {

    private static final Logger log = LoggerFactory.getLogger(S3StorageService.class);
    private static final int TRANSIENT_ATTEMPTS = 3;

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;
    private final Duration signedUrlTtl;
    private final AtomicBoolean bucketReady = new AtomicBoolean(false);

    public record PresignedDownload(String url, Instant expiresAt) {
    }

    public S3StorageService(
            S3Client client,
            S3Presigner presigner,
            StorageProperties properties
    ) {
        this.client = client;
        this.presigner = presigner;
        this.bucket = properties.bucket();
        this.signedUrlTtl = properties.signedUrlTtl();
    }

    public void put(String key, byte[] content, String contentType) {
        ensureBucket();
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .contentLength((long) content.length)
                .build();
        // PUT is idempotent for a unique key; retry transient transport failures.
        withTransientRetry(() -> {
            client.putObject(request, RequestBody.fromBytes(content));
            return null;
        });
    }

    public PresignedDownload presignGet(String key) {
        return presignGet(key, signedUrlTtl);
    }

    public PresignedDownload presignGet(String key, Duration ttl) {
        GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(builder -> builder.bucket(bucket).key(key))
                .build();
        PresignedGetObjectRequest presigned = presigner.presignGetObject(request);
        return new PresignedDownload(presigned.url().toString(), presigned.expiration());
    }

    public void deleteQuietly(String key) {
        try {
            withTransientRetry(() -> {
                client.deleteObject(builder -> builder.bucket(bucket).key(key));
                return null;
            });
        } catch (RuntimeException exception) {
            // Storage keys are random identifiers; do not log object contents or request data.
            log.warn("Failed to delete a private attachment object from storage");
        }
    }

    private void ensureBucket() {
        if (bucketReady.get()) {
            return;
        }
        synchronized (bucketReady) {
            if (bucketReady.get()) {
                return;
            }
            withTransientRetry(() -> {
                try {
                    client.headBucket(builder -> builder.bucket(bucket));
                } catch (S3Exception exception) {
                    if (exception.statusCode() != 404) {
                        throw exception;
                    }
                    try {
                        client.createBucket(builder -> builder.bucket(bucket));
                    } catch (S3Exception createException) {
                        if (createException.statusCode() != 409) {
                            throw createException;
                        }
                    }
                }
                return null;
            });
            bucketReady.set(true);
        }
    }

    private static <T> T withTransientRetry(Supplier<T> action) {
        SdkException lastFailure = null;
        for (int attempt = 1; attempt <= TRANSIENT_ATTEMPTS; attempt++) {
            try {
                return action.get();
            } catch (SdkException exception) {
                lastFailure = exception;
                if (attempt == TRANSIENT_ATTEMPTS) {
                    break;
                }
                try {
                    Thread.sleep(100L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        throw lastFailure;
    }
}
