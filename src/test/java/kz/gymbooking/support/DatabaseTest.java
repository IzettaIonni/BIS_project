package kz.gymbooking.support;

import kz.gymbooking.repository.BookingRepository;
import kz.gymbooking.repository.DeviceRepository;
import kz.gymbooking.repository.GymClassRepository;
import kz.gymbooking.repository.MembershipPlanRepository;
import kz.gymbooking.repository.MembershipRepository;
import kz.gymbooking.repository.MetricRepository;
import kz.gymbooking.repository.RefreshTokenRepository;
import kz.gymbooking.repository.TrainerRepository;
import kz.gymbooking.repository.UsedQrNonceRepository;
import kz.gymbooking.repository.UserRepository;
import kz.gymbooking.repository.VisitRepository;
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

    // TODO(db): remove these placeholders as the repository interfaces become Spring Data repositories
    // (they have no implementation yet, so the context cannot start without them).
    @MockitoBean UserRepository users;
    @MockitoBean TrainerRepository trainers;
    @MockitoBean GymClassRepository classes;
    @MockitoBean BookingRepository bookings;
    @MockitoBean MembershipPlanRepository plans;
    @MockitoBean MembershipRepository memberships;
    @MockitoBean VisitRepository visits;
    @MockitoBean DeviceRepository devices;
    @MockitoBean MetricRepository metrics;
    @MockitoBean RefreshTokenRepository refreshTokens;
    @MockitoBean UsedQrNonceRepository usedNonces;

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
