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

The suite checks Java 21, SnakeYAML, `Money`, `movement-codes.yml`, the append-only ledger, authorizations, end of day, the official replay, hold lifecycle, and thread safety. Currency is the enum `AED` or `BHD`. Scale lives on that enum. Startup stops if a movement code is missing, unknown, or has a direction other than `-1`, `0`, or `1`. Ledger entries are never updated. Balances use value date. A duplicate event id posts nothing. An approved hold reduces available, not ledger. Settlement releases the whole hold. An unknown settlement posts nothing. AED overdraft fees look back to Day 1. There is no BHD fee. Interest is rounded each day, then summed.

`KnownLimitationTest` is supposed to fail. After E9, it expects the three fees caused by E7 to be refunded. This ledger has no refund rule, so the fees stay. Every other test should pass. To run only the passing tests:

```bash
mvn -Dtest='!KnownLimitationTest' test
```

## Run the replay

```bash
mvn -q -DskipTests compile
mvn -q -DincludeScope=runtime dependency:build-classpath -Dmdep.outputFile=target/cp.txt
java -cp "target/classes:$(cat target/cp.txt)" ledger.ReplayRunner
```

The report prints, for each day, closing ledger, holds, available, fees assessed that evening, fees still posted, authorization states, and errors.

## Replay rules

- Events are processed by booked day. Input order is kept inside a day.
- A posting changes balances from its value date.
- E10 is booked on Day 5, so it runs before E9 on Day 6.
- After each day's events, overdraft fees are assessed. Interest is posted at the end of Day 6.
- Hold expiry, cancel, and force release are available, but the official 6-day replay does not call them.
- One lock covers authorize, settle, cancel, force release, expiry, and replay `process`. Replay itself stays single-threaded.
- Balances are calculated from entries. Nothing stores a running balance.

## Documents

- `NUMBERS.md` — every constant, and why that value was chosen
- `ARCHITECTURE.md` — what this core does, and what it does not do
- `WORKLOG.md` — real timestamps from the build
- `AMBIGUITIES.md` — places where the statement could be read in more than one way
- `REJECTED.md` — acceptance criteria and approaches that were refused, and why
