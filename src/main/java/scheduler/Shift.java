package scheduler;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

public record Shift(int id, String role, LocalDateTime start, LocalDateTime end) {

    public double hours() {
        return Duration.between(start, end).toMinutes() / 60.0;
    }

    /** The Monday of the week this shift starts in. */
    public LocalDate week() {
        return start.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** True if any part of the shift falls on the given day. */
    public boolean touches(LocalDate day) {
        return start.isBefore(day.plusDays(1).atStartOfDay()) && end.isAfter(day.atStartOfDay());
    }
}
