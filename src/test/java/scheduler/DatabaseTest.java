package scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DatabaseTest {
    private Database database;

    @BeforeEach
    void openSampleDatabase() throws Exception {
        database = new Database(":memory:");
        database.runScript("schema.sql");
        database.runScript("sample.sql");
    }

    @AfterEach
    void close() throws Exception {
        database.close();
    }

    private Map<Shift, Employee> planAndSave() throws Exception {
        Map<Shift, Employee> plan = new Scheduler(database.loadEmployees()).plan(database.loadShifts());
        database.savePlan(plan);
        return plan;
    }

    @Test
    void sampleWeekIsFullyCovered() throws Exception {
        assertEquals(21, planAndSave().size());
        assertFalse(database.scheduleReport().contains("NOBODY"));
    }

    @Test
    void uncoveredShiftsAreShown() throws Exception {
        assertTrue(database.scheduleReport().contains("NOBODY")); // Nothing is planned yet.
    }

    @Test
    void timeOffIsSavedOnce() throws Exception {
        LocalDate day = LocalDate.of(2027, 1, 6);
        assertTrue(database.addTimeOff("Ben", day));
        assertTrue(database.addTimeOff("Ben", day));
        assertFalse(database.addTimeOff("Nobody", day));
        Employee ben = database.loadEmployees().get(1);
        assertEquals(2, ben.timeOff().size());
    }

    @Test
    void hoursReportMatchesThePlan() throws Exception {
        Map<Shift, Employee> plan = planAndSave();
        String report = database.hoursReport();
        for (Employee employee : database.loadEmployees()) {
            double hours = plan.entrySet().stream()
                    .filter(entry -> entry.getValue().id() == employee.id())
                    .mapToDouble(entry -> entry.getKey().hours())
                    .sum();
            String line = report.lines().filter(l -> l.contains(employee.name())).findFirst().orElseThrow();
            assertEquals(hours, Double.parseDouble(line.split("\\s+")[3]));
        }
    }
}
