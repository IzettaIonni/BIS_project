package kz.gymbooking.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.StreamUtils;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Runs the real dev profile (Flyway migrations plus seed) against its own container: DatabaseTest truncates the
 * shared one, which would erase seed rows that Flyway does not re-apply.
 */
@SpringBootTest(properties = "app.jobs.enabled=false")
@ActiveProfiles("dev")
class DevSeedIT {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper objectMapper;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(SecurityMockMvcConfigurers.springSecurity()).build();
    }

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asString();
    }

    @Test
    void seedLoginWorks() throws Exception {
        login("client@gym.kz");
        login("admin@gym.kz");
    }

    @Test
    void scheduleHasUpcomingClasses() throws Exception {
        mvc.perform(get("/classes").param("from", java.time.OffsetDateTime.now().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void demoClientHasHistory() throws Exception {
        String token = login("client@gym.kz");
        mvc.perform(get("/users/me/bookings").param("limit", "100").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty());
        String metrics = mvc.perform(get("/users/me/metrics").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode list = objectMapper.readTree(metrics);
        assertThat(list.size()).isGreaterThan(100);
    }

    @Test
    void seedIsConsistent() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM visits v JOIN bookings b ON b.id = v.booking_id "
                + "WHERE b.status = 'ATTENDED'", Long.class))
                .isEqualTo(jdbc.queryForObject("SELECT count(*) FROM bookings WHERE status = 'ATTENDED'", Long.class))
                .isPositive();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM memberships m JOIN users u ON u.id = m.client_id "
                + "WHERE u.email = 'client@gym.kz' AND m.status = 'ACTIVE' AND current_date BETWEEN m.start_date "
                + "AND m.end_date", Long.class)).isEqualTo(1);
    }

    @Test
    void seedMetricsHaveNoDuplicatesAndStayInProfile() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM (SELECT 1 FROM metrics GROUP BY user_id, device_id, "
                + "type, recorded_at HAVING count(*) > 1) d", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM metrics WHERE type = 'HEART_RATE' "
                + "AND (value < 50 OR value > 165)", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM metrics m JOIN bookings b ON b.client_id = m.user_id "
                + "JOIN gym_classes c ON c.id = b.class_id WHERE b.status = 'ATTENDED' AND m.type = 'HEART_RATE' "
                + "AND m.recorded_at = c.start_time", Long.class)).isPositive();
    }

    @Test
    void seedIsIdempotent() throws Exception {
        Long users = jdbc.queryForObject("SELECT count(*) FROM users", Long.class);
        Long metrics = jdbc.queryForObject("SELECT count(*) FROM metrics", Long.class);
        String sql = StreamUtils.copyToString(new ClassPathResource("db/seed/R__seed.sql").getInputStream(),
                StandardCharsets.UTF_8);
        jdbc.execute(sql);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users", Long.class)).isEqualTo(users);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM metrics", Long.class)).isEqualTo(metrics);
    }
}
