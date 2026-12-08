package kz.gymbooking.error;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);

    public static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

    private record ConstraintError(ErrorCode code, String title) {
    }

    private static final String SCHEDULE_BUSY = "Trainer or room is busy at that time";

    /** Database constraints that back a business rule; any other violation is reported as INVALID_STATE. */
    private static final Map<String, ConstraintError> CONSTRAINT_ERRORS = Map.of(
            "uq_users_email", new ConstraintError(ErrorCode.EMAIL_TAKEN, "Email is already registered"),
            "ex_classes_trainer_time", new ConstraintError(ErrorCode.SCHEDULE_CONFLICT, SCHEDULE_BUSY),
            "ex_classes_room_time", new ConstraintError(ErrorCode.SCHEDULE_CONFLICT, SCHEDULE_BUSY),
            "uq_bookings_active", new ConstraintError(ErrorCode.ALREADY_BOOKED, "You already booked this class"),
            "uq_exercises_name", new ConstraintError(ErrorCode.ALREADY_EXISTS, "An exercise with this name already exists"));

    private static final ConstraintError OTHER_CONSTRAINT =
            new ConstraintError(ErrorCode.INVALID_STATE, "Request conflicts with the current state");

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemResponse> handleApi(ApiException e) {
        return problem(e.getStatus(), e.toProblem());
    }

    // MethodArgumentNotValidException extends BindException
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ProblemResponse> handleBody(BindException e) {
        List<FieldErrorItem> errors = e.getFieldErrors().stream()
                .map(fe -> new FieldErrorItem(fe.getField(), fe.getDefaultMessage()))
                .toList();
        return validation("Request failed validation", errors);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ProblemResponse> handleParams(HandlerMethodValidationException e) {
        List<FieldErrorItem> errors = e.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream()
                        .map(err -> new FieldErrorItem(r.getMethodParameter().getParameterName(),
                                err.getDefaultMessage())))
                .toList();
        return validation("Request failed validation", errors);
    }

    @ExceptionHandler(TypeMismatchException.class)
    public ResponseEntity<ProblemResponse> handleType(TypeMismatchException e) {
        return validation("Request failed validation",
                List.of(new FieldErrorItem(e.getPropertyName(), "invalid value " + e.getValue())));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemResponse> handleUnreadable(HttpMessageNotReadableException e) {
        return validation("Request body is invalid", null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemResponse> handleDataIntegrity(DataIntegrityViolationException e) {
        String constraint = constraintName(e);
        // only the constraint name is logged: the driver message can echo row values such as emails
        log.debug("Data integrity violation on constraint {}", constraint);
        ConstraintError error = constraint == null ? OTHER_CONSTRAINT
                : CONSTRAINT_ERRORS.getOrDefault(constraint, OTHER_CONSTRAINT);
        return problem(HttpStatus.CONFLICT, new ProblemResponse(HttpStatus.CONFLICT.value(), error.code().name(),
                error.title(), null, null));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemResponse> handleDenied(AccessDeniedException e) {
        return problem(HttpStatus.FORBIDDEN, ApiException.forbidden().toProblem());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ProblemResponse> handleNoResource(NoResourceFoundException e) {
        return problem(HttpStatus.NOT_FOUND, ApiException.notFound("Resource").toProblem());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemResponse> handleMethod(HttpRequestMethodNotSupportedException e) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, new ProblemResponse(HttpStatus.METHOD_NOT_ALLOWED.value(),
                ErrorCode.VALIDATION_FAILED.name(), "Method not allowed", null, null));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ProblemResponse> handleMediaType(HttpMediaTypeNotSupportedException e) {
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, new ProblemResponse(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE.value(), ErrorCode.VALIDATION_FAILED.name(),
                "Unsupported media type", null, null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemResponse> handleUnexpected(Exception e) {
        log.error("Unhandled exception", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, new ProblemResponse(
                HttpStatus.INTERNAL_SERVER_ERROR.value(), ErrorCode.INTERNAL_ERROR.name(),
                "Internal server error", null, null));
    }

    /**
     * Finds the violated constraint in the cause chain: Hibernate's ConstraintViolationException when it carries
     * the name, otherwise a known constraint name quoted in a driver message (PostgreSQL does not always let
     * Hibernate extract it, e.g. for exclusion constraints).
     */
    private static String constraintName(Throwable e) {
        List<Throwable> chain = new ArrayList<>();
        collect(e, chain, Collections.newSetFromMap(new IdentityHashMap<>()));
        for (Throwable t : chain) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException cve
                    && cve.getConstraintName() != null) {
                String name = cve.getConstraintName();
                return name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
            }
        }
        for (Throwable t : chain) {
            String message = t.getMessage();
            if (message == null) {
                continue;
            }
            for (String name : CONSTRAINT_ERRORS.keySet()) {
                if (message.contains("\"" + name + "\"")) {
                    return name;
                }
            }
        }
        return null;
    }

    private static void collect(Throwable t, List<Throwable> chain, Set<Throwable> seen) {
        while (t != null && seen.add(t)) {
            chain.add(t);
            if (t instanceof SQLException sql && sql.getNextException() != null) {
                collect(sql.getNextException(), chain, seen);
            }
            t = t.getCause();
        }
    }

    private ResponseEntity<ProblemResponse> validation(String title, List<FieldErrorItem> errors) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, new ProblemResponse(
                HttpStatus.UNPROCESSABLE_CONTENT.value(), ErrorCode.VALIDATION_FAILED.name(), title, null, errors));
    }

    private ResponseEntity<ProblemResponse> problem(HttpStatus status, ProblemResponse body) {
        return ResponseEntity.status(status).contentType(PROBLEM_JSON).body(body);
    }
}
