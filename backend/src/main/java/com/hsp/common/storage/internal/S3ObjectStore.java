package com.hsp.common.storage.internal;

import com.hsp.common.storage.FilePolicy;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

/** {@link ObjectStore} on any S3-compatible server (ADR-004, ADR-017). One private bucket; the keys come from {@link StorageProperties}. */
@Component
public class S3ObjectStore implements ObjectStore {

    private final String bucket;
    private final S3Client client;

    public S3ObjectStore(StorageProperties properties) {
        this.bucket = properties.bucket();
        this.client = properties.isComplete() ? StorageConfig.signed(properties) : null;
    }

    @Override
    public void put(String key, byte[] bytes, String contentType) {
        call(s3 -> s3.putObject(r -> r.bucket(bucket).key(key).contentType(contentType), RequestBody.fromBytes(bytes)));
    }

    @Override
    public Optional<byte[]> get(String key) {
        return call(s3 -> {
            try (ResponseInputStream<GetObjectResponse> in = s3.getObject(r -> r.bucket(bucket).key(key))) {
                Long length = in.response().contentLength();
                if (length == null || length > FilePolicy.HARD_MAX_BYTES) {
                    in.abort();
                    throw new ObjectStoreException("the object is larger than any file can be");
                }
                return Optional.of(in.readNBytes(FilePolicy.HARD_MAX_BYTES));
            } catch (AwsServiceException e) {
                // a missing bucket is a wrong setting, not a missing file
                if (e.statusCode() == 404 && !"NoSuchBucket".equals(codeOf(e))) {
                    return Optional.empty();
                }
                throw e;
            } catch (java.io.IOException e) {
                throw new ObjectStoreException("the storage stopped answering (" + e.getClass().getSimpleName() + ")");
            }
        });
    }

    @Override
    public void delete(String key) {
        call(s3 -> s3.deleteObject(r -> r.bucket(bucket).key(key)));
    }

    @Override
    public boolean exists(String key) {
        return call(s3 -> {
            try {
                s3.headObject(r -> r.bucket(bucket).key(key));
                return true;
            } catch (AwsServiceException e) {
                if (e.statusCode() == 404) {
                    return false;
                }
                throw e;
            }
        });
    }

    private <T> T call(Function<S3Client, T> action) {
        if (client == null) {
            throw new ObjectStoreException("the storage is not set up");
        }
        try {
            return action.apply(client);
        } catch (AwsServiceException e) {
            throw new ObjectStoreException("the storage answered " + e.statusCode() + " " + codeOf(e));
        } catch (SdkException e) {
            throw new ObjectStoreException("the storage does not answer (" + e.getClass().getSimpleName() + ")");
        }
    }

    static String codeOf(AwsServiceException e) {
        return e.awsErrorDetails() == null ? "" : String.valueOf(e.awsErrorDetails().errorCode());
    }

    @PreDestroy
    void close() {
        if (client != null) {
            client.close();
        }
    }
}
