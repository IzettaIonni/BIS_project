package kz.gymbooking.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

import kz.gymbooking.domain.Device;
import kz.gymbooking.domain.GymClass;
import kz.gymbooking.domain.Metric;
import kz.gymbooking.domain.MetricType;
import org.junit.jupiter.api.Test;

class StubMetricGeneratorTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Almaty");

    private final StubMetricGenerator generator = new StubMetricGenerator(new SplittableRandom(42));

    private Device device() {
        Device d = new Device();
        d.setId(1L);
        d.setUserId(2L);
        return d;
    }

    private GymClass clazz(Instant start, int minutes) {
        GymClass c = new GymClass();
        c.setStartTime(start);
        c.setDurationMin(minutes);
        return c;
    }

    private List<Metric> of(List<Metric> all, MetricType type) {
        return all.stream().filter(m -> m.getType() == type).toList();
    }

    @Test
    void night_lowHeartRate_fewSteps() {
        // Almaty is UTC+5: 2030-01-10T00:00 local .. 2030-01-10T07:00 local
        Instant from = Instant.parse("2030-01-09T18:00:00Z");
        Instant to = Instant.parse("2030-01-10T02:00:00Z");
        List<Metric> result = generator.generate(device(), from, to, List.of(), ZONE);

        List<Metric> night = result.stream()
                .filter(m -> ZonedDateTime.ofInstant(m.getRecordedAt(), ZONE).getHour() <= 6).toList();
        assertThat(of(night, MetricType.HEART_RATE)).hasSize(7)
                .allSatisfy(m -> assertThat(m.getValue()).isBetween(50.0, 65.0));
        assertThat(of(night, MetricType.STEPS)).hasSize(7)
                .allSatisfy(m -> assertThat(m.getValue()).isBetween(0.0, 50.0));
    }

    @Test
    void daytime_hourlyOnePerTypeInHalfOpenInterval() {
        Instant from = Instant.parse("2030-01-10T05:30:00Z"); // 10:30 local
        Instant to = Instant.parse("2030-01-10T08:00:00Z");   // 13:00 local, inclusive
        List<Metric> result = generator.generate(device(), from, to, List.of(), ZONE);

        assertThat(result).hasSize(9);
        for (MetricType t : List.of(MetricType.HEART_RATE, MetricType.STEPS, MetricType.CALORIES)) {
            assertThat(of(result, t)).extracting(Metric::getRecordedAt).containsExactly(
                    Instant.parse("2030-01-10T06:00:00Z"), Instant.parse("2030-01-10T07:00:00Z"),
                    Instant.parse("2030-01-10T08:00:00Z"));
        }
        assertThat(of(result, MetricType.HEART_RATE)).allSatisfy(m -> assertThat(m.getValue()).isBetween(70.0, 100.0));
        assertThat(of(result, MetricType.STEPS)).allSatisfy(m -> assertThat(m.getValue()).isBetween(0.0, 1500.0));
        assertThat(of(result, MetricType.CALORIES)).allSatisfy(m -> assertThat(m.getValue()).isBetween(20.0, 150.0));
        assertThat(result).allSatisfy(m -> {
            assertThat(m.getUserId()).isEqualTo(2L);
            assertThat(m.getDeviceId()).isEqualTo(1L);
        });
    }

    @Test
    void insideAttendedClass_fiveMinutePoints_highHeartRate() {
        Instant start = Instant.parse("2030-01-10T07:00:00Z"); // 12:00 local
        Instant end = start.plusSeconds(3600);
        Instant from = Instant.parse("2030-01-10T05:00:00Z");
        Instant to = Instant.parse("2030-01-10T10:00:00Z");
        List<Metric> result = generator.generate(device(), from, to, List.of(clazz(start, 60)), ZONE);

        List<Metric> hr = of(result, MetricType.HEART_RATE).stream()
                .filter(m -> !m.getRecordedAt().isBefore(start) && m.getRecordedAt().isBefore(end)).toList();
        assertThat(hr).hasSize(12).allSatisfy(m -> assertThat(m.getValue()).isBetween(110.0, 165.0));
        List<Metric> cal = of(result, MetricType.CALORIES).stream()
                .filter(m -> !m.getRecordedAt().isBefore(start) && m.getRecordedAt().isBefore(end)).toList();
        assertThat(cal).hasSize(12).allSatisfy(m -> assertThat(m.getValue()).isBetween(10.0, 35.0));
        assertThat(cal).extracting(Metric::getRecordedAt)
                .containsExactlyElementsOf(hr.stream().map(Metric::getRecordedAt).toList());
    }

    @Test
    void outsideClasses_hourlyOnly_noDuplicates() {
        Instant start = Instant.parse("2030-01-10T07:00:00Z");
        Instant end = start.plusSeconds(3600);
        Instant from = Instant.parse("2030-01-10T05:00:00Z");
        Instant to = Instant.parse("2030-01-10T10:00:00Z");
        List<Metric> result = generator.generate(device(), from, to, List.of(clazz(start, 60)), ZONE);

        Set<String> seen = new HashSet<>();
        for (Metric m : result) {
            assertThat(seen.add(m.getType() + "@" + m.getRecordedAt())).as("duplicate %s", m.getRecordedAt()).isTrue();
            assertThat(m.getRecordedAt()).isAfter(from).isBeforeOrEqualTo(to);
            boolean inClass = !m.getRecordedAt().isBefore(start) && m.getRecordedAt().isBefore(end);
            if (!inClass) {
                assertThat(m.getRecordedAt().getEpochSecond() % 3600).isZero();
            }
        }
        // hourly 07:00 is replaced by the class point at the same instant; 08:00 (== end) stays hourly
        assertThat(of(result, MetricType.HEART_RATE)).extracting(Metric::getRecordedAt)
                .contains(end).doesNotHaveDuplicates();
    }

    @Test
    void classStartedBeforeFrom_onlyInWindowPointsEmitted() {
        Instant start = Instant.parse("2030-01-10T07:00:00Z");
        Instant from = Instant.parse("2030-01-10T07:30:00Z");
        Instant to = Instant.parse("2030-01-10T09:00:00Z");
        List<Metric> result = generator.generate(device(), from, to, List.of(clazz(start, 60)), ZONE);

        assertThat(of(result, MetricType.HEART_RATE)).extracting(Metric::getRecordedAt)
                .allSatisfy(t -> assertThat(t).isAfter(from))
                .contains(Instant.parse("2030-01-10T07:35:00Z"), Instant.parse("2030-01-10T07:55:00Z"))
                .doesNotContain(Instant.parse("2030-01-10T07:30:00Z"));
    }

    @Test
    void overlappingClasses_noDuplicateInstants() {
        Instant start = Instant.parse("2030-01-10T07:00:00Z");
        Instant from = Instant.parse("2030-01-10T05:00:00Z");
        Instant to = Instant.parse("2030-01-10T10:00:00Z");
        List<GymClass> classes = List.of(clazz(start, 60), clazz(start, 60), clazz(start.plusSeconds(1800), 60));
        List<Metric> result = generator.generate(device(), from, to, classes, ZONE);

        Set<String> seen = new HashSet<>();
        assertThat(result).allSatisfy(m ->
                assertThat(seen.add(m.getType() + "@" + m.getRecordedAt())).as("duplicate %s", m).isTrue());
        // union of 07:00..09:00 at 5-minute steps = 24 instants
        assertThat(of(result, MetricType.HEART_RATE).stream()
                .filter(m -> m.getRecordedAt().isBefore(Instant.parse("2030-01-10T08:30:00Z"))
                        && !m.getRecordedAt().isBefore(start))).hasSize(18);
    }
}
