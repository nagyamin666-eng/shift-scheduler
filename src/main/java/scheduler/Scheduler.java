package scheduler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides who works each shift.
 *
 * <p>It is a greedy algorithm with a repair step. The hardest shifts to fill go first, and each one
 * goes to the available person with the fewest hours so far. If nobody is available, it tries to free
 * someone by handing one of their shifts to a colleague.
 */
public class Scheduler {
    static final int MIN_REST_HOURS = 10;

    private final List<Employee> employees;
    private final Map<Employee, List<Shift>> worklist = new HashMap<>();

    public Scheduler(List<Employee> employees) {
        this.employees = employees;
    }

    /** Returns who works each shift. Shifts that can't be covered are left out of the map. */
    public Map<Shift, Employee> plan(List<Shift> shifts) {
        worklist.clear();
        for (Employee employee : employees) {
            worklist.put(employee, new ArrayList<>());
        }

        List<Shift> hardestFirst = new ArrayList<>(shifts);
        hardestFirst.sort(Comparator.comparingLong(this::countQualified).thenComparing(Shift::start));

        for (Shift shift : hardestFirst) {
            Employee employee = findAvailable(shift);
            if (employee == null) {
                employee = freeSomeoneFor(shift);
            }
            if (employee != null) {
                worklist.get(employee).add(shift);
            }
        }

        Map<Shift, Employee> plan = new HashMap<>();
        worklist.forEach((employee, theirs) -> theirs.forEach(shift -> plan.put(shift, employee)));
        return plan;
    }

    private long countQualified(Shift shift) {
        return employees.stream().filter(employee -> isQualified(employee, shift)).count();
    }

    /** The available person with the fewest hours that week, or null if there is nobody. */
    private Employee findAvailable(Shift shift) {
        return employees.stream()
                .filter(employee -> canWork(employee, shift))
                .min(Comparator.comparingDouble(employee -> hoursInWeekOf(employee, shift)))
                .orElse(null);
    }

    /**
     * Looks for someone who could take this shift if one of their other shifts went to a colleague.
     * Moves that other shift and returns the person, or returns null if no such move exists.
     */
    private Employee freeSomeoneFor(Shift shift) {
        for (Employee employee : employees) {
            if (!isQualified(employee, shift)) {
                continue;
            }
            List<Shift> theirs = worklist.get(employee);
            for (Shift other : List.copyOf(theirs)) {
                theirs.remove(other);
                if (canWork(employee, shift)) {
                    // Pretend the new shift is theirs, so they can't be picked for the old one too.
                    theirs.add(shift);
                    Employee colleague = findAvailable(other);
                    theirs.remove(shift);
                    if (colleague != null) {
                        worklist.get(colleague).add(other);
                        return employee;
                    }
                }
                theirs.add(other);
            }
        }
        return null;
    }

    /** Rules that never change during planning: the right role, and not on time off. */
    private boolean isQualified(Employee employee, Shift shift) {
        return employee.role().equals(shift.role())
                && employee.timeOff().stream().noneMatch(shift::touches);
    }

    /** All the rules, including the ones that depend on what the person is already working. */
    private boolean canWork(Employee employee, Shift shift) {
        return isQualified(employee, shift)
                && hoursInWeekOf(employee, shift) + shift.hours() <= employee.maxHours()
                && worklist.get(employee).stream().allMatch(other -> hasRestBetween(other, shift));
    }

    private double hoursInWeekOf(Employee employee, Shift shift) {
        return worklist.get(employee).stream()
                .filter(other -> other.week().equals(shift.week()))
                .mapToDouble(Shift::hours)
                .sum();
    }

    static boolean hasRestBetween(Shift a, Shift b) {
        return !a.end().plusHours(MIN_REST_HOURS).isAfter(b.start())
                || !b.end().plusHours(MIN_REST_HOURS).isAfter(a.start());
    }
}
