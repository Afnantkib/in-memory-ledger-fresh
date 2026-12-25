package ledger.service;

import ledger.config.MovementCodeLoader;
import ledger.config.MovementDirections;
import ledger.model.Account;
import ledger.model.LedgerEntry;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.AccountRepository;
import ledger.repo.LedgerRepository;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class LedgerService {

    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final Map<MovementCode, MovementDirections> directions;
    private final Set<String> seenEventIds = new HashSet<>();
    private int nextEntryNumber = 1;

    public LedgerService(AccountRepository accounts, LedgerRepository ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.directions = MovementCodeLoader.loadFromClasspath();
    }

    public boolean hasSeenEvent(String eventId) {
        return seenEventIds.contains(eventId);
    }

    /**
     * A duplicate id posts nothing. The caller records the error.
     */
    public boolean rememberEvent(String eventId) {
        return seenEventIds.add(eventId);
    }

    public Account requireAccount(String accountId) {
        Account account = accounts.find(accountId);
        if (account == null) {
            throw new IllegalArgumentException("Unknown account: " + accountId);
        }
        return account;
    }

    public void validateAmount(Account account, Money amount) {
        if (account.currency() != amount.currency()) {
            throw new IllegalArgumentException("Amount currency does not match account " + account.id());
        }
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
    }

    public LedgerEntry post(
            String eventId,
            String accountId,
            MovementCode code,
            Money amount,
            int bookedDay,
            int valueDate) {
        Account account = requireAccount(accountId);
        validateAmount(account, amount);
        LedgerEntry entry = new LedgerEntry(
                "L-" + nextEntryNumber,
                eventId,
                accountId,
                code,
                amount,
                bookedDay,
                valueDate);
        nextEntryNumber++;
        ledger.append(entry);
        return entry;
    }

    /**
     * Ledger balance on a day is the opening balance plus every entry whose value date is on or before that day.
     */
    public Money ledgerBalance(String accountId, int day) {
        Account account = requireAccount(accountId);
        Money balance = account.openingBalance();
        for (LedgerEntry entry : ledger.all()) {
            if (!entry.accountId().equals(accountId)) {
                continue;
            }
            if (entry.valueDate() > day) {
                continue;
            }
            int direction = directions.get(entry.movementCode()).ledger();
            balance = balance.add(entry.amount().times(direction));
        }
        return balance;
    }

    public LedgerRepository ledger() {
        return ledger;
    }

    public Map<MovementCode, MovementDirections> directions() {
        return directions;
    }
}
