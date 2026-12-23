package com.mori.media;

/** Where uploaded images are kept. The only implementation is S3-compatible object storage. */
public interface ImageStorage {

    /** Stores the bytes under the key, overwriting nothing (keys are unique) and readable by the public. */
    void put(String key, String contentType, byte[] data);
}
