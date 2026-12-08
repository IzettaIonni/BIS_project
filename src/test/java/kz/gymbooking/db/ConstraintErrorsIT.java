package kz.gymbooking.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import kz.gymbooking.domain.Booking;
import kz.gymbooking.domain.BookingStatus;
import kz.gymbooking.domain.ClassStatus;
import kz.gymbooking.domain.GymClass;
import kz.gymbooking.domain.Role;
import kz.gymbooking.domain.Trainer;
import kz.gymbooking.domain.User;
import kz.gymbooking.error.ErrorCode;
import kz.gymbooking.error.ErrorHandler;
import kz.gymbooking.error.ProblemResponse;
import kz.gymbooking.repository.BookingRepository;
import kz.gymbooking.repository.GymClassRepository;
import kz.gymbooking.repository.TrainerRepository;
import kz.gymbooking.repository.UserRepository;
import kz.gymbooking.support.DatabaseTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class ConstraintErrorsIT extends DatabaseTest {

    private static final Instant T0 = Instant.parse("2027-01-10T08:00:00Z");

    @Autowired ErrorHandler errorHandler;
    @Autowired UserRepository userRepo;
    @Autowired TrainerRepository trainerRepo;
    @Autowired GymClassRepository classRepo;
    @Autowired BookingRepository bookingRepo;

    private User user(String email, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("{hash}");
        u.setFullName("Test User");
        u.setRole(role);
        u.setCreatedAt(T0);
        return userRepo.save(u);
    }

    private Long trainer(String email) {
        Trainer t = new Trainer();
        t.setUserId(user(email, Role.TRAINER).getId());
        t.setSpecializations(List.of("yoga"));
        return trainerRepo.save(t).getId();
    }

    private GymClass gymClass(Long trainerId, String room, Instant start) {
        GymClass c = new GymClass();
        c.setName("Yoga");
        c.setType("yoga");
        c.setTrainerId(trainerId);
        c.setStartTime(start);
        c.setDurationMin(60);
        c.setRoom(room);
        c.setCapacity(10);
        c.setStatus(ClassStatus.SCHEDULED);
        return classRepo.save(c);
    }

    private Booking booking(User client, GymClass c, UUID key) {
        Booking b = new Booking();
        b.setClientId(client.getId());
        b.setClassId(c.getId());
        b.setStatus(BookingStatus.BOOKED);
        b.setBookedAt(T0);
        b.setIdempotencyKey(key);
        return bookingRepo.save(b);
    }

    private static DataIntegrityViolationException violation(ThrowingSupplier<?> write) {
        Throwable thrown = null;
        try {
            write.get();
        } catch (Throwable t) {
            thrown = t;
        }
        assertThat(thrown).as("the write must violate a database constraint")
                .isInstanceOf(DataIntegrityViolationException.class);
        return (DataIntegrityViolationException) thrown;
    }

    private void assertConflict(DataIntegrityViolationException e, ErrorCode code) {
        ResponseEntity<ProblemResponse> response = errorHandler.handleDataIntegrity(e);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(409);
        assertThat(response.getBody().code()).isEqualTo(code.name());
    }

    @Test
    void emailDifferingOnlyInCase_givesEmailTaken() {
        user("aruzhan@example.com", Role.CLIENT);

        assertConflict(violation(() -> user("Aruzhan@Example.COM", Role.CLIENT)), ErrorCode.EMAIL_TAKEN);
    }

    @Test
    void overlappingClassOfSameTrainer_givesScheduleConflict() {
        Long trainerId = trainer("t1@example.com");
        gymClass(trainerId, "Hall A", T0);

        assertConflict(violation(() -> gymClass(trainerId, "Hall B", T0.plusSeconds(1800))),
                ErrorCode.SCHEDULE_CONFLICT);
    }

    @Test
    void overlappingClassInSameRoom_givesScheduleConflict() {
        Long trainer1 = trainer("t1@example.com");
        Long trainer2 = trainer("t2@example.com");
        gymClass(trainer1, "Hall A", T0);

        assertConflict(violation(() -> gymClass(trainer2, "Hall A", T0.plusSeconds(1800))),
                ErrorCode.SCHEDULE_CONFLICT);
    }

    @Test
    void duplicateActiveBooking_givesAlreadyBooked() {
        User client = user("c1@example.com", Role.CLIENT);
        GymClass c = gymClass(trainer("t1@example.com"), "Hall A", T0);
        booking(client, c, null);

        assertConflict(violation(() -> booking(client, c, null)), ErrorCode.ALREADY_BOOKED);
    }

    @Test
    void otherConstraint_givesInvalidState() {
        User client = user("c1@example.com", Role.CLIENT);
        Long trainerId = trainer("t1@example.com");
        GymClass first = gymClass(trainerId, "Hall A", T0);
        GymClass second = gymClass(trainerId, "Hall A", T0.plusSeconds(7200));
        UUID key = UUID.randomUUID();
        booking(client, first, key);

        // uq_bookings_idempotency has no dedicated mapping
        assertConflict(violation(() -> booking(client, second, key)), ErrorCode.INVALID_STATE);
    }

    @Test
    void violationWithoutConstraintName_givesInvalidState() {
        assertConflict(new DataIntegrityViolationException("constraint failed"), ErrorCode.INVALID_STATE);
    }
}
