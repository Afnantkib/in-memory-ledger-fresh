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

The suite checks Java 21, SnakeYAML, `Money`, `movement-codes.yml`, the append-only ledger, authorizations, end of day, the official replay, hold lifecycle, thread safety, and review cases. Currency is the enum `AED` or `BHD`. Scale lives on that enum. Startup stops if a movement code is missing, unknown, or has a direction other than `-1`, `0`, or `1`. Ledger entries are never updated. Balances use value date. A duplicate event id posts nothing. An approved hold reduces available, not ledger. Settlement releases the whole hold. An unknown settlement posts nothing. AED overdraft fees look back to Day 1. There is no BHD fee. Interest is rounded each day, then summed.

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

The report prints, for each day, closing ledger, holds, available, fees assessed that evening, fees still posted, authorization states, and errors. One engine runs `replay` once. A second call is rejected.

## Replay rules

- Events are processed by booked day. Input order is kept inside a day.
- One engine runs the six-day replay once. Create a new engine to replay again.
- A posting changes balances from its value date.
- E10 is booked on Day 5, so it runs before E9 on Day 6.
- After each day's events, overdraft fees are assessed. Interest is posted at the end of Day 6.
- A fee is booked on the assessment day and valued on the negative day. The original statement used the assessment day as the value date; this ledger follows the later decision.
- On Day 5, Auth-B is judged after E7 and before that evening's fees. Available is already negative, so Auth-B is declined either way.
- Hold expiry, cancel, and force release are available, but the official 6-day replay does not call them.
- One lock covers authorize, settle, cancel, force release, expiry, end of day, and replay `process`. Public balance reads take that same lock. Replay itself stays single-threaded.
- Balances are calculated from entries. Nothing stores a running balance.
- Ledger and hold rows are read as copies. Callers cannot append through the service repositories.
- Ledger and hold are stored. Available is ledger minus hold.
- Ledger balances use the YAML ledger directions. Holds are reconstructed from hold status rows, not from the YAML hold column. A declined AUTH still posts an AUTH row.

## Expected replay results

ACC-001 closings: `250.00`, `250.00`, `650.00`, `465.00`, `-230.00`, `390.93`.
Day 2 at the end of Day 5, before fees: `-370.00`.
Three fees, value dated Days 2, 4, and 5.
Auth-A settled. Auth-Z rejected. Auth-B declined.
ACC-001 interest `0.93`. ACC-002 interest `0.008`. ACC-002 final `10.008`.

## Idempotency

A successful event id is accepted once. If the same id comes in again, nothing new is posted. Replay records a duplicate error. `LedgerService.post` also rejects a duplicate id, including a direct call after replay.

A retry does not return the first result. It only refuses to post again.

A failed event does not keep its id, so the same id can be sent again after a fix.

Other repeats:
- An event can be reversed only once.
- An overdraft fee is charged at most once per account per day.
- A second cancel does nothing.
- Interest is posted once at the end of Day 6. A second call posts nothing.

## Documents

- `NUMBERS.md` — every constant, and why that value was chosen
- `ARCHITECTURE.md` — what this core does, what it does not do, enums, YAML movement directions, scale, value dates, authorization endings, and the cuts made to stay in scope
- `WORKLOG.md` — real timestamps from the build
- `AMBIGUITIES.md` — places where the statement could be read in more than one way
- `REJECTED.md` — acceptance criteria and approaches that were refused, and why
