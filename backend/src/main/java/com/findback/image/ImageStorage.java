package com.findback.image;

import java.util.Optional;

/** Where processed photos live. Implementations: local filesystem (dev) or PostgreSQL (free hosting). */
public interface ImageStorage {

    record StoredImage(byte[] data, String contentType) {}

    void store(String key, byte[] data, String contentType);

    Optional<StoredImage> load(String key);

    void delete(String key);
}
