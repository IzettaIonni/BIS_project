# Gym Booking

Система для фитнес-зала: расписание групповых занятий, запись на них, абонементы, вход в зал по QR-коду, данные с фитнес-устройств, каталог упражнений и ИИ-ассистент на базе Google Gemini (бесплатный тариф) или Claude.

Проект состоит из двух частей:

- **бэкенд**: Spring Boot 4, Java 17+, PostgreSQL, Flyway;
- **фронтенд** (`web/`): React 18, TanStack Router, Vite, Tailwind.

## Возможности

| Область | Что умеет |
|---|---|
| Аккаунт | Регистрация и вход, JWT (access на 15 мин, refresh на 30 дней с ротацией), профиль, роли `CLIENT` / `TRAINER` / `STAFF` / `ADMIN` |
| Расписание | Занятия на неделю, фильтры по тренеру, типу и наличию мест; создание, правка и отмена занятий персоналом |
| Записи | Запись на занятие и её отмена, «мои записи», список записавшихся на занятие |
| Абонементы | Тарифы, покупка, статус и остаток посещений; истекают автоматически |
| Вход по QR | Клиент открывает QR в «Мои записи» и копирует код (живёт 5 минут, одноразовый), ресепшн вставляет его в «Сканер» админ-панели: проход разрешён или запрещён с причиной, визит списывается, запись отмечается посещённой; есть журнал входов |
| Устройства | Подключение фитнес-трекеров, синхронизация, метрики (пульс, шаги, калории), график пульса во фронтенде |
| Тренировки | Группы мышц, каталог упражнений, недельный график нагрузки по группам мышц (схема тренировок и геймификации: очки, серии, бейджи) |
| ИИ-ассистент | Отвечает на вопросы о занятиях, записях и метриках пользователя. Без ключа API отвечает из данных пользователя без модели |
| Админ-панель | Сканер QR (STAFF, ADMIN), расписание на 14 дней с участниками, создание, отмена занятий и смена тренера (ADMIN), пользователи и роли (ADMIN), каталог упражнений из базы с редактированием (ADMIN) |

Пока работают только на фронтенде (хранятся в `localStorage`): конструктор тренировок, XP и бейджи, уровень и цель в профиле. Таблицы для них в базе уже есть, к API они ещё не подключены.

## Как запустить

Понадобятся Docker, JDK 17 или 21, Maven и Node.js 18+.

```bash
brew install maven node   # если ещё не установлены
```

**1. База данных** (PostgreSQL 17 в Docker). По умолчанию бэкенд ждёт её на порту **5433**, чтобы не мешать локальному PostgreSQL на 5432:

```bash
DB_PORT=5433 docker compose up -d
```

**2. Бэкенд** запускается на http://localhost:8080/api/v1:

```bash
mvn spring-boot:run
```

При первом запуске Flyway создаёт схему (`db/migration`) и заливает демо-данные (`db/seed`).

Чтобы включить ИИ-ассистента, перед запуском задайте ключ Gemini (бесплатно в Google AI Studio): `export GEMINI_API_KEY=...`, или ключ Claude: `export ANTHROPIC_API_KEY=...`. Без ключа ассистент тоже работает, но отвечает по заготовленной логике.

**3. Фронтенд** запускается на http://localhost:5173:

```bash
cd web
npm install
npm run dev
```

Vite проксирует `/api` на `localhost:8080`, поэтому настраивать CORS не нужно.

**4. Вход.** У всех демо-аккаунтов пароль `password123` (только для разработки):

| Email | Роль |
|---|---|
| client@gym.kz | CLIENT: активный абонемент, история записей, устройство с метриками за 14 дней |
| client2@gym.kz, client3@gym.kz | CLIENT |
| trainer1@gym.kz, trainer2@gym.kz | TRAINER |
| staff@gym.kz | STAFF: сканер QR на входе, расписание и участники |
| admin@gym.kz | ADMIN |

### Тесты

```bash
mvn test
```

Тесты поднимают PostgreSQL через Testcontainers, поэтому Docker должен быть запущен. Сборку фронтенда с проверкой типов делает `npm run build` в `web/`.

### Настройки (переменные окружения)

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/gym` | Адрес БД |
| `DB_USER` / `DB_PASSWORD` | `gym` / `gym` | Доступ к БД, как в `docker-compose.yml` |
| `DB_PORT` | `5432` | Внешний порт контейнера в `docker-compose.yml` |
| `APP_JWT_SECRET` | dev-значение | Секрет подписи JWT, не меньше 32 байт; в продакшене обязателен |
| `GEMINI_API_KEY` | пусто | Ключ Google Gemini для ассистента; не коммитьте его |
| `GEMINI_MODEL` | `gemini-flash-lite-latest` | Модель Gemini |
| `GEMINI_BASE_URL` | `https://generativelanguage.googleapis.com` | Адрес Gemini API; из России нужен прокси, см. `deploy/gemini-proxy/`; на демо-сервере это `https://bis-gemini-proxy.vercel.app` |
| `ANTHROPIC_API_KEY` | пусто | Ключ Claude для ассистента; не коммитьте его |
| `ASSISTANT_PROVIDER` | `auto` | `gemini`, `claude` или `auto`: Gemini, если задан его ключ, иначе Claude |

Профиль `dev` включён по умолчанию и заливает демо-данные. Профиль `prod` создаёт только схему: `mvn spring-boot:run -Dspring-boot.run.profiles=prod`.

Часовой пояс зала задаёт `app.time-zone` (по умолчанию `Asia/Almaty`); от него зависит, какой день считается «сегодня» для абонементов.

## Структура проекта

```
.
├── src/main/java/kz/gymbooking/   бэкенд
│   ├── controller/   REST-эндпоинты, тонкий слой над сервисами
│   ├── service/      бизнес-логика: расписание, записи, абонементы, QR-доступ, устройства
│   ├── assistant/    ИИ-ассистент: сбор контекста, клиенты Gemini и Claude, запасные ответы, лимиты
│   ├── repository/   доступ к данным (Spring Data JPA; тренировки на JdbcTemplate)
│   ├── domain/       JPA-сущности и enum'ы
│   ├── dto/          тела запросов и ответов из контракта
│   ├── security/     JWT, роли, правила доступа
│   ├── job/          плановые задачи: завершение прошедших занятий, истечение абонементов
│   ├── error/        ошибки в формате application/problem+json
│   └── config/       часы приложения (Clock)
├── src/main/resources/
│   ├── application.yml
│   ├── db/migration/            Flyway: V1 — основная схема, V2 — тренировки и геймификация
│   ├── db/seed/R__seed.sql      демо-данные (только профиль dev)
│   └── static/gym-booking-api.yaml   OpenAPI-контракт
├── src/test/                    тесты: юнит, интеграционные (*IT), на реальной БД (Testcontainers)
├── web/                         фронтенд (React + Vite)
│   ├── src/routes/              страницы: schedule, bookings, workouts, analytics, assistant, profile, admin, login
│   ├── src/lib/api.ts           клиент API: токены, авто-refresh, ошибки
│   ├── src/lib/app-store.tsx    состояние приложения и вызовы бэкенда
│   └── src/components/          оболочка приложения и UI-компоненты
├── frontend/                    старая заготовка на Angular (не используется)
├── docs/                        требования, UI-потоки, диаграммы
└── docker-compose.yml           PostgreSQL для разработки
```

## API

Базовый адрес: `http://localhost:8080/api/v1`. Полный контракт: [`gym-booking-api.yaml`](src/main/resources/static/gym-booking-api.yaml).

Все ошибки возвращаются как `application/problem+json` с полем `code`, например `VALIDATION_FAILED`, `NOT_FOUND` или `INTERNAL_ERROR`.

| Метод | Путь | Что делает |
|---|---|---|
| POST | /auth/register, /auth/login | Регистрация и вход, возвращают пару токенов |
| POST | /auth/refresh, /auth/logout | Обновление токенов и выход |
| GET, PATCH | /users/me | Мой профиль |
| GET | /users | Список пользователей (для админа) |
| PATCH | /users/{id}/role | Смена роли |
| GET, POST, PATCH | /trainers, /trainers/{id} | Тренеры |
| GET, POST, PATCH | /classes, /classes/{id} | Расписание и занятия |
| POST | /classes/{id}/cancel | Отмена занятия |
| GET | /classes/{id}/bookings | Записи на занятие |
| POST | /bookings | Запись на занятие |
| POST | /bookings/{id}/cancel | Отмена записи |
| GET | /users/me/bookings, /bookings/{id} | Мои записи |
| GET | /membership-plans | Тарифы |
| POST | /memberships | Покупка абонемента |
| GET | /users/me/memberships | Мои абонементы |
| POST | /access/qr-token | QR-токен для входа (CLIENT) |
| POST | /access/check-in | Проверка QR на входе (STAFF, ADMIN) |
| GET | /access/visits | Журнал посещений |
| GET | /device-providers | Поддерживаемые устройства |
| GET, POST, DELETE | /users/me/devices[/{id}] | Мои устройства |
| POST | /users/me/devices/{id}/sync | Синхронизация устройства |
| GET | /users/me/metrics | Метрики (type, from, to, bookingId) |
| GET | /muscle-groups, /exercises | Группы мышц и каталог упражнений (без входа) |
| PUT | /exercises/{id} | Изменить упражнение: название, описание, группы мышц (ADMIN) |
| GET | /demo/training-chart | Демо-график нагрузки по группам мышц (interval, from, to) |
| GET, POST | /assistant/messages | История чата и вопрос ассистенту |
| GET | /assistant/suggestions | Подсказки вопросов |

## ИИ-ассистент

Ассистент работает на модели Google Gemini (REST API `generateContent`, бесплатного тарифа хватает для демо) или на Claude через официальный Java SDK Anthropic. Модель выбирается переменной `ASSISTANT_PROVIDER`. В контекст модели попадают только данные самого пользователя: его записи, абонемент и метрики. Имя, email, телефон и данные других пользователей туда не передаются.

Настройки лежат в `app.assistant.*`:

| Параметр | По умолчанию |
|---|---|
| `model` | `claude-opus-5-5` |
| `effort` | `low` |
| `timeout` | 20 с |
| `history-size` | 10 сообщений |
| `rate-limit-per-hour` | 20 вопросов на пользователя |

Если ключа нет, сеть недоступна или модель отказала, ассистент отвечает запасным ответом, собранным из данных пользователя. Такие ответы помечены `source: FALLBACK`.

## Документация

- [`docs/01_requirements_and_rules.md`](docs/01_requirements_and_rules.md) — требования и бизнес-правила
- [`docs/02_ui_flows.md`](docs/02_ui_flows.md) — пользовательские сценарии
- [`docs/03_diagrams.md`](docs/03_diagrams.md) — диаграммы

## Деплой

Сайт: http://bis-project.izettaioni.fvds.ru (демо-аккаунты те же, что в таблице выше).

Деплой делает GitHub Actions ([`.github/workflows/deploy.yml`](.github/workflows/deploy.yml)) при пуше в `master` форка `IzettaIonni/BIS_project`. Сначала прогоняются тесты бэкенда и сборка фронтенда, затем собираются образы `bis-project-api` и `bis-project-web`, копируются на сервер и запускаются через [`deploy/docker-compose.yml`](deploy/docker-compose.yml). В командном репозитории этот job пропускается, потому что ключ деплоя есть только в форке.

Свежие демо-данные (расписание строится на 14 дней вперёд от момента загрузки): Actions → «test and deploy» → Run workflow с галочкой `reset_demo`. База будет удалена и заполнена заново, зарегистрированные пользователи пропадут.

На сервере секреты лежат в `~/bis-project/.env`: `DB_PASSWORD`, `APP_JWT_SECRET`, `GEMINI_API_KEY` и `ANTHROPIC_API_KEY`. Если оба ключа пустые, ассистент отвечает запасными ответами. Домен и проксирование обслуживает общий Caddy в `~/edge`.
