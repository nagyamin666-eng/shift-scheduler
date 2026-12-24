package scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SchedulerTest {
    private static final LocalDate MONDAY = LocalDate.of(2027, 1, 4);

    private static Employee cook(int id, int maxHours, LocalDate... timeOff) {
        return new Employee(id, "Cook " + id, "cook", maxHours, Set.of(timeOff));
    }

    private static Shift shift(int id, LocalDate day, int startHour, int hours) {
        LocalDateTime start = day.atTime(startHour, 0);
        return new Shift(id, "cook", start, start.plusHours(hours));
    }

    @Test
    void sharesShiftsEvenly() {
        Employee a = cook(1, 40);
        Employee b = cook(2, 40);
        Map<Shift, Employee> plan = new Scheduler(List.of(a, b)).plan(List.of(
                shift(1, MONDAY, 8, 8), shift(2, MONDAY.plusDays(1), 8, 8)));
        assertEquals(Set.of(a, b), Set.copyOf(plan.values()));
    }

    @Test
    void ignoresPeopleWithAnotherRole() {
        Employee waiter = new Employee(1, "Waiter", "waiter", 40, Set.of());
        assertTrue(new Scheduler(List.of(waiter)).plan(List.of(shift(1, MONDAY, 8, 8))).isEmpty());
    }

    @Test
    void respectsTimeOffAfterMidnight() {
        Shift overnight = shift(1, MONDAY, 20, 8); // Ends at 04:00 on Tuesday.
        Employee offOnTuesday = cook(1, 40, MONDAY.plusDays(1));
        assertTrue(new Scheduler(List.of(offOnTuesday)).plan(List.of(overnight)).isEmpty());
    }

    @Test
    void limitsHoursPerWeekNotInTotal() {
        List<Shift> shifts = List.of(
                shift(1, MONDAY, 8, 8),
                shift(2, MONDAY.plusDays(2), 8, 8),
                shift(3, MONDAY.plusDays(7), 8, 8));
        Map<Shift, Employee> plan = new Scheduler(List.of(cook(1, 8))).plan(shifts);
        assertEquals(Set.of(1, 3), plan.keySet().stream().map(Shift::id).collect(Collectors.toSet()));
    }

    @Test
    void requiresTenHoursOfRest() {
        Shift evening = shift(1, MONDAY, 14, 8); // Ends at 22:00.
        assertFalse(Scheduler.hasRestBetween(evening, shift(2, MONDAY.plusDays(1), 7, 8)));
        assertTrue(Scheduler.hasRestBetween(evening, shift(3, MONDAY.plusDays(1), 8, 8)));
        assertTrue(Scheduler.hasRestBetween(shift(3, MONDAY.plusDays(1), 8, 8), evening));
    }

    @Test
    void movesAShiftToFreeSomeoneUp() {
        // Everyone can work one shift. Monday goes to A and Tuesday to C, which leaves nobody
        // for Wednesday: B is off. The way out is to give Monday to B and Wednesday to A.
        LocalDate tuesday = MONDAY.plusDays(1);
        LocalDate wednesday = MONDAY.plusDays(2);
        Employee a = cook(1, 8);
        Employee b = cook(2, 8, tuesday, wednesday);
        Employee c = cook(3, 8, MONDAY);
        Shift first = shift(1, MONDAY, 8, 8);
        Shift second = shift(2, tuesday, 8, 8);
        Shift third = shift(3, wednesday, 8, 8);
        assertEquals(Map.of(first, b, second, c, third, a),
                new Scheduler(List.of(a, b, c)).plan(List.of(first, second, third)));
    }

    @Test
    void neverBreaksARuleOnRandomWeeks() {
        Random random = new Random(1);
        for (int round = 0; round < 300; round++) {
            List<Employee> employees = new ArrayList<>();
            for (int id = 1; id <= 5; id++) {
                employees.add(cook(id, 16 + random.nextInt(25), MONDAY.plusDays(random.nextInt(7))));
            }
            List<Shift> shifts = new ArrayList<>();
            for (int id = 1; id <= 20; id++) {
                shifts.add(shift(id, MONDAY.plusDays(random.nextInt(7)), random.nextInt(24), 4 + random.nextInt(6)));
            }
            checkRules(new Scheduler(employees).plan(shifts));
        }
    }

    private static void checkRules(Map<Shift, Employee> plan) {
        plan.forEach((shift, employee) -> {
            assertTrue(employee.timeOff().stream().noneMatch(shift::touches));
            double hours = 0;
            for (Map.Entry<Shift, Employee> other : plan.entrySet()) {
                if (other.getValue().equals(employee)) {
                    hours += other.getKey().week().equals(shift.week()) ? other.getKey().hours() : 0;
                    assertTrue(other.getKey().equals(shift) || Scheduler.hasRestBetween(other.getKey(), shift));
                }
            }
            assertTrue(hours <= employee.maxHours());
        });
    }
}
