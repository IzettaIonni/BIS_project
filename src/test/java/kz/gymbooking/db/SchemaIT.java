package kz.gymbooking.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import kz.gymbooking.support.DatabaseTest;
import org.junit.jupiter.api.Test;

class SchemaIT extends DatabaseTest {

    @Test
    void migrationsApplyAndEntitiesValidate() {
        List<String> versions = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success", String.class);
        assertThat(versions).contains("1");
    }

    @Test
    void exclusionConstraintsExist() {
        List<String> names = jdbc.queryForList(
                "SELECT conname FROM pg_constraint WHERE contype = 'x'", String.class);
        assertThat(names).contains("ex_classes_trainer_time", "ex_classes_room_time");
    }
}
