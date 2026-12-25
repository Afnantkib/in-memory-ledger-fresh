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
