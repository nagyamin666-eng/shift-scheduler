package scheduler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/** Reads the command line and calls the right part of the program. */
public class Main {
    private static final String FILE = "shifts.db";
    private static final String HELP = """
            Commands:
              setup                              create an empty database
              setup sample                       create a database with a sample week
              add-employee NAME ROLE MAX_HOURS   max hours are per week
              add-shift ROLE START END           times look like 2027-01-04T07:00
              time-off NAME DAY                  days look like 2027-01-04
              plan                               assign people to every shift
              schedule                           show who works when
              hours                              show hours per person per week
            """;

    public static void main(String[] args) {
        try {
            run(args);
        } catch (DateTimeParseException e) {
            fail("I can't read the date \"" + e.getParsedString() + "\". Use 2027-01-04 or 2027-01-04T07:00.");
        } catch (NumberFormatException e) {
            fail("Max hours must be a whole number.");
        } catch (SQLException | IOException e) {
            fail("Database problem: " + e.getMessage());
        }
    }

    private static void run(String[] args) throws SQLException, IOException {
        // The command and its number of values, for example "time-off 2".
        String command = args.length == 0 ? "help" : args[0] + " " + (args.length - 1);

        if (command.equals("setup 0") || (command.equals("setup 1") && args[1].equals("sample"))) {
            setup(args.length == 2);
            return;
        }
        if (!List.of("add-employee 3", "add-shift 3", "time-off 2", "plan 0", "schedule 0", "hours 0")
                .contains(command)) {
            System.out.print(HELP);
            return;
        }
        if (!Files.exists(Path.of(FILE))) {
            fail("There is no database yet. Run \"setup\" or \"setup sample\" first.");
        }

        try (Database database = new Database(FILE)) {
            switch (args[0]) {
                case "add-employee" -> {
                    database.addEmployee(args[1], args[2], Integer.parseInt(args[3]));
                    System.out.println("Added " + args[1] + ".");
                }
                case "add-shift" -> {
                    database.addShift(args[1], LocalDateTime.parse(args[2]), LocalDateTime.parse(args[3]));
                    System.out.println("Added the shift.");
                }
                case "time-off" -> {
                    if (!database.addTimeOff(args[1], LocalDate.parse(args[2]))) {
                        fail("There is no employee called " + args[1] + ".");
                    }
                    System.out.println("Saved. Run \"plan\" to update the schedule.");
                }
                case "plan" -> plan(database);
                case "schedule" -> System.out.print(database.scheduleReport());
                case "hours" -> System.out.print(database.hoursReport());
            }
        }
    }

    private static void setup(boolean withSample) throws SQLException, IOException {
        if (Files.exists(Path.of(FILE))) {
            fail(FILE + " already exists. Delete it first if you want to start over.");
        }
        try (Database database = new Database(FILE)) {
            database.runScript("schema.sql");
            if (withSample) {
                database.runScript("sample.sql");
            }
        }
        System.out.println("Created " + FILE + ".");
    }

    private static void plan(Database database) throws SQLException {
        List<Shift> shifts = database.loadShifts();
        Map<Shift, Employee> plan = new Scheduler(database.loadEmployees()).plan(shifts);
        database.savePlan(plan);
        System.out.println("Covered " + plan.size() + " of " + shifts.size() + " shifts.");
    }

    private static void fail(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
