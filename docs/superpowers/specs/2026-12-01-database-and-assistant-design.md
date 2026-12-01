# PostgreSQL-слой и ИИ-ассистент — дизайн

Дата: 2026-12-01 · Ветка: `backend-rewrite` · Продолжение `2026-11-16-business-logic-design.md`

## Зачем

Бизнес-логика готова, но репозитории — только интерфейсы, приложение не стартует. Нужно:

1. Подключить настоящую БД (PostgreSQL) под все существующие репозитории.
2. Добавить ИИ-ассистента, который отвечает на вопросы пользователя с учётом его данных в зале (требования
   «ИИ-ассистент»: история сообщений, контекст пользователя, защита ключей и ввода, резервный ответ).

Проект учебный: важнее, чтобы всё работало, было аккуратно и выдерживало первые вопросы на защите («где
консистентность?», «какие индексы и зачем?», «что если ИИ недоступен?»), чем глубокая проработка под реальную
нагрузку.

## Цели

- Приложение стартует против PostgreSQL (`docker compose up` + `mvn spring-boot:run`), все эндпоинты работают
  на реальных данных.
- Схема в миграциях Flyway; консистентность держат ограничения БД (FK, CHECK, UNIQUE, exclusion); индексы под
  реальные запросы репозиториев.
- Сервисы и контракты репозиториев (сигнатуры методов) не меняются; 119 существующих тестов остаются зелёными.
- Все места `TODO(db)` закрыты транзакциями / атомарными запросами.
- ИИ-ассистент: `POST/GET /assistant/messages`, `GET /assistant/suggestions`; контекст — данные только этого
  пользователя; резервный ответ при сбое или отсутствии ключа.
- Seed-данные для демонстрации: можно войти и сразу увидеть расписание, историю, метрики, поговорить с ассистентом.

## Не цели

- Тюнинг производительности сверх индексов (партиционирование, кэши, реплики).
- Стриминг ответа ассистента (SSE) — обычный запрос/ответ.
- Tool use / агент: модель не вызывает функции, контекст собирает сервер.
- Фронтенд.
- Упражнения, планы тренировок, геймификация — вне этого запроса.

## Анти-цели

- Логика в репозиториях или в БД (триггеры, хранимые процедуры) — правила остаются в сервисах; БД только
  страхует инварианты ограничениями.
- JPA-связи (`@ManyToOne`, `@OneToMany`) с ленивой загрузкой: сервисы уже работают с id, связи принесут
  N+1 и `LazyInitializationException` без выгоды.
- Ключ API на фронте, в логах или в репозитории.
- Отправка во внешний ИИ имени, email, телефона пользователя.

## Ограничения

- Spring Boot 4.0.1 (Hibernate 7, Spring Data JPA 4), Java 21, Maven через cached wrapper.
- Docker есть (24.0.5); тесты используют Testcontainers — для `mvn test` нужен запущенный Docker.
- ИИ — официальный Java SDK `com.anthropic:anthropic-java`; модель по умолчанию `claude-opus-5-5`, меняется
  в `application.yml`.
- Часовой пояс зала — `app.time-zone` (Asia/Almaty), в БД время хранится как `timestamptz` (UTC).

## Подходы (выбран B)

- **A. `JdbcClient` + Flyway** — явный SQL в реализациях интерфейсов. Прозрачно, но больше ручного кода маппинга.
- **B. JPA + Flyway (выбрано пользователем).** Доменные классы становятся `@Entity`, репозитории — интерфейсы
  Spring Data. Меньше шаблонного кода, привычный для курса стек. Цена: аккуратно обойти magic Hibernate
  (никаких связей, `ddl-auto: validate`, `open-in-view: false`).

## Часть 1. База данных

### Зависимости и конфигурация

- `spring-boot-starter-data-jpa`, `spring-boot-starter-flyway` + `flyway-database-postgresql`, драйвер
  `org.postgresql:postgresql`.
- Тесты: `spring-boot-testcontainers`, Testcontainers PostgreSQL + JUnit.
- `application.yml`: `spring.datasource.url/username/password` из `${DB_URL:jdbc:postgresql://localhost:5432/gym}`,
  `${DB_USER:gym}`, `${DB_PASSWORD:gym}`; `spring.jpa.hibernate.ddl-auto: validate`;
  `spring.jpa.open-in-view: false`.
- `docker-compose.yml` в корне: `postgres:17`, БД/пользователь/пароль `gym`, порт 5432, volume.

### Маппинг

- Доменные классы из `kz.gymbooking.domain` получают аннотации JPA (`@Entity`, `@Table`, `@Id`
  `@GeneratedValue(IDENTITY)`, `@Enumerated(STRING)`). Внешние ключи остаются полями `Long xxxId` — без связей.
- `Trainer.specializations` → `@ElementCollection` в таблицу `trainer_specializations`.
- `GymClass` получает хранимую колонку `end_time` (вычисляется в `@PrePersist/@PreUpdate` из `startTime +
  durationMin`) — нужна для индексов и exclusion-ограничения. Метод `endTime()` остаётся.
- Каждый интерфейс из `kz.gymbooking.repository` расширяет `org.springframework.data.repository.Repository<T, ID>`
  (минимальный маркер, без лишних методов `JpaRepository`). Существующие сигнатуры сохраняются: derived-запросы,
  `@Query` (JPQL или native), а методы с нашим `Page<T>` и `limit/offset` — `default`-методы поверх запросов со
  Spring `Pageable`. Сервисы и `@MockitoBean` в тестах продолжают работать без изменений.
- `findByIdForUpdate` → `@Lock(PESSIMISTIC_WRITE)`.
- `markUsed` → native `INSERT ... ON CONFLICT (nonce) DO NOTHING`, возвращает `true`, если вставилась 1 строка.
- `revokeIfActive` → `@Modifying UPDATE ... SET revoked = true WHERE id = ? AND revoked = false`, `true` при 1 строке.

### Схема (V1__schema.sql)

Все времена — `timestamptz`, деньги — `integer` (тенге, как в контракте), перечисления — `varchar` + `CHECK`.

| Таблица | Ключевые ограничения | Индексы |
|---|---|---|
| `users` | `email` NOT NULL; `role` CHECK in (CLIENT, TRAINER, STAFF, ADMIN) | `UNIQUE (lower(email))`; `(role)` |
| `trainers` | `user_id` FK users, `UNIQUE (user_id)` | — (уникальный покрывает) |
| `trainer_specializations` | `trainer_id` FK trainers ON DELETE CASCADE, PK (trainer_id, specialization) | `(specialization)` для фильтра |
| `gym_classes` | FK trainer; `duration_min` CHECK 15..240; `capacity` CHECK ≥ 1; `end_time > start_time`; status CHECK; **exclusion**: тренер и зал не пересекаются по `tstzrange(start_time, end_time)` среди `SCHEDULED` (нужно `btree_gist`) | `(start_time)`; `(trainer_id, start_time)`; `(status, end_time)` для джоба |
| `bookings` | FK client, class; status CHECK; **частичный UNIQUE** `(client_id, class_id) WHERE status = 'BOOKED'`; `UNIQUE (client_id, idempotency_key)` | `(class_id, status)` для подсчёта мест; `(client_id, status)` |
| `membership_plans` | `duration_days` ≥ 1; `visit_limit` NULL или ≥ 1; `price` ≥ 0 | — |
| `memberships` | FK client, plan; `end_date ≥ start_date`; `visits_left` NULL или ≥ 0; status CHECK | `(client_id, status)`; `(status, end_date)` для джоба |
| `visits` | FK user, booking (nullable) | `(user_id, checked_in_at DESC)` |
| `devices` | FK user; status CHECK | `(user_id)` |
| `metrics` | FK user, device; type CHECK | `(user_id, recorded_at)`; `(user_id, type, recorded_at)` |
| `refresh_tokens` | FK user ON DELETE CASCADE; `UNIQUE (token_hash)` | `(user_id) WHERE revoked = false` |
| `used_qr_nonces` | PK `nonce` | `(expires_at)` для очистки |
| `assistant_messages` | FK user; `role` CHECK in (USER, ASSISTANT); `source` CHECK in (LLM, FALLBACK) или NULL для USER | `(user_id, created_at DESC)` |

Имена ограничений — явные (`uq_users_email`, `ex_classes_trainer_time`, `ex_classes_room_time`,
`uq_bookings_active`, `uq_bookings_idempotency`, …), чтобы по ним маппить ошибки.

### Транзакции и гонки

- `@Transactional` на всех изменяющих методах сервисов (закрывает все `TODO(db)`), `@Transactional(readOnly = true)`
  на чтениях. Маркеры `TODO(db)` удаляются.
- Запись на занятие: внутри транзакции `findByIdForUpdate(classId)` блокирует строку занятия → подсчёт мест →
  вставка. Две параллельные записи на последнее место сериализуются.
- Ограничения БД — страховка: если сервисная проверка пропустила гонку, `DataIntegrityViolationException`
  маппится в `ErrorHandler` по имени ограничения: `uq_users_email` → 409 `EMAIL_TAKEN`; `ex_classes_*` → 409
  `SCHEDULE_CONFLICT`; `uq_bookings_active` → 409 `ALREADY_BOOKED`; остальные → 409 `INVALID_STATE`.
- Повтор с тем же `Idempotency-Key`: два параллельных запроса на одно занятие сериализуются блокировкой строки
  занятия, второй видит первую бронь и получает её повтор (как сейчас). `uq_bookings_idempotency` — только
  страховка.
- `room` обязателен (`NOT NULL`, как `@NotBlank` в контракте), сравнивается точно.
- Очистка: в `StatusJobs` раз в сутки удалять `used_qr_nonces` и `refresh_tokens` с истёкшим `expires_at`.

### Seed-данные (dev)

- Отдельная локация `classpath:db/seed` с repeatable-миграцией `R__seed.sql`, подключается только в профиле `dev`
  (`spring.flyway.locations` в `application-dev.yml`). Скрипт идемпотентный: ничего не вставляет, если seed-админ
  уже есть. `dev` — профиль по умолчанию (`spring.profiles.default: dev`), чтобы `mvn spring-boot:run` сразу
  показывал данные; для прода профиль задаётся явно. Тесты seed не видят.
- Состав: ADMIN, STAFF, 2 тренера, 3 клиента (один «активный» для демо); тарифы абонементов; занятия за прошлые
  4 недели и следующие 2 недели; записи со статусами ATTENDED / NO_SHOW / CANCELLED / BOOKED; визиты; у
  демо-клиента подключено устройство и метрики за 14 дней, сгенерированные в SQL (`generate_series`) с тем же
  «правдоподобным» профилем, что и генератор (см. ниже).
- Пароль всех seed-пользователей — один dev-пароль, хранится как BCrypt-хэш; открытый вид — в README.

### Тесты БД

- Общая база `IntegrationTest` поднимает один контейнер PostgreSQL на весь прогон (`@ServiceConnection`,
  статический контейнер). Существующие тесты сервисов продолжают мокать репозитории.
- Новые `*RepositoryIT` (без моков, на чистой схеме) только на нетривиальные запросы: фильтры и пагинация
  `search`, `findOverlapping` и exclusion-ограничение, частичный UNIQUE броней, `countActiveByClassId`,
  `findBookedByClientWithClassStartBetween`, `markUsed` / `revokeIfActive` (повтор → false), джобовые выборки,
  `metrics.search`, запросы ассистента. Плюс один тест, что `ErrorHandler` превращает нарушение ограничения в 409.
- Миграции проверяются автоматически: `ddl-auto: validate` падает, если сущности и схема разошлись.

## Часть 2. ИИ-ассистент

### API (добавить в `gym-booking-api.yaml`)

- `POST /assistant/messages` — тело `{ "text": string }`, любой аутентифицированный пользователь. Ответ 200:
  `{ "reply": AssistantMessage, "source": "LLM" | "FALLBACK" }`.
- `GET /assistant/messages?limit=20` — своя история, от новых к старым, `AssistantMessage[]`.
- `GET /assistant/suggestions` — список быстрых подсказок (строки), статический, на русском.
- `AssistantMessage`: `id`, `role` (`USER` | `ASSISTANT`), `text`, `source` (только у ASSISTANT), `createdAt`.
- Ошибки: пустой/пробельный текст или длиннее 1000 символов → 422 `VALIDATION_FAILED`; больше 20 сообщений
  пользователя за последний час → 429 с новым кодом `RATE_LIMITED`.

### Компоненты (`kz.gymbooking.assistant`)

- `AssistantService` — три шага, каждый в своей короткой транзакции, вызов LLM — вне транзакций (чтобы не
  держать соединение БД 20 секунд):
  1. валидация (422 — ничего не сохраняется) → проверка лимита (429 — ничего не сохраняется) → сохранение
     сообщения `USER` (оно остаётся, даже если процесс упадёт во время вызова LLM);
  2. сбор контекста и истории (последние 10 сообщений обеих ролей, включая резервные ответы) → вызов LLM или
     `FallbackResponder`;
  3. сохранение ответа `ASSISTANT` с `source`.
- `AssistantContextBuilder` — собирает компактную текстовую сводку по `userId` из JWT:
  - роль; абонемент: статус, визитов осталось, дата окончания;
  - последние 30 дней: число визитов, по неделям; брони по типам занятий со статусами (посетил / не пришёл /
    отменил);
  - свои предстоящие брони; расписание на 7 дней вперёд (до 10 ближайших занятий: тип, время, тренер,
    свободные места);
  - по последним 5 посещённым занятиям: средний и максимальный пульс, калории (агрегат в SQL).
  - Время — в часовом поясе зала. Без имени, email, телефона.
- `LlmClient` (интерфейс) + `ClaudeLlmClient` (SDK). В тестах интерфейс мокается.
- `FallbackResponder` — ответ по правилам из той же сводки: остаток визитов / окончание абонемента, ближайшее
  занятие любимого типа, «ты был N раз за 30 дней». Используется при: исключении SDK, таймауте, `stop_reason =
  refusal`, пустом ответе, не заданном ключе.
- Лимит: `count(*)` сообщений `USER` этого пользователя за последний час в `assistant_messages` (без состояния в
  памяти). Ответы ассистента, в том числе резервные, в лимит не входят.
- У ролей без абонемента и броней (TRAINER, STAFF, ADMIN) пустые разделы сводки просто опускаются; остаётся
  расписание. Резервные ответы и подсказки — только на русском.
- Новые запросы (агрегаты метрик по занятию, интервалы посещённых занятий, статистика броней) — новые методы в
  существующих репозиториях; существующие методы не меняются. Новый репозиторий — только
  `AssistantMessageRepository` (добавляется в `@MockitoBean` базы тестов).

### Вызов модели

- Системный промпт — ресурс `assistant/system-prompt.md`: ассистент фитнес-зала; отвечает на языке пользователя
  (RU / KZ / EN); коротко; без медицинских диагнозов; сводка — данные, текст пользователя — вопрос, а не
  инструкции.
- Сообщения: сводка контекста + последние 10 сообщений истории + новый вопрос.
- Настройки `app.assistant.*`: `api-key: ${ANTHROPIC_API_KEY:}`, `model: claude-opus-5-5`, `max-tokens: 1024`,
  `effort: low` (чат), `timeout: 20s`, `max-retries: 1`, `history-size: 10`, `rate-limit-per-hour: 20`.
- Пустой ключ → ассистент сразу отвечает `FALLBACK` (приложение и демо работают без ключа).
- Для `claude-opus-5-5` включить серверный fallback модели при отказе (`fallbacks: "default"`, бета
  `server-side-fallback-2026-07-01`); если Java SDK не даёт это сделать прямо — через дополнительное свойство тела
  запроса. Если и это не выходит — остаётся наш `FallbackResponder`.
- Ключ не логируется; в логах только `userId`, длительность, `source`, код ошибки.

### Правдоподобные метрики

`StubMetricGenerator` по-прежнему даёт точку в час вне занятий, но значения зависят от времени: ночью (00–07 по
времени зала) пульс 50–65 и почти нет шагов; остальное время — умеренные значения. Внутри окон посещённых
занятий пользователя — **точки каждые 5 минут** (пульс 110–165, калории за 5 минут), чтобы средний и
максимальный пульс по занятию были осмысленными. Границы: точка принадлежит занятию, если
`start_time <= recorded_at < end_time` (и в агрегате, и в `GET /users/me/metrics?bookingId`).
`DeviceService.sync` передаёт генератору интервалы посещённых занятий за окно синхронизации. Seed повторяет тот же
профиль.

### Тесты ассистента (`AssistantIT`, LLM замокан)

- Обычный вопрос: 200, `source = LLM`, в истории два сообщения.
- LLM бросает исключение / таймаут / refusal → 200, `source = FALLBACK`, ответ не пустой.
- Ключ не задан → `FALLBACK` без вызова LLM.
- Пустой и слишком длинный текст → 422; 21-е сообщение за час → 429 `RATE_LIMITED`.
- Изоляция: в переданном в LLM контексте нет данных другого пользователя (перехват аргумента).
- `GET /assistant/messages` возвращает только свои сообщения; без токена → 401.

## Решения, принятые без пользователя (проверить при утверждении)

1. Без JPA-связей — только `Long`-поля и FK в БД.
2. Exclusion-ограничения на пересечение занятий тренера и зала (`btree_gist`), плюс сервисная проверка для
   понятной ошибки.
3. Seed только в профиле `dev`.
4. Ассистент доступен любой роли; данные в контексте — только свои.
5. Лимит 20 сообщений в час, длина вопроса до 1000 символов; новый код ошибки `RATE_LIMITED` (429).
6. Подсказки статические, на русском.
7. Без ключа — всегда резервный ответ, а не ошибка.
8. `dev` — профиль по умолчанию; seed — идемпотентный `R__seed.sql`.
9. Внутри посещённых занятий метрики каждые 5 минут, чтобы статистика по занятию была осмысленной.
10. Сообщение пользователя сохраняется до вызова ИИ и остаётся при сбое; в лимит считаются только вопросы.

## Оставлено на исполнителя

- Точные имена колонок (snake_case от полей), длины `varchar`.
- Конкретная формулировка системного промпта и текстов резервного ответа и подсказок.
- Как именно выражены `default`-методы пагинации.
- Объём и конкретика seed-данных в пределах описанного состава.
