package kz.gymbooking.support;

import kz.gymbooking.repository.BookingRepository;
import kz.gymbooking.repository.GymClassRepository;
import kz.gymbooking.repository.MetricRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "app.jobs.enabled=false")
public abstract class DatabaseTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = SharedPostgres.CONTAINER;

    // TODO(db): Task 3 removes these placeholders once the remaining repositories are Spring Data repositories
    // (they have no implementation yet, so the context cannot start without them).
    @MockitoBean GymClassRepository classes;
    @MockitoBean BookingRepository bookings;
    @MockitoBean MetricRepository metrics;

    @Autowired protected JdbcTemplate jdbc;

    @BeforeEach
    void truncateAll() {
        var tables = jdbc.queryForList(
                "SELECT quote_ident(tablename) FROM pg_tables "
                        + "WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history'",
                String.class);
        if (!tables.isEmpty()) {
            jdbc.execute("TRUNCATE " + String.join(", ", tables) + " RESTART IDENTITY CASCADE");
        }
    }
}
