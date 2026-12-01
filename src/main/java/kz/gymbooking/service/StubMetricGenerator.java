package kz.gymbooking.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

import kz.gymbooking.domain.Device;
import kz.gymbooking.domain.GymClass;
import kz.gymbooking.domain.Metric;
import kz.gymbooking.domain.MetricType;
import org.springframework.stereotype.Component;

/** Produces fake readings for the stub device provider. */
@Component
public class StubMetricGenerator {

    private static final Duration CLASS_STEP = Duration.ofMinutes(5);

    private final RandomGenerator random;

    public StubMetricGenerator(RandomGenerator random) {
        this.random = random;
    }

    /**
     * Fake readings within (from, to]: hourly points (night hours 0..6 local are calm, daytime is active) and,
     * inside attended classes, a heart-rate, calories and steps point every 5 minutes at instants
     * {@code start <= t < end}. Hourly points that fall inside a class are replaced by the class points, so no
     * (type, instant) pair repeats. A class that began before {@code from} still contributes its in-window points.
     */
    public List<Metric> generate(Device device, Instant from, Instant to, List<GymClass> attended, ZoneId zone) {
        List<Metric> result = new ArrayList<>();
        Instant hour = from.truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS);
        for (; !hour.isAfter(to); hour = hour.plus(1, ChronoUnit.HOURS)) {
            if (inAnyClass(attended, hour)) {
                continue;
            }
            boolean night = ZonedDateTime.ofInstant(hour, zone).getHour() <= 6;
            result.add(metric(device, MetricType.HEART_RATE,
                    night ? random.nextInt(50, 66) : random.nextInt(70, 101), "bpm", hour));
            result.add(metric(device, MetricType.STEPS,
                    night ? random.nextInt(0, 51) : random.nextInt(0, 1501), "steps", hour));
            result.add(metric(device, MetricType.CALORIES,
                    night ? random.nextInt(20, 61) : random.nextInt(20, 151), "kcal", hour));
        }
        Set<Instant> emitted = new HashSet<>();
        for (GymClass c : attended) {
            for (Instant t = c.getStartTime(); t.isBefore(c.endTime()); t = t.plus(CLASS_STEP)) {
                if (!t.isAfter(from) || t.isAfter(to) || !emitted.add(t)) {
                    continue;
                }
                result.add(metric(device, MetricType.HEART_RATE, random.nextInt(110, 166), "bpm", t));
                result.add(metric(device, MetricType.STEPS, random.nextInt(0, 61), "steps", t));
                result.add(metric(device, MetricType.CALORIES, random.nextInt(10, 36), "kcal", t));
            }
        }
        return result;
    }

    private static boolean inAnyClass(List<GymClass> classes, Instant t) {
        return classes.stream().anyMatch(c -> !t.isBefore(c.getStartTime()) && t.isBefore(c.endTime()));
    }

    private Metric metric(Device device, MetricType type, double value, String unit, Instant at) {
        Metric m = new Metric();
        m.setUserId(device.getUserId());
        m.setDeviceId(device.getId());
        m.setType(type);
        m.setValue(value);
        m.setUnit(unit);
        m.setRecordedAt(at);
        return m;
    }
}
