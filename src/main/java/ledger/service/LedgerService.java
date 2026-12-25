package ledger.service;

import ledger.config.MovementCodeLoader;
import ledger.config.MovementDirections;
import ledger.model.Account;
import ledger.model.HoldRecord;
import ledger.model.HoldStatus;
import ledger.model.LedgerEntry;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.AccountRepository;
import ledger.repo.HoldRepository;
import ledger.repo.LedgerRepository;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

public final class LedgerService {

    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final HoldRepository holds;
    private final Map<MovementCode, MovementDirections> directions;
    private final Set<String> seenEventIds = new HashSet<>();
    private final ReentrantLock lock = new ReentrantLock();
    private int nextEntryNumber = 1;
    private String openEventId;
    private int openEventDepth;

    /**
     * One lock for every read or write of ledger state.
     * Reentrant so a locked authorize can still call locked balance methods.
     */
    public <T> T withLock(Supplier<T> action) {
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    public void withLock(Runnable action) {
        withLock(() -> {
            action.run();
            return null;
        });
    }

    public LedgerService(AccountRepository accounts, LedgerRepository ledger) {
        this(accounts, ledger, new HoldRepository());
    }

    public LedgerService(AccountRepository accounts, LedgerRepository ledger, HoldRepository holds) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.holds = holds;
        this.directions = MovementCodeLoader.loadFromClasspath();
    }

    public boolean hasSeenEvent(String eventId) {
        return withLock(() -> seenEventIds.contains(eventId));
    }

    /**
     * A duplicate id posts nothing. The caller records the error.
     */
    public boolean rememberEvent(String eventId) {
        return withLock(() -> seenEventIds.add(eventId));
    }

    /**
     * Settlement writes two rows, and E10 writes three, for one event id.
     * Open the id first so those rows are not treated as duplicates of each other.
     */
    public void startEvent(String eventId) {
        withLock(() -> startEventUnlocked(eventId));
    }

    public void finishEvent(String eventId) {
        withLock(() -> finishEventUnlocked(eventId));
    }

    public void abandonEvent(String eventId) {
        withLock(() -> abandonEventUnlocked(eventId));
    }

    private void startEventUnlocked(String eventId) {
        rejectDuplicateUnlocked(eventId);
        if (openEventId == null) {
            openEventId = eventId;
        } else if (!openEventId.equals(eventId)) {
            throw new IllegalStateException("Event " + openEventId + " is still open");
        }
        openEventDepth++;
    }

    private void finishEventUnlocked(String eventId) {
        if (openEventDepth == 0 || !eventId.equals(openEventId)) {
            throw new IllegalStateException("Event " + eventId + " is not open");
        }
        openEventDepth--;
        if (openEventDepth == 0) {
            seenEventIds.add(eventId);
            openEventId = null;
        }
    }

    private void abandonEventUnlocked(String eventId) {
        if (openEventDepth == 0 || !eventId.equals(openEventId)) {
            return;
        }
        openEventDepth--;
        if (openEventDepth == 0) {
            openEventId = null;
        }
    }

    private void rejectDuplicateUnlocked(String eventId) {
        if (seenEventIds.contains(eventId)) {
            throw new IllegalArgumentException("Duplicate event id " + eventId + ", nothing posted");
        }
    }

    public Account requireAccount(String accountId) {
        return withLock(() -> requireAccountUnlocked(accountId));
    }

    private Account requireAccountUnlocked(String accountId) {
        Account account = accounts.find(accountId);
        if (account == null) {
            throw new IllegalArgumentException("Unknown account: " + accountId);
        }
        return account;
    }

    public void validateAmount(Account account, Money amount) {
        withLock(() -> validateAmountUnlocked(account, amount));
    }

    private void validateAmountUnlocked(Account account, Money amount) {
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
        return withLock(() -> postUnlocked(eventId, accountId, code, amount, bookedDay, valueDate));
    }

    private LedgerEntry postUnlocked(
            String eventId,
            String accountId,
            MovementCode code,
            Money amount,
            int bookedDay,
            int valueDate) {
        rejectDuplicateUnlocked(eventId);
        Account account = requireAccountUnlocked(accountId);
        validateAmountUnlocked(account, amount);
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
        // A direct post is one complete event. An open event waits for finishEvent.
        if (!eventId.equals(openEventId)) {
            seenEventIds.add(eventId);
        }
        return entry;
    }

    /**
     * Ledger balance on a day is the opening balance plus every entry whose value date is on or before that day.
     */
    public Money ledgerBalance(String accountId, int day) {
        return withLock(() -> ledgerBalanceUnlocked(accountId, day));
    }

    private Money ledgerBalanceUnlocked(String accountId, int day) {
        Account account = requireAccountUnlocked(accountId);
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

    /**
     * Active holds on a day are authorizations whose latest status on or before that day is APPROVED.
     * A later settlement must not erase the hold from an earlier day's reconstruction.
     */
    public Money holdBalance(String accountId, int day) {
        return withLock(() -> holdBalanceUnlocked(accountId, day));
    }

    private Money holdBalanceUnlocked(String accountId, int day) {
        Account account = requireAccountUnlocked(accountId);
        Money holdsTotal = Money.zero(account.currency());
        for (HoldRecord asOf : holdStatusAsOfUnlocked(day).values()) {
            if (!asOf.accountId().equals(accountId)) {
                continue;
            }
            if (asOf.status() != HoldStatus.APPROVED) {
                continue;
            }
            holdsTotal = holdsTotal.add(asOf.amount());
        }
        return holdsTotal;
    }

    public Map<String, HoldRecord> holdStatusAsOf(int day) {
        return withLock(() -> holdStatusAsOfUnlocked(day));
    }

    private Map<String, HoldRecord> holdStatusAsOfUnlocked(int day) {
        Map<String, HoldRecord> latest = new LinkedHashMap<>();
        for (HoldRecord record : holds.all()) {
            if (record.day() <= day) {
                latest.put(record.authorizationId(), record);
            }
        }
        return latest;
    }

    public Money availableBalance(String accountId, int day) {
        return withLock(() -> ledgerBalanceUnlocked(accountId, day).subtract(holdBalanceUnlocked(accountId, day)));
    }

    public HoldRecord latestHold(String authorizationId) {
        return withLock(() -> latestHoldByAuthorizationUnlocked().get(authorizationId));
    }

    public Map<String, HoldRecord> latestHoldByAuthorization() {
        return withLock(this::latestHoldByAuthorizationUnlocked);
    }

    private Map<String, HoldRecord> latestHoldByAuthorizationUnlocked() {
        Map<String, HoldRecord> latest = new LinkedHashMap<>();
        for (HoldRecord record : holds.all()) {
            latest.put(record.authorizationId(), record);
        }
        return latest;
    }

    public List<LedgerEntry> ledgerEntries() {
        return withLock(ledger::all);
    }

    public LedgerRepository ledger() {
        return ledger;
    }

    public HoldRepository holds() {
        return holds;
    }

    public Map<MovementCode, MovementDirections> directions() {
        return directions;
    }
}
