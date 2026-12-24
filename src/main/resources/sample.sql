-- One week at a made-up cafe.
INSERT INTO employees (name, role, max_hours) VALUES
    ('Amira', 'barista', 40),
    ('Ben',   'barista', 32),
    ('Chloe', 'barista', 24),
    ('Dan',   'barista', 24),
    ('Elif',  'cook',    40),
    ('Farid', 'cook',    24);

INSERT INTO time_off (employee_id, day)
SELECT id, '2027-01-09' FROM employees WHERE name IN ('Amira', 'Elif');

INSERT INTO time_off (employee_id, day)
SELECT id, '2027-01-05' FROM employees WHERE name IN ('Ben', 'Dan');

-- Every day needs a morning barista, an evening barista and a cook.
WITH RECURSIVE days (day) AS (
    SELECT '2027-01-04'
    UNION ALL
    SELECT date(day, '+1 day') FROM days WHERE day < '2027-01-10'
),
daily_shifts (role, start_time, end_time) AS (
    VALUES ('barista', 'T07:00', 'T15:00'),
           ('barista', 'T14:00', 'T22:00'),
           ('cook',    'T08:00', 'T16:00')
)
INSERT INTO shifts (role, starts_at, ends_at)
SELECT role, day || start_time, day || end_time
FROM days CROSS JOIN daily_shifts
ORDER BY day, start_time;
