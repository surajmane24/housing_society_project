package com.hsp.common.storage.internal;

/** The storage did not do what it was asked. The message has only the kind of failure (never a key, an address or a secret). */
public class ObjectStoreException extends RuntimeException {

    public ObjectStoreException(String message) {
        super(message);
    }
}
