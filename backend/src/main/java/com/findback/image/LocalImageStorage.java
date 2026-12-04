package com.findback.image;

import com.findback.config.FindBackProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "findback.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalImageStorage implements ImageStorage {

    private static final Pattern SAFE_KEY = Pattern.compile("[a-f0-9-]{36}\\.jpg");

    private final Path root;

    public LocalImageStorage(FindBackProperties properties) {
        this.root = Path.of(properties.storage().localDir()).toAbsolutePath().normalize();
    }

    @Override
    public void store(String key, byte[] data, String contentType) {
        try {
            Files.createDirectories(root);
            Files.write(resolve(key), data);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store image", e);
        }
    }

    @Override
    public Optional<StoredImage> load(String key) {
        Path path = resolve(key);
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        try {
            return Optional.of(new StoredImage(Files.readAllBytes(path), "image/jpeg"));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read image", e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not delete image", e);
        }
    }

    /** Keys are server-generated UUIDs; anything else is rejected to rule out path traversal. */
    private Path resolve(String key) {
        if (!SAFE_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid image key");
        }
        return root.resolve(key);
    }
}
