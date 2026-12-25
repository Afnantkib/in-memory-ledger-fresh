# In-memory account ledger

This is a small in-memory ledger core. It has no web layer, database, or UI.

## Requirements

- Java 21
- Maven

## Run the tests

```bash
export JAVA_HOME=/path/to/jdk-21
mvn test
```

At this stage the suite only checks that the project runs on Java 21 and that SnakeYAML is on the classpath.

## Documents

- `NUMBERS.md` — every constant, and why that value was chosen
- `ARCHITECTURE.md` — what this core does, and what it does not do
- `WORKLOG.md` — real timestamps from the build
- `AMBIGUITIES.md` — places where the statement could be read in more than one way
- `REJECTED.md` — acceptance criteria and approaches that were refused, and why
