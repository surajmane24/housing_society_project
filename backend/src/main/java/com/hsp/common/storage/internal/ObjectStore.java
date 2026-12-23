package com.hsp.common.storage.internal;

import java.util.Optional;

/**
 * The place where the bytes are (ADR-017 rule 2). Internal port: the file store talks only to this, never to S3 itself. Every method may
 * take up to the time limits of {@link StorageConfig}, so none is called while a database transaction is open. A storage that does not
 * answer, refuses or fails is an {@link ObjectStoreException}.
 */
public interface ObjectStore {

    void put(String key, byte[] bytes, String contentType);

    /** The bytes, or empty when there is no such object. An object over the hard limit of a file is refused without reading it. */
    Optional<byte[]> get(String key);

    /** Deletes the object; no error when it is not there. */
    void delete(String key);

    boolean exists(String key);
}
