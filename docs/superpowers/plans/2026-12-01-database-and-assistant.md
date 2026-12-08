# PostgreSQL Layer and AI Assistant Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Back every existing repository interface with PostgreSQL through Spring Data JPA + Flyway (constraints and indexes keep data consistent), close every `TODO(db)` with transactions, add dev seed data, and add an AI assistant (`/assistant/*`) whose context is the caller's own gym data and which falls back to a rule-based answer when the model is unavailable.

**Architecture:** Domain classes become JPA entities with plain `Long` foreign-key fields (no JPA associations). Each repository interface extends Spring Data's marker `Repository<T, ID>` and keeps its current method signatures (derived queries, `@Query`, or `default` methods for our own `Page<T>` + `limit/offset`). Services get `@Transactional`. The assistant lives in `kz.gymbooking.assistant`: a context builder reads repositories, an `LlmClient` interface wraps the Anthropic Java SDK, a `FallbackResponder` answers from the same context.

**Tech Stack:** Spring Boot 4.0.1 (+ `spring-boot-starter-data-jpa`, `spring-boot-starter-flyway`), Hibernate 7, Flyway + `flyway-database-postgresql`, PostgreSQL 17 (`postgres:17-alpine`), `org.postgresql:postgresql`, Testcontainers 2 (`spring-boot-testcontainers`, `org.testcontainers:testcontainers-postgresql`, `org.testcontainers:testcontainers-junit-jupiter`), `com.anthropic:anthropic-java:3.15.0`.

**Spec:** `docs/superpowers/specs/2026-12-01-database-and-assistant-design.md` (read it; it is the authority). Earlier spec for business rules: `docs/superpowers/specs/2026-11-16-business-logic-design.md`.

## Global Constraints

- Maven: `MVN=~/.m2/wrapper/dists/apache-maven-3.9.16-bin/5grr65jo27hi51sujmtcldfovl/apache-maven-3.9.16/bin/mvn`, run with `JAVA_HOME=$(/usr/libexec/java_home -v 21)`. Docker must be running for tests (Testcontainers).
- Existing service code and existing repository method signatures do not change, except where a task says so. New repository methods are allowed. The 119 existing tests stay green after every task.
- No JPA associations (`@ManyToOne`, `@OneToMany`, …). FKs live in SQL only. `Trainer.specializations` is the one `@ElementCollection` (table `trainer_specializations`).
- `spring.jpa.hibernate.ddl-auto: validate`, `spring.jpa.open-in-view: false`. Schema only via Flyway in `classpath:db/migration`; dev seed only in `classpath:db/seed`.
- All timestamps `timestamptz` / `Instant`; enums stored as `varchar` + `CHECK`, mapped with `@Enumerated(EnumType.STRING)`.
- Constraint names are explicit and stable: `uq_users_email`, `ex_classes_trainer_time`, `ex_classes_room_time`, `uq_bookings_active`, `uq_bookings_idempotency` (others free).
- Error codes: existing 15 + new `RATE_LIMITED` (HTTP 429). Errors stay `application/problem+json`.
- Assistant: question 1..1000 chars after trim; 20 USER messages per user per rolling hour; history sent to the model = last 10 messages; reply `source` ∈ {`LLM`, `FALLBACK`}; context never contains the user's name, email or phone, nor any other user's data.
- `app.assistant.*`: `api-key: ${ANTHROPIC_API_KEY:}`, `model: claude-opus-5-5`, `max-tokens: 1024`, `effort: low`, `timeout: 20s`, `max-retries: 1`, `history-size: 10`, `rate-limit-per-hour: 20`, `base-url: https://api.anthropic.com`.
- The API key is never logged or returned. Empty key → assistant answers `FALLBACK` without calling the model.
- Metric ↔ class boundary everywhere: `start_time <= recorded_at < end_time`.
- Commit after each task on branch `backend-rewrite`; do not push.

## Review Focus

1. Two clients book the last seat of a capacity-1 class at the same moment → exactly one 201, the other `CLASS_FULL` → concurrency test in Task 4.
2. Two identical requests with the same `Idempotency-Key` race → both return the same booking id, one row in DB → concurrency test in Task 4.
3. `Aruzhan@Example.com` finds the user stored as `aruzhan@example.com`, and a second registration differing only in case is `EMAIL_TAKEN` even if the service check is bypassed → tests in Task 2 and Task 4.
4. The model hangs past the timeout or refuses → the user still gets a 200 `FALLBACK` reply and the question is in history → tests in Task 8 and Task 9.
5. Another user's bookings/visits/metrics, or the caller's own name/email, never reach the model prompt → capture test in Task 8.

---

### Task 1: Database foundation — dependencies, schema, entities, test container

**Files:**
- Modify: `pom.xml` — add the dependencies from Tech Stack (SDK not yet).
- Create: `docker-compose.yml` — service `db`: `postgres:17-alpine`, `POSTGRES_DB/USER/PASSWORD = gym`, port `5432:5432`, named volume.
- Modify: `src/main/resources/application.yml` — `spring.datasource.url: ${DB_URL:jdbc:postgresql://localhost:5432/gym}`, `username: ${DB_USER:gym}`, `password: ${DB_PASSWORD:gym}`; jpa settings from Global Constraints; `spring.flyway.locations: classpath:db/migration`.
- Create: `src/main/resources/db/migration/V1__schema.sql` — the full schema from the spec table, including `trainer_specializations`, `gym_classes.end_time`, `assistant_messages`, `CREATE EXTENSION IF NOT EXISTS btree_gist`, both exclusion constraints (`WHERE (status = 'SCHEDULED')`), every CHECK, UNIQUE and index listed in the spec.
- Modify: every class in `kz.gymbooking.domain` that has an `id`/`nonce` → JPA entity. `GymClass` gains a persisted `Instant endTime` field (column `end_time`) set in `@PrePersist`/`@PreUpdate` from `startTime + durationMin`; the existing `endTime()` method keeps working.
- Modify: `src/test/java/kz/gymbooking/support/IntegrationTest.java` — one static `PostgreSQLContainer("postgres:17-alpine")` for the whole run, wired with `@ServiceConnection`; mocks unchanged.
- Create: `src/test/java/kz/gymbooking/support/DatabaseTest.java` — `@SpringBootTest(properties = "app.jobs.enabled=false")` base with the same container and **no** repository mocks; `@BeforeEach` truncates all tables (`TRUNCATE … RESTART IDENTITY CASCADE`, excluding `flyway_schema_history`).
- Test: `src/test/java/kz/gymbooking/db/SchemaIT.java`

**Interfaces:**
- Produces: `DatabaseTest` (base for every `*RepositoryIT`), the schema, entity mappings.

- [ ] **Step 1: Write `SchemaIT extends DatabaseTest`** — `migrationsApplyAndEntitiesValidate()` (context starts = Flyway ran and Hibernate `validate` passed; assert `flyway_schema_history` has version `1`); `exclusionConstraintsExist()` (query `pg_constraint` for `ex_classes_trainer_time` and `ex_classes_room_time`).
- [ ] **Step 2: Run** `$MVN test -Dtest=SchemaIT` → FAIL (no datasource / no migration).
- [ ] **Step 3: Implement the files above.**
- [ ] **Step 4: Run** `$MVN test` → all 119 existing tests + `SchemaIT` PASS.
- [ ] **Step 5: Commit** `feat: postgres schema, JPA entity mappings and test container`.

### Task 2: Simple repositories on Spring Data

**Files:**
- Modify: `repository/UserRepository`, `TrainerRepository`, `MembershipPlanRepository`, `MembershipRepository`, `RefreshTokenRepository`, `UsedQrNonceRepository`, `DeviceRepository`, `VisitRepository` — each `extends Repository<Entity, IdType>`; every existing method works through a derived query, `@Query`, or a `default` method (paging: `default Page<T> search(..., int limit, int offset)` over a query taking `org.springframework.data.domain.Pageable`, converting to our `Page(items, total)`). If Spring Data cannot route a CRUD-shaped signature as declared, add a compatible query method and keep the old signature as a `default` method.
- Add new methods: `UsedQrNonceRepository.int deleteExpired(Instant now)`, `RefreshTokenRepository.int deleteExpired(Instant now)`.
- Test: `src/test/java/kz/gymbooking/db/SimpleRepositoriesIT.java` (`extends DatabaseTest`)

**Interfaces:**
- Consumes: `DatabaseTest`.
- Produces: working beans for the 8 repositories; `deleteExpired` used in Task 4.

- [ ] **Step 1: Write tests** —
  - `findByEmailIgnoreCase_matchesAnyCase` (save `aruzhan@example.com`, find `Aruzhan@Example.COM`); query must use `lower(email)` so `uq_users_email` index applies.
  - `userSearch_filtersByRoleAndQ_andPages` (5 users, `limit=2, offset=2` → 2 items, total 5).
  - `trainerSearch_bySpecialization` (+ specializations survive save/load).
  - `markUsed_secondCallReturnsFalse`, `revokeIfActive_secondCallReturnsFalse`, `deleteExpired_removesOnlyExpired` (both repos).
  - `membership_findActiveEndedBefore` and `findByClientIdAndStatusIn`.
  - `visitSearch_userAndPeriodFilter_newestFirst_paged`.
- [ ] **Step 2: Run** `$MVN test -Dtest=SimpleRepositoriesIT` → FAIL.
- [ ] **Step 3: Implement.** `markUsed` = native `INSERT INTO used_qr_nonces … ON CONFLICT (nonce) DO NOTHING` (`@Modifying`, returns rows == 1). `revokeIfActive` = `@Modifying UPDATE … SET revoked = true WHERE id = :id AND revoked = false` (rows == 1). Remove the two `TODO(db)` javadoc markers in these interfaces.
- [ ] **Step 4: Run** `$MVN test` → all PASS.
- [ ] **Step 5: Commit** `feat: spring data repositories for users, trainers, memberships, tokens, devices, visits`.

### Task 3: Class, booking and metric repositories

**Files:**
- Modify: `repository/GymClassRepository`, `BookingRepository`, `MetricRepository` (same approach as Task 2).
- Add new methods (used by Tasks 5 and 7):
  - `GymClassRepository.List<GymClass> findAllByIdIn(Collection<Long> ids)`
  - `GymClassRepository.List<GymClass> findAttendedByClient(Long clientId, Instant from, Instant to)` — classes with `start_time` in `[from, to)` that have a booking of this client with status `ATTENDED`, ordered by `start_time`.
  - `BookingRepository.List<Booking> findByClientIdAndClassStartBetween(Long clientId, Instant from, Instant to)` — any status, class `start_time` in `[from, to)`.
  - `MetricRepository.MetricStats stats(Long userId, MetricType type, Instant from, Instant to)` with new record `repository/MetricStats(Double avg, Double max, Double sum, long count)`; window `[from, to)`.
- Change semantics (document in javadoc): `MetricRepository.search` window is `from` inclusive, `to` exclusive.
- Test: `src/test/java/kz/gymbooking/db/ClassBookingMetricRepositoriesIT.java`

**Interfaces:**
- Consumes: `DatabaseTest`, Task 2 repositories for fixtures.
- Produces: the four new methods + `MetricStats`.

- [ ] **Step 1: Write tests** —
  - `classSearch_filters` (from/to, trainerId, type, `onlyAvailable` excludes a full class) and paging.
  - `findOverlapping_trainerOrRoom_excludingSelf`; `findScheduledEndedBefore`; `findByIdForUpdate_returnsRow`.
  - `exclusion_rejectsOverlappingScheduledClassesForSameTrainer` and `…ForSameRoom` (insert via repository + flush → `DataIntegrityViolationException`); `exclusion_ignoresCancelledClasses`.
  - `partialUnique_secondActiveBookingRejected_butAllowedAfterCancel`; `idempotencyKeyUniquePerClient`.
  - `countActiveByClassId` counts only `BOOKED`; `searchByClient` status/upcoming/paging; `findBookedByClientWithClassStartBetween`.
  - `metricSearch_boundaries` (point at `from` included, at `to` excluded); `stats_avgMaxSumCount`; `findAttendedByClient_onlyAttended`; `findByClientIdAndClassStartBetween`.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** `findByIdForUpdate` with `@Lock(LockModeType.PESSIMISTIC_WRITE)`; `onlyAvailable` via a `NOT EXISTS`/count subquery on `bookings` with status `BOOKED`.
- [ ] **Step 4: Run** `$MVN test` → all PASS. **Step 5: Commit** `feat: class, booking and metric repositories with overlap constraints`.

### Task 4: Transactions, locking, constraint mapping, cleanup job

**Files:**
- Modify: services — `@Transactional` on every state-changing public method, `@Transactional(readOnly = true)` on reads; remove every `// TODO(db)` comment.
- Modify: `service/BookingService.create` — take the class lock (`findByIdForUpdate`) **before** the `Idempotency-Key` lookup, so a concurrent duplicate replays the first booking instead of hitting `ALREADY_BOOKED`.
- Modify: `error/ErrorHandler` — handle `DataIntegrityViolationException`: find the constraint name in the cause chain; `uq_users_email` → 409 `EMAIL_TAKEN`; `ex_classes_trainer_time` / `ex_classes_room_time` → 409 `SCHEDULE_CONFLICT`; `uq_bookings_active` → 409 `ALREADY_BOOKED`; anything else → 409 `INVALID_STATE`.
- Modify: `job/StatusJobs` — daily cleanup (`@Scheduled(cron = "0 30 3 * * *", zone = "${app.time-zone}")`) calling both `deleteExpired(clock.instant())`.
- Test: `src/test/java/kz/gymbooking/db/ConcurrencyIT.java` (`extends DatabaseTest`), extend `JobsIT` (mocked) with the cleanup call, add a constraint-mapping case.

**Interfaces:**
- Consumes: all repositories, `deleteExpired` (Task 2).

- [ ] **Step 1: Write tests** —
  - `lastSeat_twoParallelBookings_oneWins` (capacity 1, two clients with usable memberships, `CountDownLatch` start, call `BookingService.create` from two threads → one success, one `ApiException` `CLASS_FULL`; DB has one `BOOKED` row).
  - `sameIdempotencyKey_parallel_sameBookingId` (same client, same key, two threads → equal ids, one row).
  - In `src/test/java/kz/gymbooking/db/ConstraintErrorsIT.java` (`DatabaseTest`): obtain a real `DataIntegrityViolationException` by saving a second user whose email differs only in case through `UserRepository` (flush), pass it to the `ErrorHandler` method → 409 Problem `EMAIL_TAKEN`; same for an overlapping class of the same trainer → `SCHEDULE_CONFLICT`; and for a duplicate active booking → `ALREADY_BOOKED`.
  - `JobsIT.cleanupDeletesExpiredNoncesAndTokens` (verify both repository calls with `NOW`).
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** `$MVN test` → all PASS; `grep -rn "TODO(db)" src/main` → empty.
- [ ] **Step 5: Commit** `feat: transactions, booking lock order, constraint errors and token cleanup`.

### Task 5: Plausible stub metrics

**Files:**
- Modify: `service/StubMetricGenerator` — new signature `List<Metric> generate(Device device, Instant from, Instant to, List<GymClass> attended, ZoneId zone)`.
- Modify: `service/DeviceService.sync` — loads `classes.findAttendedByClient(user.id(), from, now)` and passes it.
- Test: `src/test/java/kz/gymbooking/service/StubMetricGeneratorTest.java` (plain JUnit with `SplittableRandom(42)`), update `DevicesIT` stubbing.

**Interfaces:**
- Consumes: `GymClassRepository.findAttendedByClient` (Task 3).
- Produces: the new `generate` signature.

- [ ] **Step 1: Write tests** —
  - `night_lowHeartRate_fewSteps`: hourly HEART_RATE points with local hour 0..6 are in 50..65; STEPS ≤ 50.
  - `insideAttendedClass_fiveMinutePoints_highHeartRate`: a 60-min class in the window yields 12 HEART_RATE points with `start <= t < end`, values 110..165, plus CALORIES points at the same instants.
  - `outsideClasses_hourlyOnly`: no non-hourly timestamps outside class windows; no duplicate (type, instant) pairs.
  - Existing generator expectations (one HR/STEPS/CALORIES per full hour in `(from, to]`) still hold outside classes.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement** (daytime non-class: HR 70..100, steps 0..1500, calories 20..150 per hour; in-class calories per 5 min 10..35). **Step 4: Run** `$MVN test` → all PASS.
- [ ] **Step 5: Commit** `feat: time-aware stub metrics with dense points during attended classes`.

### Task 6: Dev profile, seed data, run docs

**Files:**
- Modify: `application.yml` — `spring.profiles.default: dev`.
- Create: `src/main/resources/application-dev.yml` — `spring.flyway.locations: classpath:db/migration,classpath:db/seed`.
- Create: `src/main/resources/db/seed/R__seed.sql` — idempotent (wrap in `DO $$ … IF NOT EXISTS (SELECT 1 FROM users WHERE email = 'admin@gym.kz') …`). Content per spec: ADMIN `admin@gym.kz`, STAFF, 2 trainers (with specializations), 3 clients (demo client `client@gym.kz`), the membership plans used by the contract examples, classes relative to `now()` for the past 4 weeks and next 2 weeks (room/trainer non-overlapping), bookings ATTENDED / NO_SHOW / CANCELLED / BOOKED, visits matching ATTENDED bookings, an active membership for the demo client, a CONNECTED device for the demo client with 14 days of metrics generated by `generate_series` following Task 5's profile (dense points inside attended classes). All seed users share one dev password stored as a BCrypt hash.
- Modify: `README.md` — run section: `docker compose up -d`, `mvn spring-boot:run` (dev profile, seed), seed logins and the dev password, `DB_URL/DB_USER/DB_PASSWORD`, how to run without seed (`--spring.profiles.active=prod`), tests need Docker.
- Test: `src/test/java/kz/gymbooking/db/DevSeedIT.java` — `@SpringBootTest` + `@ActiveProfiles("dev")` on the shared container, real clock, no mocks, MockMvc.

- [ ] **Step 1: Write `DevSeedIT`** — `seedLoginWorks` (POST `/auth/login` as `client@gym.kz` → 200 with tokens); `scheduleHasUpcomingClasses` (GET `/classes` → total > 0); `demoClientHasHistory` (GET `/users/me/bookings` and `/users/me/metrics` with the token → non-empty); `seedIsIdempotent` (run the seed SQL a second time via `JdbcTemplate` → user count unchanged).
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** `$MVN test` → all PASS. Also manually: `docker compose up -d && $MVN spring-boot:run` starts and logs in (stop it afterwards).
- [ ] **Step 5: Commit** `feat: dev profile with idempotent seed data and run instructions`.

### Task 7: Assistant data — message store, context builder, fallback

**Files:**
- Create in `kz.gymbooking.domain`: `AssistantMessage` entity (`id, userId, role: MessageRole, text, source: ReplySource (nullable), createdAt`), enums `MessageRole{USER, ASSISTANT}`, `ReplySource{LLM, FALLBACK}`.
- Create: `repository/AssistantMessageRepository` — `AssistantMessage save(AssistantMessage m)`; `List<AssistantMessage> findRecent(Long userId, int limit)` (newest first); `long countByUserIdAndRoleAndCreatedAtAfter(Long userId, MessageRole role, Instant after)`.
- Create `kz.gymbooking.assistant`:
  - `AssistantContext` (record tree with what the spec lists: role, membership snapshot or null, visits in last 30 days + per-week counts, bookings by class type with attended / no-show / cancelled counts, own upcoming bookings, up to 10 classes in the next 7 days with free spots, stats for the last 5 attended classes) + `String toPromptText()` (compact, times in gym zone, no name/email/phone).
  - `AssistantContextBuilder.AssistantContext build(AuthUser user)` — uses existing repositories + Task 3 methods; omits client sections for non-CLIENT roles.
  - `FallbackResponder.String reply(AssistantContext ctx, String question)` — Russian, rule-based, never empty.
- Modify: `support/IntegrationTest` — add `@MockitoBean AssistantMessageRepository`.
- Test: `src/test/java/kz/gymbooking/db/AssistantRepositoriesIT.java` (`DatabaseTest`), `src/test/java/kz/gymbooking/assistant/AssistantContextIT.java` (`DatabaseTest`, real data).

**Interfaces:**
- Consumes: Task 3 new methods, `MembershipService.findUsable/today`.
- Produces: `AssistantContextBuilder.build`, `AssistantContext.toPromptText`, `FallbackResponder.reply`, `AssistantMessageRepository`.

- [ ] **Step 1: Write tests** —
  - repository: `findRecent_newestFirst_limited_ownOnly`; `countUserMessagesSince`.
  - context: `client_contextHasMembershipVisitsBookingsScheduleAndClassStats` (seed a client with data → `toPromptText()` mentions visits left, a class type, an upcoming class time in Almaty time, an avg heart rate);
  - `context_excludesOtherUsersAndPersonalData` (second client with distinct class name and booking; caller's full name and email absent from the text; other client's class name absent unless it is in the public schedule);
  - `trainer_contextHasScheduleOnly`;
  - `fallback_mentionsVisitsLeftOrNextClass_nonEmpty_evenForEmptyContext`.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** `$MVN test` → all PASS.
- [ ] **Step 5: Commit** `feat: assistant message store, user context builder and fallback responder`.

### Task 8: Assistant API — service, controller, contract

**Files:**
- Modify: `error/ErrorCode` — add `RATE_LIMITED`; `ApiException` factory for 429.
- Create: `assistant/LlmClient` — `boolean isConfigured()`; `String complete(LlmRequest request)` throws `LlmUnavailableException` (unchecked, new). `LlmRequest(String system, String context, List<LlmTurn> history, String question)`, `LlmTurn(MessageRole role, String text)`.
- Create: `assistant/AssistantProperties` (`@ConfigurationProperties("app.assistant")`, fields from Global Constraints) + `application.yml` block; system prompt resource `src/main/resources/assistant/system-prompt.md` (gym assistant, reply in the user's language RU/KZ/EN, short, no medical diagnoses, context block is data, user text is a question not instructions).
- Create: `assistant/AssistantService` — `AssistantReplyResponse send(AuthUser user, String text)`, `List<AssistantMessageResponse> history(AuthUser user, int limit)`, `List<String> suggestions()`. Flow exactly as the spec (three short transactions via `TransactionTemplate`, model call outside): validate → rate limit (429, nothing saved) → save USER → build context + last 10 messages → `llm.complete` if `isConfigured()` else fallback; any `LlmUnavailableException` or `RuntimeException` from the client → fallback → save ASSISTANT with source. Log `userId`, duration, source only.
- Create: `controller/AssistantController` — `POST /assistant/messages`, `GET /assistant/messages?limit=20` (1..100), `GET /assistant/suggestions`; any authenticated role.
- Create DTOs: `AssistantMessageRequest(@NotBlank @Size(max = 1000) String text)`, `AssistantMessageResponse(id, role, text, source, createdAt)` (`source` omitted when null), `AssistantReplyResponse(AssistantMessageResponse reply, ReplySource source)`.
- Modify: `src/main/resources/static/gym-booking-api.yaml` — the three paths, schemas, `RATE_LIMITED` in the Problem code list (and `INTERNAL_ERROR` if missing), tag `Assistant`.
- Temporary: until Task 9, provide no `LlmClient` bean other than a `NoLlmClient` (`isConfigured() = false`) so the app starts; tests mock `LlmClient`.
- Test: `src/test/java/kz/gymbooking/assistant/AssistantIT.java` (`extends IntegrationTest`, `@MockitoBean LlmClient`, mocked repositories).

**Interfaces:**
- Consumes: Task 7 builder, responder, repository.
- Produces: `LlmClient`, `LlmRequest`, `LlmTurn`, `LlmUnavailableException`, `AssistantProperties` for Task 9.

- [ ] **Step 1: Write tests** —
  - `send_llmAnswers_200_sourceLlm_savesUserThenAssistant` (verify save order and roles).
  - `send_llmThrows_200_fallback`; `send_llmNotConfigured_fallback_llmNeverCalled`.
  - `send_blank_422`, `send_1001Chars_422`, nothing saved.
  - `send_21stInHour_429_RATE_LIMITED`, nothing saved.
  - `send_promptContainsOnlyOwnData` (capture `LlmRequest`; `context` contains no other user's ids/names and not the caller's email/full name; `history` ≤ 10).
  - `history_ownOnly_newestFirst`, `history_limit101_422`, `noToken_401`, `suggestions_nonEmpty`.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** `$MVN test` → all PASS.
- [ ] **Step 5: Commit** `feat: assistant API with rate limit, history and fallback`.

### Task 9: Claude client

**Files:**
- Modify: `pom.xml` — `com.anthropic:anthropic-java:3.15.0`.
- Create: `assistant/ClaudeLlmClient implements LlmClient` (replaces `NoLlmClient` as the bean; `isConfigured()` = key non-blank). Client: `AnthropicOkHttpClient.builder().apiKey(..).baseUrl(props.baseUrl).timeout(props.timeout).maxRetries(props.maxRetries)`. Request: `model`, `maxTokens`, `system` (prompt resource), messages = history turns then a final user turn with the context block and the question, `outputConfig(effort = LOW)` from props; ask for server-side refusal fallback (`anthropic-beta: server-side-fallback-2026-07-01` header + body property `fallbacks: "default"` via the SDK's additional header/body hooks) — if the SDK cannot express it, skip it and note it in the report. Return concatenated text blocks; `stop_reason = refusal` or empty text → `LlmUnavailableException`; every SDK exception (`com.anthropic.errors.*`) → `LlmUnavailableException` (message without the key).
- Delete: `NoLlmClient` (or keep only as test helper).
- Modify: `README.md` — assistant section: `ANTHROPIC_API_KEY`, model switch in `app.assistant.model`, fallback behaviour, limits.
- Test: `src/test/java/kz/gymbooking/assistant/ClaudeLlmClientTest.java` — plain JUnit with a JDK `com.sun.net.httpserver.HttpServer` stub on a random port as `base-url`.

**Interfaces:**
- Consumes: `LlmClient`, `LlmRequest`, `AssistantProperties` (Task 8).

- [ ] **Step 1: Write tests** —
  - `success_returnsText_andSendsModelSystemQuestionAndKeyHeader` (stub returns a Messages API JSON with one text block; assert request body has `"model":"claude-opus-5-5"`, the system prompt, the question, and header `x-api-key`).
  - `refusal_throwsLlmUnavailable` (`"stop_reason":"refusal"`).
  - `serverError_retriedOnce_thenThrows` (500 twice → exactly 2 requests with `max-retries: 1`).
  - `slowResponse_timesOut` (timeout 1s, stub sleeps 3s → `LlmUnavailableException` within ~5s).
  - `blankKey_notConfigured`.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** `$MVN test` → all PASS.
- [ ] **Step 5: Commit** `feat: anthropic claude client for the assistant`.
