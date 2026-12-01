package kz.gymbooking;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import kz.gymbooking.repository.TrainingRepository;
import kz.gymbooking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class StubApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository users;

    @Autowired
    private TrainingRepository training;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void classesAreListed() throws Exception {
        mvc.perform(get("/classes"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("total: 4")))
                .andExpect(content().string(containsString("Morning Yoga")));
    }

    @Test
    void bookingFreeClass() throws Exception {
        book("{\"classId\":43}").andExpect(status().isCreated());
    }

    @Test
    void bookingErrors() throws Exception {
        book("{\"classId\":42}").andExpect(status().isConflict())
                .andExpect(content().string(containsString("code: ALREADY_BOOKED")));
        book("{\"classId\":44}").andExpect(status().isConflict())
                .andExpect(content().string(containsString("code: CLASS_FULL")));
        book("{}").andExpect(status().isUnprocessableContent());
    }

    @Test
    void checkInDenied() throws Exception {
        mvc.perform(post("/access/check-in").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"expired\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("reason: TOKEN_EXPIRED")));
    }

    @Test
    void trainingCatalogCanBeFilteredByMuscleGroup() throws Exception {
        long chestId = training.findMuscleGroups().stream()
                .filter(group -> group.name().equals("Chest"))
                .findFirst()
                .orElseThrow()
                .id();

        mvc.perform(get("/muscle-groups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("Chest")));
        mvc.perform(get("/exercises").param("muscleGroupId", Long.toString(chestId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("Bench Press")))
                .andExpect(jsonPath("$[*].muscleGroups[*].name", hasItem("Chest")))
                .andExpect(jsonPath("$[*].muscleGroups[*].role", hasItem("PRIMARY")));
    }

    @Test
    void demoTrainingChartReturnsSeededData() throws Exception {
        mvc.perform(get("/demo/training-chart").param("interval", "WEEK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThan(0)))
                .andExpect(jsonPath("$[0].periodStart").exists())
                .andExpect(jsonPath("$[0].totalReps", greaterThan(0)));
    }

    @Test
    void demoTrainingChartRejectsReversedDateRange() throws Exception {
        mvc.perform(get("/demo/training-chart")
                        .param("from", "2026-11-27")
                        .param("to", "2026-11-01"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("'from' must be on or before 'to'")));
    }

    @Test
    @Transactional
    void workoutPlansAndSessionsStoreTheirTrainingDetails() {
        var client = users.create("Plan Client", "plan-client-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        var trainer = users.create("Plan Trainer", "plan-trainer-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "TRAINER");
        long exerciseId = training.findExercises(null).getFirst().id();

        long personalPlanId = jdbc.queryForObject("""
                INSERT INTO workout_plans (created_by_user_id, user_id, name)
                VALUES (?, ?, 'Personal plan')
                RETURNING id
                """, Long.class, client.id(), client.id());
        long assignedPlanId = jdbc.queryForObject("""
                INSERT INTO workout_plans (created_by_user_id, user_id, name)
                VALUES (?, ?, 'Trainer plan')
                RETURNING id
                """, Long.class, trainer.id(), client.id());
        jdbc.update("""
                INSERT INTO workout_plan_exercises
                    (plan_id, exercise_id, position, target_sets, target_reps, target_weight_kg)
                VALUES (?, ?, 1, 3, 10, 20.00)
                """, assignedPlanId, exerciseId);

        OffsetDateTime startedAt = OffsetDateTime.now(ZoneOffset.UTC);
        long sessionId = jdbc.queryForObject("""
                INSERT INTO workout_sessions
                    (user_id, plan_id, started_at, duration_min, status, completed_at, notes)
                VALUES (?, ?, ?, 40, 'COMPLETED', ?, 'Felt good')
                RETURNING id
                """, Long.class, client.id(), assignedPlanId, startedAt, startedAt.plusMinutes(40));
        jdbc.update("""
                INSERT INTO workout_exercises (workout_id, exercise_id, sets_count, reps_per_set, weight_kg)
                VALUES (?, ?, 3, 10, 20.00)
                """, sessionId, exerciseId);

        assertEquals(Boolean.TRUE, jdbc.queryForObject("""
                SELECT created_by_user_id = ? AND user_id = ?
                FROM workout_plans WHERE id = ?
                """, Boolean.class, trainer.id(), client.id(), assignedPlanId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM workout_plan_exercises
                WHERE plan_id = ? AND position = 1 AND target_sets = 3 AND target_reps = 10
                """, Integer.class, assignedPlanId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM workout_sessions
                WHERE id = ? AND plan_id = ? AND status = 'COMPLETED'
                  AND completed_at IS NOT NULL AND notes = 'Felt good'
                """, Integer.class, sessionId, assignedPlanId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM workout_exercises
                WHERE workout_id = ? AND exercise_id = ? AND sets_count = 3
                """, Integer.class, sessionId, exerciseId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM workout_plans
                WHERE id = ? AND created_by_user_id = user_id
                """, Integer.class, personalPlanId));
    }

    @Test
    @Transactional
    void userTrainingContextContainsOnlyPlansAndSessionsForThatAccount() {
        var client = users.create("Context Client", "context-client-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        var trainer = users.create("Context Trainer", "context-trainer-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "TRAINER");
        var otherClient = users.create("Other Client", "other-client-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        long exerciseId = training.findExercises(null).getFirst().id();

        long clientPlanId = jdbc.queryForObject("""
                INSERT INTO workout_plans (created_by_user_id, user_id, name)
                VALUES (?, ?, 'Client plan')
                RETURNING id
                """, Long.class, trainer.id(), client.id());
        long otherPlanId = jdbc.queryForObject("""
                INSERT INTO workout_plans (created_by_user_id, user_id, name)
                VALUES (?, ?, 'Other plan')
                RETURNING id
                """, Long.class, otherClient.id(), otherClient.id());
        jdbc.update("""
                INSERT INTO workout_plan_exercises
                    (plan_id, exercise_id, position, target_sets, target_reps, target_weight_kg)
                VALUES (?, ?, 1, 3, 10, 20.00)
                """, clientPlanId, exerciseId);

        OffsetDateTime startedAt = OffsetDateTime.now(ZoneOffset.UTC);
        long sessionId = jdbc.queryForObject("""
                INSERT INTO workout_sessions (user_id, plan_id, started_at, duration_min, status, notes)
                VALUES (?, ?, ?, 40, 'IN_PROGRESS', 'Training context note')
                RETURNING id
                """, Long.class, client.id(), clientPlanId, startedAt);
        jdbc.update("""
                INSERT INTO workout_exercises (workout_id, exercise_id, sets_count, reps_per_set, weight_kg)
                VALUES (?, ?, 3, 10, 20.00)
                """, sessionId, exerciseId);

        var context = training.findUserTrainingContext(client.id()).orElseThrow();

        assertEquals(client.id(), context.userId());
        assertEquals(1, context.plans().size());
        assertEquals(clientPlanId, context.plans().getFirst().id());
        assertEquals(trainer.id(), context.plans().getFirst().createdByUserId());
        assertEquals(1, context.plans().getFirst().exercises().size());
        assertEquals(1, context.sessions().size());
        assertEquals(sessionId, context.sessions().getFirst().id());
        assertEquals(clientPlanId, context.sessions().getFirst().planId());
        assertEquals("Training context note", context.sessions().getFirst().notes());
        assertEquals(1, context.sessions().getFirst().exercises().size());
        assertEquals(otherPlanId, training.findUserTrainingContext(otherClient.id())
                .orElseThrow().plans().getFirst().id());
        assertFalse(training.findUserTrainingContext(Long.MAX_VALUE).isPresent());
    }

    @Test
    @Transactional
    void workoutSessionCannotReferenceAnotherUsersPlan() {
        var client = users.create("Owner Client", "owner-client-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        var otherClient = users.create("Different Client", "different-client-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        long otherPlanId = jdbc.queryForObject("""
                INSERT INTO workout_plans (created_by_user_id, user_id, name)
                VALUES (?, ?, 'Private plan')
                RETURNING id
                """, Long.class, otherClient.id(), otherClient.id());

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.queryForObject("""
                INSERT INTO workout_sessions (user_id, plan_id, started_at, duration_min)
                VALUES (?, ?, ?, 30)
                RETURNING id
                """, Long.class, client.id(), otherPlanId, OffsetDateTime.now(ZoneOffset.UTC)));
    }

    @Test
    @Transactional
    void classAssignmentRequiresTrainerRole() throws Exception {
        var client = users.create("Test Client", "client-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        String startTime = OffsetDateTime.now(ZoneOffset.UTC).plusDays(2).toString();
        String classRequest = "{\"name\":\"Test yoga\",\"type\":\"yoga\",\"trainerId\":" + client.id()
                + ",\"startTime\":\"" + startTime + "\",\"durationMin\":45,\"room\":\"Test room\","
                + "\"capacity\":8}";

        mvc.perform(post("/classes").contentType(MediaType.APPLICATION_JSON).content(classRequest))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("INVALID_STATE")));

        users.updateRole(client.id(), "TRAINER");

        mvc.perform(post("/classes").contentType(MediaType.APPLICATION_JSON).content(classRequest))
                .andExpect(status().isCreated());
    }

    private ResultActions book(String json) throws Exception {
        return mvc.perform(post("/bookings").contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
