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

The suite checks Java 21, SnakeYAML, `Money`, `movement-codes.yml`, the append-only ledger, authorizations, and end of day. Currency is the enum `AED` or `BHD`. Scale lives on that enum. Startup stops if a movement code is missing, unknown, or has a direction other than `-1`, `0`, or `1`. Ledger entries are never updated. Balances use value date. A duplicate event id posts nothing. An approved hold reduces available, not ledger. Settlement releases the whole hold. An unknown settlement posts nothing. AED overdraft fees look back to Day 1. There is no BHD fee. Interest is rounded each day, then summed.

## Documents

- `NUMBERS.md` — every constant, and why that value was chosen
- `ARCHITECTURE.md` — what this core does, and what it does not do
- `WORKLOG.md` — real timestamps from the build
- `AMBIGUITIES.md` — places where the statement could be read in more than one way
- `REJECTED.md` — acceptance criteria and approaches that were refused, and why
