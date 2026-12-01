package kz.gymbooking.support;

import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL container for the whole test run (stopped by Ryuk on JVM exit). */
final class SharedPostgres {

    static final PostgreSQLContainer CONTAINER = new PostgreSQLContainer("postgres:17-alpine");

    static {
        CONTAINER.start();
    }

    private SharedPostgres() {
    }
}
