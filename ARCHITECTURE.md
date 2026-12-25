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

A UAE-licensed bank would still need durable storage, idempotent client retries that return the first result, value-date cut-off controls, regulatory reporting, and operational reversal approval. Those are outside this assignment.
