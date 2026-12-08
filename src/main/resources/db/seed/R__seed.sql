-- Dev seed data (profile "dev" only). Dev password for every account: password123 (BCrypt hash below).
-- Idempotent: skipped when the admin user already exists. Times are relative to now().
DO $$
DECLARE
    pwd   constant text := '$2a$10$taz6cJqkTFnPh4hvFICC7.KoGY7Fla4QaP/Cljo9xLWLdoKrAUP.u';
    gym   constant text := 'Asia/Almaty';
    today date := (now() AT TIME ZONE 'Asia/Almaty')::date;
    t1 bigint;
    t2 bigint;
    dev bigint;
    client bigint;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM users WHERE email = 'admin@gym.kz') THEN

        INSERT INTO users (email, password_hash, full_name, phone, role, created_at) VALUES
            ('admin@gym.kz',    pwd, 'Admin Adminov',    '+77010000001', 'ADMIN',   now() - interval '90 days'),
            ('staff@gym.kz',    pwd, 'Sveta Reception',  '+77010000002', 'STAFF',   now() - interval '90 days'),
            ('trainer1@gym.kz', pwd, 'Dana Serikova',    '+77010000003', 'TRAINER', now() - interval '90 days'),
            ('trainer2@gym.kz', pwd, 'Marat Omarov',     '+77010000004', 'TRAINER', now() - interval '90 days'),
            ('client@gym.kz',   pwd, 'Aruzhan Bekova',   '+77011234567', 'CLIENT',  now() - interval '60 days'),
            ('client2@gym.kz',  pwd, 'Timur Nurlanov',   '+77011234568', 'CLIENT',  now() - interval '45 days'),
            ('client3@gym.kz',  pwd, 'Aigerim Sadykova', '+77011234569', 'CLIENT',  now() - interval '100 days');

        INSERT INTO trainers (user_id, bio)
        SELECT id, 'Yoga and pilates instructor, 8 years of experience' FROM users WHERE email = 'trainer1@gym.kz';
        INSERT INTO trainers (user_id, bio)
        SELECT id, 'Strength and HIIT coach, former national team athlete' FROM users WHERE email = 'trainer2@gym.kz';
        SELECT t.id INTO t1 FROM trainers t JOIN users u ON u.id = t.user_id WHERE u.email = 'trainer1@gym.kz';
        SELECT t.id INTO t2 FROM trainers t JOIN users u ON u.id = t.user_id WHERE u.email = 'trainer2@gym.kz';
        INSERT INTO trainer_specializations (trainer_id, specialization) VALUES
            (t1, 'yoga'), (t1, 'pilates'), (t2, 'strength'), (t2, 'hiit');

        INSERT INTO membership_plans (name, duration_days, visit_limit, price) VALUES
            ('Monthly Unlimited', 30, NULL, 25000),
            ('12 Visits', 60, 12, 18000),
            ('Quarterly Unlimited', 90, NULL, 60000);

        INSERT INTO memberships (client_id, plan_id, start_date, end_date, visits_left, status)
        SELECT u.id, p.id, today - 10, today + 50, 7, 'ACTIVE'
        FROM users u, membership_plans p WHERE u.email = 'client@gym.kz' AND p.name = '12 Visits';
        INSERT INTO memberships (client_id, plan_id, start_date, end_date, visits_left, status)
        SELECT u.id, p.id, today - 5, today + 25, NULL, 'ACTIVE'
        FROM users u, membership_plans p WHERE u.email = 'client2@gym.kz' AND p.name = 'Monthly Unlimited';
        INSERT INTO memberships (client_id, plan_id, start_date, end_date, visits_left, status)
        SELECT u.id, p.id, today - 90, today - 60, NULL, 'EXPIRED'
        FROM users u, membership_plans p WHERE u.email = 'client3@gym.kz' AND p.name = 'Monthly Unlimited';

        -- Classes: past 4 weeks and next 2 weeks. Slots never overlap in time of day, rooms and trainers are distinct.
        -- Past classes are FINISHED (every 9th day before today is CANCELLED), future ones SCHEDULED.
        INSERT INTO gym_classes (name, type, trainer_id, start_time, duration_min, end_time, room, capacity, status,
                                 cancel_reason)
        SELECT s.name, s.type, CASE s.trainer WHEN 1 THEN t1 ELSE t2 END, st.start_time, s.dur,
               st.start_time + s.dur * interval '1 minute', s.room, s.cap,
               CASE WHEN st.start_time + s.dur * interval '1 minute' < now() THEN
                         CASE WHEN d.d < 0 AND d.d % 9 = 0 THEN 'CANCELLED' ELSE 'FINISHED' END
                    ELSE 'SCHEDULED' END,
               CASE WHEN d.d < 0 AND d.d % 9 = 0 AND st.start_time + s.dur * interval '1 minute' < now()
                    THEN 'Trainer is ill' END
        FROM generate_series(-28, 14) AS d(d)
        CROSS JOIN (VALUES
            ('Morning Yoga',     'yoga',     1, 8,  0,  60, 'Hall A', 15, ARRAY[1,3,5,6]),
            ('HIIT Express',     'hiit',     2, 10, 0,  45, 'Hall B', 20, ARRAY[2,4]),
            ('Evening Strength', 'strength', 2, 18, 30, 60, 'Hall B', 12, ARRAY[2,4,6]),
            ('Pilates Flow',     'pilates',  1, 19, 0,  45, 'Hall A', 15, ARRAY[1,3])
        ) AS s(name, type, trainer, hh, mm, dur, room, cap, dows)
        CROSS JOIN LATERAL (
            SELECT ((today + d.d) + make_time(s.hh, s.mm, 0)) AT TIME ZONE 'Asia/Almaty' AS start_time
        ) st
        WHERE extract(isodow FROM today + d.d)::int = ANY (s.dows);

        -- Bookings. Past classes: ATTENDED mostly, some NO_SHOW / CANCELLED. Upcoming week: BOOKED.
        INSERT INTO bookings (client_id, class_id, status, booked_at, cancelled_at, checked_in_at)
        SELECT u.id, c.id, b.status,
               c.start_time - interval '2 days',
               CASE WHEN b.status = 'CANCELLED' THEN c.start_time - interval '1 day' END,
               CASE WHEN b.status = 'ATTENDED' THEN c.start_time - interval '10 minutes' END
        FROM (VALUES ('client@gym.kz',  'yoga',     5, 7),
                     ('client@gym.kz',  'hiit',     6, 8),
                     ('client2@gym.kz', 'strength', 4, 9),
                     ('client2@gym.kz', 'hiit',     7, 11),
                     ('client3@gym.kz', 'yoga',     3, 10),
                     ('client3@gym.kz', 'pilates',  4, 6)) AS cfg(email, type, noshow_mod, cancel_mod)
        JOIN users u ON u.email = cfg.email
        JOIN gym_classes c ON c.type = cfg.type AND c.status IN ('FINISHED', 'SCHEDULED')
        CROSS JOIN LATERAL (
            SELECT CASE WHEN c.status = 'SCHEDULED' THEN 'BOOKED'
                        WHEN c.id % cfg.cancel_mod = 0 THEN 'CANCELLED'
                        WHEN c.id % cfg.noshow_mod = 0 THEN 'NO_SHOW'
                        ELSE 'ATTENDED' END AS status
        ) b
        WHERE c.status = 'FINISHED' OR c.start_time < now() + interval '7 days';

        INSERT INTO visits (user_id, gate, checked_in_at, booking_id)
        SELECT b.client_id, 'main', b.checked_in_at, b.id FROM bookings b WHERE b.status = 'ATTENDED';

        -- Demo client's watch with 14 days of readings (same profile as StubMetricGenerator).
        SELECT id INTO client FROM users WHERE email = 'client@gym.kz';
        INSERT INTO devices (user_id, provider, name, status, connected_at, last_sync_at)
        VALUES (client, 'stub', 'Demo Watch', 'CONNECTED', now() - interval '14 days', now())
        RETURNING id INTO dev;

        -- Hourly points outside attended classes: night (gym-local hours 0..6) is calm, daytime is active.
        INSERT INTO metrics (user_id, device_id, type, value, unit, recorded_at)
        SELECT client, dev, m.type,
               floor(random() * (CASE WHEN night THEN m.night_hi ELSE m.day_hi END
                                 - CASE WHEN night THEN m.night_lo ELSE m.day_lo END + 1))
                   + CASE WHEN night THEN m.night_lo ELSE m.day_lo END,
               m.unit, h.h
        FROM generate_series(date_trunc('hour', now() - interval '14 days') + interval '1 hour',
                             now(), interval '1 hour') AS h(h)
        CROSS JOIN LATERAL (SELECT extract(hour FROM h.h AT TIME ZONE 'Asia/Almaty') <= 6 AS night) n(night)
        CROSS JOIN (VALUES ('HEART_RATE', 'bpm',   50, 65, 70, 100),
                           ('STEPS',      'steps',  0, 50,  0, 1500),
                           ('CALORIES',   'kcal',  20, 60, 20, 150)) AS m(type, unit, night_lo, night_hi, day_lo, day_hi)
        WHERE NOT EXISTS (
            SELECT 1 FROM bookings b JOIN gym_classes c ON c.id = b.class_id
            WHERE b.client_id = client AND b.status = 'ATTENDED'
              AND h.h >= c.start_time AND h.h < c.end_time);

        -- Dense points every 5 minutes inside attended classes: start <= t < end.
        INSERT INTO metrics (user_id, device_id, type, value, unit, recorded_at)
        SELECT client, dev, m.type, floor(random() * (m.hi - m.lo + 1)) + m.lo, m.unit, p.t
        FROM bookings b
        JOIN gym_classes c ON c.id = b.class_id
        CROSS JOIN LATERAL generate_series(c.start_time, c.end_time - interval '1 second',
                                           interval '5 minutes') AS p(t)
        CROSS JOIN (VALUES ('HEART_RATE', 'bpm', 110, 165),
                           ('STEPS',      'steps', 0, 60),
                           ('CALORIES',   'kcal', 10, 35)) AS m(type, unit, lo, hi)
        WHERE b.client_id = client AND b.status = 'ATTENDED'
          AND p.t > now() - interval '14 days' AND p.t <= now();

    END IF;
END $$;

INSERT INTO badges (code, name, description)
VALUES
    ('FIRST_WORKOUT', 'First workout', 'Completed the first workout'),
    ('WORKOUT_STREAK_7', 'Seven-workout streak', 'Completed workouts for 7 consecutive days'),
    ('FIRST_CLASS_ATTENDANCE', 'First class', 'Attended the first gym class'),
    ('CLASS_STREAK_5', 'Five-class streak', 'Attended gym classes for 5 consecutive days')
ON CONFLICT (code) DO UPDATE
SET name = EXCLUDED.name,
    description = EXCLUDED.description;

-- Demo data for GET /demo/training-chart (team's training module): one user with a month of workouts.
INSERT INTO users (email, password_hash, full_name, role, created_at)
SELECT 'demo-chart@gym.local', '$2a$10$taz6cJqkTFnPh4hvFICC7.KoGY7Fla4QaP/Cljo9xLWLdoKrAUP.u', 'Demo Chart User', 'CLIENT', now()
WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'demo-chart@gym.local');

INSERT INTO workout_sessions (user_id, started_at, duration_min, status, completed_at, notes)
SELECT u.id, s.started_at, s.duration_min, 'COMPLETED', s.started_at + s.duration_min * INTERVAL '1 minute', 'Demo chart data'
FROM users u
CROSS JOIN (VALUES
    ((CURRENT_DATE - 28 + TIME '08:00') AT TIME ZONE 'UTC', 55),
    ((CURRENT_DATE - 21 + TIME '18:00') AT TIME ZONE 'UTC', 60),
    ((CURRENT_DATE - 14 + TIME '08:00') AT TIME ZONE 'UTC', 50),
    ((CURRENT_DATE - 7 + TIME '18:00') AT TIME ZONE 'UTC', 65),
    ((CURRENT_DATE - 3 + TIME '08:00') AT TIME ZONE 'UTC', 45),
    ((CURRENT_DATE - 1 + TIME '18:00') AT TIME ZONE 'UTC', 55),
    ((CURRENT_DATE + TIME '08:00') AT TIME ZONE 'UTC', 60)
) AS s(started_at, duration_min)
WHERE u.email = 'demo-chart@gym.local'
ON CONFLICT (user_id, started_at) DO NOTHING;

INSERT INTO workout_exercises (workout_id, exercise_id, sets_count, reps_per_set, weight_kg)
SELECT w.id, e.id, s.sets_count, s.reps_per_set, s.weight_kg
FROM (VALUES
    (CURRENT_DATE - 28 + TIME '08:00', 'Bench Press', 4, 8, 50.00),
    (CURRENT_DATE - 28 + TIME '08:00', 'Lat Pulldown', 3, 10, 40.00),
    (CURRENT_DATE - 28 + TIME '08:00', 'Squat', 4, 8, 60.00),
    (CURRENT_DATE - 21 + TIME '18:00', 'Push-Up', 3, 12, 0.00),
    (CURRENT_DATE - 21 + TIME '18:00', 'Shoulder Press', 3, 10, 20.00),
    (CURRENT_DATE - 21 + TIME '18:00', 'Biceps Curl', 3, 12, 10.00),
    (CURRENT_DATE - 14 + TIME '08:00', 'Squat', 4, 10, 65.00),
    (CURRENT_DATE - 14 + TIME '08:00', 'Lat Pulldown', 4, 10, 42.50),
    (CURRENT_DATE - 14 + TIME '08:00', 'Bench Press', 4, 8, 52.50),
    (CURRENT_DATE - 7 + TIME '18:00', 'Shoulder Press', 4, 8, 22.50),
    (CURRENT_DATE - 7 + TIME '18:00', 'Push-Up', 4, 12, 0.00),
    (CURRENT_DATE - 7 + TIME '18:00', 'Biceps Curl', 3, 12, 12.50),
    (CURRENT_DATE - 3 + TIME '08:00', 'Bench Press', 4, 8, 55.00),
    (CURRENT_DATE - 3 + TIME '08:00', 'Lat Pulldown', 3, 10, 45.00),
    (CURRENT_DATE - 3 + TIME '08:00', 'Squat', 4, 8, 70.00),
    (CURRENT_DATE - 1 + TIME '18:00', 'Shoulder Press', 4, 10, 22.50),
    (CURRENT_DATE - 1 + TIME '18:00', 'Biceps Curl', 4, 12, 12.50),
    (CURRENT_DATE + TIME '08:00', 'Push-Up', 4, 15, 0.00),
    (CURRENT_DATE + TIME '08:00', 'Squat', 4, 10, 70.00),
    (CURRENT_DATE + TIME '08:00', 'Bench Press', 4, 8, 55.00)
) AS s(workout_time, exercise_name, sets_count, reps_per_set, weight_kg)
JOIN users u ON u.email = 'demo-chart@gym.local'
JOIN workout_sessions w ON w.user_id = u.id AND w.started_at = s.workout_time AT TIME ZONE 'UTC'
JOIN exercises e ON e.name = s.exercise_name
ON CONFLICT (workout_id, exercise_id) DO NOTHING;
