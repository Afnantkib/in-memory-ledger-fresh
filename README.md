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

The suite checks Java 21, SnakeYAML, and `Money`: `Currency` enum, AED 2 decimals, BHD 3 decimals, HALF_UP rounding, and the 3-part split.

## Documents

- `NUMBERS.md` — every constant, and why that value was chosen
- `ARCHITECTURE.md` — what this core does, and what it does not do
- `WORKLOG.md` — real timestamps from the build
- `AMBIGUITIES.md` — places where the statement could be read in more than one way
- `REJECTED.md` — acceptance criteria and approaches that were refused, and why
