CREATE TABLE employees (
    id        INTEGER PRIMARY KEY,
    name      TEXT    NOT NULL UNIQUE,
    role      TEXT    NOT NULL,
    max_hours INTEGER NOT NULL CHECK (max_hours > 0)  -- per week
);

CREATE TABLE time_off (
    employee_id INTEGER NOT NULL REFERENCES employees (id),
    day         TEXT    NOT NULL,                     -- 2027-01-04
    PRIMARY KEY (employee_id, day)
);

CREATE TABLE shifts (
    id        INTEGER PRIMARY KEY,
    role      TEXT NOT NULL,
    starts_at TEXT NOT NULL,                          -- 2027-01-04T07:00
    ends_at   TEXT NOT NULL,
    CHECK (ends_at > starts_at)
);

-- shift_id is the primary key, so a shift can never have two people.
CREATE TABLE assignments (
    shift_id    INTEGER PRIMARY KEY REFERENCES shifts (id),
    employee_id INTEGER NOT NULL REFERENCES employees (id)
);
