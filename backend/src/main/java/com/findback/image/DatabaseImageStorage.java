package com.findback.image;

import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Stores images as BYTEA in PostgreSQL. Free hosting tiers usually have ephemeral disks, so keeping
 * the (small, re-encoded) photos in the database avoids needing a separate paid object store.
 */
@Component
@ConditionalOnProperty(name = "findback.storage.type", havingValue = "database")
public class DatabaseImageStorage implements ImageStorage {

    private final JdbcTemplate jdbc;

    public DatabaseImageStorage(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void store(String key, byte[] data, String contentType) {
        jdbc.update("INSERT INTO stored_images (key, content_type, data) VALUES (?, ?, ?)", key, contentType, data);
    }

    @Override
    public Optional<StoredImage> load(String key) {
        return jdbc.query("SELECT data, content_type FROM stored_images WHERE key = ?",
                rs -> rs.next() ? Optional.of(new StoredImage(rs.getBytes(1), rs.getString(2))) : Optional.empty(),
                key);
    }

    @Override
    public void delete(String key) {
        jdbc.update("DELETE FROM stored_images WHERE key = ?", key);
    }
}
