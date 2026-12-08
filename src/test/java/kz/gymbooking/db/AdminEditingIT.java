package kz.gymbooking.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

/** Admin edits on the real dev data: the exercise catalog and the trainer of a scheduled class. */
@SpringBootTest(properties = "app.jobs.enabled=false")
@ActiveProfiles("dev")
class AdminEditingIT {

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
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asString();
    }

    private long exerciseId(String name) {
        return jdbc.queryForObject("SELECT id FROM exercises WHERE name = ?", Long.class, name);
    }

    private long muscleGroupId(String name) {
        return jdbc.queryForObject("SELECT id FROM muscle_groups WHERE name = ?", Long.class, name);
    }

    @Test
    void adminEditsExercise_nameDescriptionAndMuscleGroups() throws Exception {
        long id = exerciseId("Lat Pulldown");
        long back = muscleGroupId("Back");
        long shoulders = muscleGroupId("Shoulders");
        String body = """
                {"name":"Wide Lat Pulldown","description":"Wide grip cable pull",
                 "muscleGroups":[{"muscleGroupId":%d,"role":"PRIMARY"},{"muscleGroupId":%d,"role":"SECONDARY"}]}
                """.formatted(back, shoulders);

        mvc.perform(put("/exercises/" + id).header("Authorization", login("admin@gym.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Wide Lat Pulldown"))
                .andExpect(jsonPath("$.description").value("Wide grip cable pull"))
                .andExpect(jsonPath("$.muscleGroups.length()").value(2));

        assertThat(jdbc.queryForObject(
                "SELECT role FROM exercise_muscle_groups WHERE exercise_id = ? AND muscle_group_id = ?",
                String.class, id, shoulders)).isEqualTo("SECONDARY");
        mvc.perform(get("/exercises")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + id + ")].name").value("Wide Lat Pulldown"));
    }

    @Test
    void exerciseEdit_rejectsWrongInput() throws Exception {
        String admin = login("admin@gym.kz");
        long id = exerciseId("Push-Up");
        long chest = muscleGroupId("Chest");

        // no PRIMARY group
        mvc.perform(put("/exercises/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Push-Up\",\"muscleGroups\":[{\"muscleGroupId\":" + chest
                                + ",\"role\":\"SECONDARY\"}]}"))
                .andExpect(status().isUnprocessableContent());
        // unknown muscle group
        mvc.perform(put("/exercises/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Push-Up\",\"muscleGroups\":[{\"muscleGroupId\":999999,\"role\":\"PRIMARY\"}]}"))
                .andExpect(status().isUnprocessableContent());
        // name of another exercise
        mvc.perform(put("/exercises/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bench Press\",\"muscleGroups\":[{\"muscleGroupId\":" + chest
                                + ",\"role\":\"PRIMARY\"}]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_EXISTS"));
        // missing exercise
        mvc.perform(put("/exercises/999999").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"muscleGroups\":[{\"muscleGroupId\":" + chest
                                + ",\"role\":\"PRIMARY\"}]}"))
                .andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT name FROM exercises WHERE id = ?", String.class, id))
                .isEqualTo("Push-Up");
    }

    @Test
    void onlyAdminEditsExercises() throws Exception {
        long id = exerciseId("Push-Up");
        String body = "{\"name\":\"Hacked\",\"muscleGroups\":[{\"muscleGroupId\":" + muscleGroupId("Chest")
                + ",\"role\":\"PRIMARY\"}]}";
        for (String email : new String[] {"staff@gym.kz", "client@gym.kz"}) {
            mvc.perform(put("/exercises/" + id).header("Authorization", login(email))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(put("/exercises/" + id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminChangesTrainerOfScheduledClass() throws Exception {
        // a future class whose trainer can be swapped for another one who is free at that time
        Long classId = jdbc.queryForObject("""
                SELECT c.id FROM gym_classes c
                WHERE c.status = 'SCHEDULED' AND c.start_time > now() + interval '1 day'
                  AND EXISTS (
                      SELECT 1 FROM trainers t WHERE t.id <> c.trainer_id AND NOT EXISTS (
                          SELECT 1 FROM gym_classes o WHERE o.trainer_id = t.id AND o.status <> 'CANCELLED'
                            AND o.start_time < c.end_time AND c.start_time < o.end_time))
                ORDER BY c.start_time LIMIT 1
                """, Long.class);
        Long newTrainer = jdbc.queryForObject("""
                SELECT t.id FROM trainers t, gym_classes c
                WHERE c.id = ? AND t.id <> c.trainer_id AND NOT EXISTS (
                    SELECT 1 FROM gym_classes o WHERE o.trainer_id = t.id AND o.status <> 'CANCELLED'
                      AND o.start_time < c.end_time AND c.start_time < o.end_time)
                ORDER BY t.id LIMIT 1
                """, Long.class, classId);

        mvc.perform(patch("/classes/" + classId).header("Authorization", login("staff@gym.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"trainerId\":" + newTrainer + "}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/classes/" + classId).header("Authorization", login("admin@gym.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"trainerId\":" + newTrainer + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainer.id").value(newTrainer));
        assertThat(jdbc.queryForObject("SELECT trainer_id FROM gym_classes WHERE id = ?", Long.class, classId))
                .isEqualTo(newTrainer);
    }
}
