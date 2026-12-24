package scheduler;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every SQL statement in the program lives here. */
public class Database implements AutoCloseable {
    private final Connection connection;

    /** Opens the database file, creating it if needed. Use ":memory:" for a temporary database. */
    public Database(String file) throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON"); // SQLite leaves this off by default.
        }
    }

    /** Runs a .sql file from src/main/resources. */
    public void runScript(String name) throws SQLException, IOException {
        String sql;
        try (InputStream in = Database.class.getResourceAsStream("/" + name)) {
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        sql = sql.replaceAll("--.*", ""); // Comments could contain semicolons.
        try (Statement statement = connection.createStatement()) {
            for (String part : sql.split(";")) {
                if (!part.isBlank()) {
                    statement.execute(part);
                }
            }
        }
    }

    public void addEmployee(String name, String role, int maxHours) throws SQLException {
        update("INSERT INTO employees (name, role, max_hours) VALUES (?, ?, ?)", name, role, maxHours);
    }

    public void addShift(String role, LocalDateTime start, LocalDateTime end) throws SQLException {
        update("INSERT INTO shifts (role, starts_at, ends_at) VALUES (?, ?, ?)",
                role, start.toString(), end.toString());
    }

    /** Returns false if there is no employee with that name. */
    public boolean addTimeOff(String name, LocalDate day) throws SQLException {
        // "OR REPLACE" makes it harmless to enter the same day twice.
        return update("""
                INSERT OR REPLACE INTO time_off (employee_id, day)
                SELECT id, ? FROM employees WHERE name = ?
                """, day.toString(), name) > 0;
    }

    public List<Employee> loadEmployees() throws SQLException {
        List<Employee> employees = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery("SELECT * FROM employees ORDER BY id")) {
            while (row.next()) {
                int id = row.getInt("id");
                employees.add(new Employee(id, row.getString("name"), row.getString("role"),
                        row.getInt("max_hours"), loadTimeOff(id)));
            }
        }
        return employees;
    }

    private Set<LocalDate> loadTimeOff(int employeeId) throws SQLException {
        Set<LocalDate> days = new HashSet<>();
        try (PreparedStatement statement =
                connection.prepareStatement("SELECT day FROM time_off WHERE employee_id = ?")) {
            statement.setInt(1, employeeId);
            ResultSet row = statement.executeQuery();
            while (row.next()) {
                days.add(LocalDate.parse(row.getString("day")));
            }
        }
        return days;
    }

    public List<Shift> loadShifts() throws SQLException {
        List<Shift> shifts = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery("SELECT * FROM shifts ORDER BY starts_at, id")) {
            while (row.next()) {
                shifts.add(new Shift(row.getInt("id"), row.getString("role"),
                        LocalDateTime.parse(row.getString("starts_at")),
                        LocalDateTime.parse(row.getString("ends_at"))));
            }
        }
        return shifts;
    }

    /** Replaces the old plan. If anything fails, the old plan is kept. */
    public void savePlan(Map<Shift, Employee> plan) throws SQLException {
        connection.setAutoCommit(false);
        try {
            update("DELETE FROM assignments");
            for (Map.Entry<Shift, Employee> entry : plan.entrySet()) {
                update("INSERT INTO assignments (shift_id, employee_id) VALUES (?, ?)",
                        entry.getKey().id(), entry.getValue().id());
            }
            connection.commit();
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    /** Every shift with the person working it. Uncovered shifts show up too. */
    public String scheduleReport() throws SQLException {
        return table("""
                SELECT substr(shifts.starts_at, 1, 10)            AS day,
                       substr(shifts.starts_at, 12)               AS start,
                       substr(shifts.ends_at, 12)                 AS end,
                       shifts.role                                AS role,
                       coalesce(employees.name, '** NOBODY **')   AS employee
                FROM shifts
                LEFT JOIN assignments ON assignments.shift_id = shifts.id
                LEFT JOIN employees   ON employees.id = assignments.employee_id
                ORDER BY shifts.starts_at, shifts.id
                """);
    }

    /** Hours per person per week, next to their limit. */
    public String hoursReport() throws SQLException {
        return table("""
                WITH worked AS (
                    SELECT assignments.employee_id,
                           date(starts_at, 'weekday 0', '-6 days') AS week,
                           (julianday(ends_at) - julianday(starts_at)) * 24 AS hours
                    FROM assignments
                    JOIN shifts ON shifts.id = assignments.shift_id
                ),
                weeks AS (
                    SELECT DISTINCT date(starts_at, 'weekday 0', '-6 days') AS week FROM shifts
                )
                SELECT weeks.week                             AS week_of,
                       employees.name                         AS employee,
                       employees.role                         AS role,
                       round(coalesce(sum(worked.hours), 0), 1) AS hours,
                       employees.max_hours                    AS max_hours
                FROM weeks
                CROSS JOIN employees
                LEFT JOIN worked ON worked.employee_id = employees.id
                                AND worked.week = weeks.week
                GROUP BY weeks.week, employees.id
                ORDER BY weeks.week, hours DESC, employees.name
                """);
    }

    private int update(String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            return statement.executeUpdate();
        }
    }

    /** Runs a query and lines the result up in columns. */
    private String table(String sql) throws SQLException {
        List<String[]> rows = new ArrayList<>();
        int[] widths;
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(sql)) {
            int columns = result.getMetaData().getColumnCount();
            widths = new int[columns];
            String[] header = new String[columns];
            for (int i = 0; i < columns; i++) {
                header[i] = result.getMetaData().getColumnLabel(i + 1).toUpperCase();
            }
            rows.add(header);
            while (result.next()) {
                String[] row = new String[columns];
                for (int i = 0; i < columns; i++) {
                    row[i] = result.getString(i + 1);
                }
                rows.add(row);
            }
        }
        for (String[] row : rows) {
            for (int i = 0; i < row.length; i++) {
                widths[i] = Math.max(widths[i], row[i].length());
            }
        }
        StringBuilder text = new StringBuilder();
        for (String[] row : rows) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < row.length; i++) {
                line.append(String.format("%-" + (widths[i] + 2) + "s", row[i]));
            }
            text.append(line.toString().stripTrailing()).append("\n");
        }
        return text.toString();
    }

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
