package com.findback.support;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Provides one real PostgreSQL 17 server for the whole test run.
 *
 * <ul>
 *   <li>When Docker is available (CI, most dev machines) it starts a Testcontainers {@code postgres:17-alpine}.</li>
 *   <li>Otherwise it falls back to zonky embedded-postgres, which runs the genuine PostgreSQL 17 binaries
 *       as a local process. Force a mode with {@code FINDBACK_TEST_DB=docker|embedded}.</li>
 * </ul>
 * Either way the tests exercise real PostgreSQL behaviour (partial indexes, locking, full-text search),
 * never an in-memory substitute.
 */
public final class TestDatabase {

    private static final Logger log = LoggerFactory.getLogger(TestDatabase.class);

    public record Connection(String url, String username, String password, String engine) {}

    private static Connection connection;

    private TestDatabase() {}

    public static synchronized Connection get() {
        if (connection == null) {
            connection = start();
            log.warn("Integration tests are using PostgreSQL via {}", connection.engine());
        }
        return connection;
    }

    private static Connection start() {
        String mode = System.getenv().getOrDefault("FINDBACK_TEST_DB", "auto");
        if (!"embedded".equals(mode) && ("docker".equals(mode) || dockerLooksAvailable())) {
            PostgreSQLContainer container = new PostgreSQLContainer("postgres:17-alpine");
            container.start();
            return new Connection(container.getJdbcUrl(), container.getUsername(), container.getPassword(),
                    "Testcontainers (postgres:17-alpine)");
        }
        try {
            EmbeddedPostgres postgres = EmbeddedPostgres.builder().start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    postgres.close();
                } catch (IOException ignored) {
                    // best effort on shutdown
                }
            }));
            return new Connection(postgres.getJdbcUrl("postgres", "postgres"), "postgres", "postgres",
                    "embedded PostgreSQL 17 binaries (zonky)");
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
        }
    }

    /** Cheap pre-check so machines without Docker skip Testcontainers' slower discovery. */
    private static boolean dockerLooksAvailable() {
        boolean hint = System.getenv("DOCKER_HOST") != null
                || Files.exists(Path.of("/var/run/docker.sock"))
                || new File("\\\\.\\pipe\\docker_engine").exists();
        if (!hint) {
            return false;
        }
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
