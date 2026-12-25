# Work log

Times are Dubai time (UTC+4).

## 2026-12-25 18:50

Started a fresh copy of the in-memory ledger in a new directory. Java 21, Maven, JUnit 5, SnakeYAML. Branch `feature/project-setup`. Setup tests passed: 2 tests, 0 failures.

## 2026-12-25 18:52

Wrote `NUMBERS.md` with the constants already chosen:
- AED 2 decimals, BHD 3 decimals
- `BigDecimal`, not `double`, and not integer minor units. BHD `10.008` is stored as `10.008`
- HALF_UP
- Overdraft fee AED `25.00`, once per account per day. No BHD fee
- Interest `0.04%` per day. Round each day, then sum. One credit on Day 6
- Window Day 1 to Day 6
- E10 split `3.334`, `3.333`, `3.333`
- Hold expiry 7 days after approval. Auth-A on Day 2 expires on Day 9
- Events processed by booked day, input order kept inside a day

## 2026-12-25 18:53

Wrote `ARCHITECTURE.md`. The core stays in memory, append-only, with calculated balances. Replay stays single-threaded. One lock covers authorize, settle, and release. No database, API, UI, force-post, or automatic fee refund.

## 2026-12-25 18:56

Wrote `README.md` with Java 21 and Maven requirements, and the `mvn test` command. Replay run steps will be added when `ReplayRunner` exists.

## 2026-12-25 18:56

Wrote `AMBIGUITIES.md`: event order, fee look-back, interest knowledge, Auth-B, E6, hold expiry, E10 remainder, duplicate ids, and money storage.

## 2026-12-25 18:56

Wrote `REJECTED.md`: criteria 2, 6, 7 and 8, unknown settlement force-post, and why integer minor units were not used.

## 2026-12-25 18:57

Ready to commit project setup, then the documents. Setup tests still pass: 2 tests, 0 failures.

## 2026-12-25 19:07

Started `feature/money`. Added `Money` with `BigDecimal`, AED 2 decimals, BHD 3 decimals, and HALF_UP. Input with too many decimals is rejected. BHD `10.008` is stored as `10.008`. The 3-part split of `10.000` is `3.334`, `3.333`, `3.333`. Tests: 10 run, 0 failures.

## 2026-12-25 19:09

Went back to money. Currency is now an enum, `AED` and `BHD`, instead of a string. Scale lives on the enum. Mixed-currency add is rejected. Tests: 11 run, 0 failures.

## 2026-12-25 19:11

Started `feature/movement-codes`. Added the `MovementCode` enum and `movement-codes.yml`. The loader stops startup on a missing code, unknown code, missing field, or a direction other than `-1`, `0`, or `1`. Tests cover every code in the real file. Tests: 16 run, 0 failures.

## 2026-12-25 19:14

Started `feature/ledger-core`. Kept two stored amounts: ledger and hold. Available is ledger minus hold, not a third stored number. Entries are append-only. Ledger balance uses value date, not booked day. A duplicate event id is rejected and posts nothing. Currency stays the enum. Tests: 19 run, 0 failures.

## 2026-12-25 19:15

Updated `README.md` and `ARCHITECTURE.md` so they say currency is the enum `AED` or `BHD`, with scale on the enum. `NUMBERS.md` already had that.

## 2026-12-25 19:17

Merged `feature/ledger-core` to main. Started `feature/authorization`. An approved hold reduces available, not ledger. Available is ledger minus hold. Auth is approved only if available stays at or above zero. Settlement releases the whole hold and posts the settled amount. Unknown settlement Auth-Z posts nothing. Hold expiry, cancel, and force release stay for a later branch. Tests: 24 run, 0 failures.

## 2026-12-25 19:18

Merged `feature/authorization` to main. Started `feature/end-of-day`. AED overdraft fee is `25.00`, once per account per day, when that day's closing ledger is negative. Each evening looks back from Day 1 through today. There is no BHD fee. Fees are not refunded after a later credit. Interest is `0.04%` per day on a positive closing, rounded each day, then summed. One credit is posted on Day 6. Tests: 29 run, 0 failures.

## 2026-12-25 19:21

Merged `feature/end-of-day` to main. Started `feature/replay`. Events run by booked day, input order kept inside a day. E10 runs on Day 5, before E9. After each day, fees are assessed. Interest is posted at the end of Day 6. Official replay: ACC-001 closings `250.00`, `250.00`, `650.00`, `465.00`, `-230.00`, `390.93`. Day 2 at end of Day 5 before fees is `-370.00`. Three fees value-dated Days 2, 4, and 5. Auth-A settled, Auth-Z rejected, Auth-B declined. ACC-002 final `10.008`. A failed event id can be retried. A reversal of rejected E6 posts nothing. Tests: 36 run, 0 failures.

## 2026-12-25 19:24

Merged `feature/replay` to main. Started `feature/hold-lifecycle`. A hold expires 7 days after approval. Auth-A on Day 2 expires on Day 9. Settlement after expiry needs manual review. Cancel releases once; a repeat posts nothing. Force release needs an approver and a reason. The official 6-day replay does not expire, cancel, or force-release. Tests: 41 run, 0 failures.

## 2026-12-25 19:26

Merged `feature/hold-lifecycle` to main. Started `feature/thread-safety`. One `ReentrantLock` covers authorize, settle, cancel, force release, expiry, end of day, and replay `process`. Check available then place hold, and check hold status then settle or cancel, each happen inside that lock. Replay stays single-threaded. 100 auths of 10 against 100 approve exactly 10. The same event id from 20 threads posts once. Settle and cancel race: exactly one wins. Tests: 44 run, 0 failures.

## 2026-12-25 19:29

Merged `feature/thread-safety` to main. Started `feature/known-limitation`. `KnownLimitationTest` expects that after E9 the three fees caused by E7 are refunded and Day 6 closes at `465.00`. It fails on purpose: fees stay, fee count is 3, Day 6 closes at `390.93`. The other 44 tests pass.

## 2026-12-25 19:35

Merged `feature/known-limitation` to main. Started `feature/docs`. README now has the expected replay numbers and the idempotency rules. Architecture and numbers say ledger and hold are stored, and available is ledger minus hold. Ambiguities record that same choice.

## 2026-12-25 19:39

Merged `feature/docs` to main. Started `feature/review-fixes`. Added tests for reversing a failed E6, reversing declined Auth-B, a reversal amount mismatch, reversing E10, retrying a failed event id, a second interest post, an out-of-window event, Day 3 hold still visible after later settlement, and Day 6 fees plus interest totals `0.93` and `0.008`. Passing tests: 53 run, 0 failures. `KnownLimitationTest` still fails on purpose.

## 2026-12-25 20:42

Started `feature/review-followup`. Public ledger reads and writes now take the same `ReentrantLock`: post, balances, holds, seen event ids. Repositories copy under their own synchronized methods. A concurrent read during authorizations stays consistent. Passing tests: 54 run, 0 failures.

## 2026-12-25 20:43

`process()` now rejects a booked day outside Day 1 to Day 6 and posts nothing. Replay still records those events as errors. Direct Day 7 process leaves ACC-001 at `0.00`. Passing tests: 55 run, 0 failures.

## 2026-12-25 20:43

`process()` now also rejects a value date outside Day 1 to Day 6. A value date of 0 posts nothing. Hold expiry on Day 9 still posts, because that path is outside the official event window. Passing tests: 56 run, 0 failures.

## 2026-12-25 20:43

`reports()` and `errors()` now return copies. Day reports use getters instead of public fields. Official replay still prints ACC-001 `390.93` and ACC-002 `10.008`. Passing tests: 56 run, 0 failures.

## 2026-12-25 20:44

Day report getters now return copies of the fee, authorization, account, and error lists. Clearing a returned list no longer changes the engine. Fee reconstruction reads ledger entries through the locked copy. Official replay still prints ACC-001 `390.93` and ACC-002 `10.008`. Passing tests: 57 run, 0 failures. `KnownLimitationTest` still fails on purpose: 3 fees stay, Day 6 closes at `390.93`.

## 2026-12-25 20:44

README and architecture now say the lock covers end of day and public balance reads. Passing tests: 57 run, 0 failures.

## 2026-12-25 20:44

Docs now say holds are reconstructed from hold status rows, not from the YAML hold column. A declined AUTH still posts an AUTH row, so summing YAML hold directions would count it as a hold. Official Day 5 still shows Auth-B declined and holds `0.00`. Passing tests: 57 run, 0 failures.

## 2026-12-25 20:45

Auth-B is judged after E7 and before Day 5 fees. Before those fees, Day 5 ledger and available are `-155.00`, so Auth-B is already declined. After fees, Day 5 still prints `-230.00`. Passing tests: 58 run, 0 failures.

## 2026-12-25 20:45

The SnakeYAML comment in `pom.xml` now says the file is loaded at startup. Movement-code tests still pass.

## 2026-12-25 20:46

Replay now records a booked day before Day 1 instead of skipping it. Errors found after Day 6, such as a Day 7 event, are copied onto the Day 6 report. Official replay still prints ACC-001 `390.93` and ACC-002 `10.008`. Passing tests: 59 run, 0 failures. `KnownLimitationTest` still fails on purpose.

## 2026-12-25 20:54

Started `feature/duplicate-event-id`. `LedgerService.post` now rejects a duplicate event id, including a direct post after replay. After official replay, posting `E1` again leaves Day 1 at `250.00` and Day 6 at `390.93`. Settlement and E10 still write more than one row for one id. The duplicate test now posts twice. Passing tests: 60 run, 0 failures. `KnownLimitationTest` still fails on purpose. Official replay still prints ACC-001 `390.93` and ACC-002 `10.008`.

## 2026-12-25 21:02

Started `feature/replay-once`. A second `replay` on the same engine is rejected. After the official stream, a second call leaves 6 daily reports, ACC-001 at `390.93`, and ACC-002 at `10.008`. Passing tests: 61 run, 0 failures. Official replay still prints those closings.

## 2026-12-25 21:15

Merged `feature/replay-once` to main. Started `feature/fee-value-date-docs`. AMBIGUITIES, README, and NUMBERS now say the original statement valued a fee on the assessment day, and this ledger follows the later decision: value date is the negative day. Official fees are still booked Day 5 and valued Days 2, 4, and 5. Passing tests: 61 run, 0 failures. Day 6 still closes at `390.93`.

## 2026-12-25 21:17

Merged `feature/fee-value-date-docs` to main. Started `feature/hide-ledger-repositories`. `LedgerService` no longer returns the live ledger or hold repositories. Callers read copies through `ledgerEntries()` and `holdEntries()`. Clearing a returned list does not change stored rows. Passing tests: 61 run, 0 failures. Official replay still prints ACC-001 `390.93` and ACC-002 `10.008`.

## 2026-12-25 21:17

Merged `feature/hide-ledger-repositories` to main. Started `feature/submission-docs`. WORKLOG now records the earlier merges of `feature/review-followup` and `feature/duplicate-event-id`. Architecture now lists the UAE production gaps: durable storage, retries that return the first result, value-date cut-off, AED and BHD controls, audit export, operational approval, and end-of-day reconciliation. The SnakeYAML comment in `ProjectSetupTest` now says the file is loaded at startup. Passing tests: 61 run, 0 failures. Official replay still prints ACC-001 `390.93` and ACC-002 `10.008`.

## 2026-12-25 21:22

Merged `feature/submission-docs` to main. Started `feature/architecture-defense`. `ARCHITECTURE.md` now answers append-only at scale, value-dated entries in a UAE-licensed bank, every authorization ending other than settlement, and the cuts made to stay in scope. Passing tests: 61 run, 0 failures. Official replay still prints ACC-001 `390.93` and ACC-002 `10.008`.

## 2026-12-25 21:31

Started `feature/architecture-enums-yaml`. Architecture now records the enums and `movement-codes.yml`. Currency is `AED` or `BHD`. Movement names live in code. Directions live in YAML and must be `-1`, `0`, or `1`. Hold balances still come from hold status rows, not from the YAML hold column. The architecture PDF is updated with the same points.
