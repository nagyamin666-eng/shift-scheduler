package scheduler;

import java.time.LocalDate;
import java.util.Set;

public record Employee(int id, String name, String role, int maxHours, Set<LocalDate> timeOff) {
}
