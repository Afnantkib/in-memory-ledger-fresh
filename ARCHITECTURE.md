# Architecture

This is an in-memory ledger core. It is not a bank platform.

## Design

- Accounts, events, ledger entries, and hold status rows live in memory.
- Entries and hold rows are append-only. Old rows are never updated or deleted.
- `LedgerService.post` rejects a duplicate event id. Settlement and E10 may write more than one row for one id.
- Balances are calculated from entries and holds. Nothing stores a running balance.
- Ledger and hold are the stored amounts. Available is ledger minus hold.
- Ledger balance uses value date. Processing order uses booked day, then input order inside that day.
- Money is `BigDecimal` at the currency scale. Currency is the enum `AED` or `BHD`. Scale lives on that enum.
- Movement directions come from `movement-codes.yml`, loaded at startup. Ledger directions drive balances. Hold balances come from hold status rows, because a declined AUTH still posts an AUTH movement.
- One `ReentrantLock` is shared by authorize, settle, cancel, force release, expiry, end of day, and replay `process`. Public balance reads take that same lock.
- Callers read ledger and hold rows through `ledgerEntries()` and `holdEntries()`. Those methods return copies.
- Check available then place hold, and check hold status then settle or release, each happen inside that lock.
- Replay is single-threaded because event order matters. End-of-day fee and interest posting run on that same replay thread.
- One engine runs `replay` once. A second call is rejected, so the daily report stays six days.

## Enums and movement directions

Currency is the enum `AED` or `BHD`. Scale lives on that enum: AED 2 decimals, BHD 3. A string would allow a typo such as `AE D`.

Event types are the enum `CREDIT`, `DEBIT`, `AUTH`, `SETTLE`, `REVERSAL`, and `CREDIT_IN_THREE`. Hold status is the enum `APPROVED`, `DECLINED`, `SETTLED`, `EXPIRED`, `CANCELLED`, and `FORCE_RELEASED`.

Movement names are the enum `CREDIT`, `DEBIT`, `AUTH`, `SETTLE`, `HOLD_RELEASE`, `FEE`, `INTEREST`, `REVERSAL_DR`, and `REVERSAL_CR`. The names live in code. The directions live in `movement-codes.yml`.

Each YAML code has a ledger direction and a hold direction. Each direction must be `-1`, `0`, or `1`. `1` increases that balance, `-1` decreases it, and `0` leaves it unchanged. Startup stops if a code is missing, unknown, or has any other direction.

Ledger balances use the YAML ledger column. Hold balances are rebuilt from hold status rows, not from the YAML hold column. A declined AUTH still posts an AUTH row with hold direction `1`, so summing the YAML hold column would count a declined authorization as a hold.

## Packages

- `model`: Account, Currency, Money, Event, EventType, LedgerEntry, HoldRecord, HoldStatus, MovementCode
- `repo`: AccountRepository, LedgerRepository, HoldRepository
- `service`: LedgerService, AuthorizationService, EndOfDayService, ReplayEngine
- `config`: MovementCodeLoader
- `ReplayRunner`: feeds the official event stream and prints the daily report

## What this core will not do

- No database, API, UI, or persistence.
- No user login, maker-checker workflow, or audit export.
- No force-post of an unknown settlement.
- No automatic fee refund after a reversal.

## Production gaps for a licensed bank

A UAE-licensed bank would still need more than this in-memory core.

- Durable append-only storage. Ledger rows, hold status rows, and accepted event ids must survive a restart. This process keeps them in memory only.
- Idempotent client retries that return the first accepted result. This core rejects a duplicate id and posts nothing. A payment retry usually needs the original outcome.
- Value-date and booked-day cut-off controls on the UAE business calendar, including weekends and public holidays. This assignment uses Day 1 to Day 6 only.
- Currency controls for AED and BHD at their own scales, with HALF_UP rounding that can be reconciled to the fils and the third BHD decimal.
- Regulatory reporting and an audit export of every ledger row, hold row, fee, and interest credit. This core prints a six-day report and keeps no export file.
- Operational approval for reversals, force release, and any force-post of an unknown settlement. Force release already asks for an approver and a reason. A licensed bank would also keep maker-checker and a durable approval record.
- End-of-day controls that reconcile fees and interest before the books close. This core assesses fees each evening and posts one interest credit on Day 6, with no separate control total.

Those items are outside this assignment.

## Append-only at scale

At 100× volume, the first break is the balance read. Every `ledgerBalance` and hold read copies the full list and walks every row for that account. One lock covers those reads and every write, so more volume also queues behind that lock. Replay stays single-threaded.

Unbounded state in this design:
- ledger rows
- hold status rows
- accepted event ids
- replay reports and errors

The cheapest structural change that defers this is a stored running balance per account, updated when a row is appended, while the rows themselves stay append-only. Reads then stop scanning history. Indexing rows by account is the next cheap step. Archiving old days comes later.

## Value-dated entries in production

A value date can change a day that was already printed. E7 is booked on Day 5 and valued on Day 2, so Day 2 becomes negative after Day 2 evening. Fees and interest then follow the restated day.

In a UAE-licensed bank that creates:
- customer statements and available balances that move after the booked day
- fee and interest restatement after a back-valued debit or reversal
- regulatory and management reports whose as-of figures no longer match the earlier close
- an audit need to show booked day, value date, and who allowed the back value

The control to add before going live is a value-date cut-off. After a day is closed and reported, a later value date into that day needs an approved restatement. This assignment has no such cut-off. It only rejects a value date outside Day 1 to Day 6.

## Authorization lifecycle

Other than a matching settlement, an authorization in this model can end in four ways.

- Declined. Available would go below zero. Real case: the card auth is refused. The AUTH row is posted, no hold is kept, and available does not change.
- Expired. Seven days after approval. Real case: the merchant never captured. The hold is released. A later settlement is rejected and needs manual review.
- Cancelled. Real case: the customer or merchant voids the auth. The hold is released once. A second cancel posts nothing.
- Force released. Real case: operations must free the funds when the normal path cannot. An approver and a reason are required. The hold is released.

An approved hold that is never settled stays `APPROVED` until one of those endings. The official 6-day replay does not expire, cancel, or force-release. Auth-B is declined. Auth-Z is an unknown settlement and posts nothing.

## What was cut and why

These cuts keep the assignment in scope. Each one leaves a production risk.

- In-memory only. A restart loses the ledger, holds, and accepted ids.
- No API, UI, or login. Callers can post only through this process.
- A duplicate retry is rejected and does not return the first result. A payment retry cannot confirm the original outcome.
- No fee refund after a reversal. Fees stay after E9. Day 6 closes at `390.93`.
- Unknown settlement is rejected. A card network force-post is not handled.
- Window is Day 1 to Day 6, not a UAE business calendar. Weekends, holidays, and cut-off times are not modelled.
- One lock and single-threaded replay. Correctness is simple. Throughput stays low.
- Balances are recalculated from rows. Correct for this size. Slow as the lists grow.
- `BigDecimal` at currency scale, not integer minor units. Matches the brief. Storage and some bank systems still prefer minor units.
- Hold expiry, cancel, and force release exist, but the official replay does not call them.
- Force release asks for an approver and a reason. There is no maker-checker record.
- Interest is one credit on Day 6. There is no daily interest posting or separate control total.
- No BHD overdraft fee. A BHD account can close negative with no fee.
