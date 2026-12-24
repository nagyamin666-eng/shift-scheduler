# Shift Scheduler

A command line program that plans a week of staff shifts. Written in Java, with the data in SQLite.

It gives every shift to someone who:

- has the right role
- isn't on time off that day
- stays within their weekly hours
- gets at least 10 hours of rest between shifts

## Try it

You need Java 17 or newer and [Maven](https://maven.apache.org).

```
mvn package
java -jar target/shift-scheduler.jar setup sample
java -jar target/shift-scheduler.jar plan
java -jar target/shift-scheduler.jar hours
```

The sample is one week at a made-up cafe with six employees and 21 shifts:

```
Covered 21 of 21 shifts.

WEEK_OF     EMPLOYEE  ROLE     HOURS  MAX_HOURS
2027-01-04  Amira     barista  32.0   40
2027-01-04  Ben       barista  32.0   32
2027-01-04  Elif      cook     32.0   40
2027-01-04  Chloe     barista  24.0   24
2027-01-04  Dan       barista  24.0   24
2027-01-04  Farid     cook     24.0   24
```

If someone can't come in, add their day off and plan again:

```
java -jar target/shift-scheduler.jar time-off Chloe 2027-01-06
java -jar target/shift-scheduler.jar plan
java -jar target/shift-scheduler.jar schedule
```

Run it without a command to see everything it can do. To enter your own team, start with `setup` instead of `setup sample`, then use `add-employee` and `add-shift`.

## How it works

The planner in [`Scheduler.java`](src/main/java/scheduler/Scheduler.java) is a greedy algorithm with a repair step:

1. Sort the shifts so that the ones with the fewest qualified people go first.
2. Give each shift to the available person with the fewest hours that week.
3. If nobody is available, look for someone who could take it if one of their other shifts went to a colleague, and make that swap.

The SQL is in [`schema.sql`](src/main/resources/schema.sql) and [`Database.java`](src/main/java/scheduler/Database.java). The database enforces some rules itself: `shift_id` is the primary key of `assignments`, so a shift can never have two people. A new plan is saved in one transaction, so a failure leaves the old plan in place.

## Limits

- The repair step tries one swap at a time, so on a very tight week it can miss a plan that a full search would find. Shifts it can't cover are shown as `** NOBODY **`.
- Planning again starts from scratch, so it can change shifts that were already fine.
- Each shift needs exactly one person. For two people, add the shift twice.

## Tests

```
mvn test
```

One test plans 300 random weeks and checks that no plan breaks a rule.

## License

[MIT](LICENSE)
