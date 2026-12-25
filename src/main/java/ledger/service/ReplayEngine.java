package ledger.service;

import ledger.model.Account;
import ledger.model.Currency;
import ledger.model.Event;
import ledger.model.EventType;
import ledger.model.HoldRecord;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.AccountRepository;
import ledger.repo.HoldRepository;
import ledger.repo.LedgerRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Single-threaded replay. Event order matters, so this class does not start worker threads.
 */
public final class ReplayEngine {

    private final AccountRepository accounts = new AccountRepository();
    private final LedgerRepository ledger = new LedgerRepository();
    private final HoldRepository holds = new HoldRepository();
    private final LedgerService ledgerService;
    private final AuthorizationService authorizationService;
    private final EndOfDayService endOfDayService;

    private final Map<String, Event> acceptedEvents = new HashMap<>();
    private final Set<String> reversedEventIds = new HashSet<>();
    private final List<String> errors = new ArrayList<>();
    private final List<DayReport> reports = new ArrayList<>();
    private final Map<Integer, List<String>> feesByDay = new HashMap<>();
    private boolean replayed;

    public ReplayEngine() {
        accounts.append(new Account("ACC-001", Currency.AED, Money.of(Currency.AED, "0.00")));
        accounts.append(new Account("ACC-002", Currency.BHD, Money.of(Currency.BHD, "0.000")));
        ledgerService = new LedgerService(accounts, ledger, holds);
        authorizationService = new AuthorizationService(ledgerService, holds);
        endOfDayService = new EndOfDayService(accounts, ledgerService);
    }

    public void replay(List<Event> inputEvents) {
        if (replayed) {
            throw new IllegalStateException("Replay already ran on this engine");
        }
        replayed = true;
        List<Event> ordered = orderByBookedDay(inputEvents);
        int index = 0;
        for (int day = EndOfDayService.FIRST_DAY; day <= EndOfDayService.LAST_DAY; day++) {
            while (index < ordered.size() && ordered.get(index).bookedDay() < day) {
                process(ordered.get(index));
                index++;
            }
            while (index < ordered.size() && ordered.get(index).bookedDay() == day) {
                process(ordered.get(index));
                index++;
            }
            List<String> fees = endOfDayService.assessFees(day);
            feesByDay.put(day, fees);
            if (day == EndOfDayService.LAST_DAY) {
                for (Account account : accounts.all()) {
                    endOfDayService.capitalizeInterest(account.id());
                }
            }
            reports.add(snapshot(day));
        }
        while (index < ordered.size()) {
            process(ordered.get(index));
            index++;
        }
        if (!reports.isEmpty()) {
            DayReport last = reports.get(reports.size() - 1);
            last.errors.clear();
            last.errors.addAll(errors);
        }
    }

    public void process(Event event) {
        ledgerService.withLock(() -> processUnlocked(event));
    }

    private void processUnlocked(Event event) {
        if (ledgerService.hasSeenEvent(event.id())) {
            errors.add(event.id() + ": duplicate event id, nothing posted");
            return;
        }
        if (event.bookedDay() < EndOfDayService.FIRST_DAY || event.bookedDay() > EndOfDayService.LAST_DAY) {
            errors.add(event.id() + ": booked day " + event.bookedDay() + " is outside Day 1 to Day 6");
            return;
        }
        if (event.valueDate() < EndOfDayService.FIRST_DAY || event.valueDate() > EndOfDayService.LAST_DAY) {
            errors.add(event.id() + ": value date " + event.valueDate() + " is outside Day 1 to Day 6");
            return;
        }
        try {
            Account account = ledgerService.requireAccount(event.accountId());
            if (event.amount() != null) {
                ledgerService.validateAmount(account, event.amount());
            }
            // Settlement and E10 post more than one row for the same id.
            ledgerService.startEvent(event.id());
            apply(event);
            // Remember the id only after a successful post, so a failed first try can be retried.
            acceptedEvents.put(event.id(), event);
            ledgerService.finishEvent(event.id());
        } catch (RuntimeException ex) {
            ledgerService.abandonEvent(event.id());
            errors.add(event.id() + ": " + ex.getMessage());
        }
    }

    public List<DayReport> reports() {
        return new ArrayList<>(reports);
    }

    public List<String> errors() {
        return new ArrayList<>(errors);
    }

    public LedgerService ledgerService() {
        return ledgerService;
    }

    public EndOfDayService endOfDayService() {
        return endOfDayService;
    }

    public HoldRecord latestHold(String authorizationId) {
        return ledgerService.latestHold(authorizationId);
    }

    private void apply(Event event) {
        switch (event.type()) {
            case CREDIT -> ledgerService.post(
                    event.id(), event.accountId(), MovementCode.CREDIT, event.amount(), event.bookedDay(), event.valueDate());
            case DEBIT -> ledgerService.post(
                    event.id(), event.accountId(), MovementCode.DEBIT, event.amount(), event.bookedDay(), event.valueDate());
            case AUTH -> authorizationService.authorize(
                    event.id(), event.authorizationId(), event.accountId(), event.amount(), event.bookedDay());
            case SETTLE -> authorizationService.settle(
                    event.id(),
                    event.authorizationId(),
                    event.accountId(),
                    event.amount(),
                    event.bookedDay(),
                    event.valueDate());
            case REVERSAL -> reverse(event);
            case CREDIT_IN_THREE -> postThreeCredits(event);
        }
    }

    private void reverse(Event event) {
        Event original = acceptedEvents.get(event.reversalOfEventId());
        if (original == null) {
            throw new IllegalArgumentException("Cannot reverse unknown or unposted event " + event.reversalOfEventId());
        }
        if (!canReverse(original)) {
            throw new IllegalArgumentException("Event " + original.id() + " cannot be reversed");
        }
        if (!original.accountId().equals(event.accountId())) {
            throw new IllegalArgumentException("Reversal account does not match event " + original.id());
        }
        if (original.amount().amount().compareTo(event.amount().amount()) != 0) {
            throw new IllegalArgumentException("Reversal amount does not match event " + original.id());
        }
        if (reversedEventIds.contains(original.id())) {
            throw new IllegalArgumentException("Event " + original.id() + " was already reversed");
        }
        MovementCode code = originalMovesMoneyOut(original) ? MovementCode.REVERSAL_CR : MovementCode.REVERSAL_DR;
        ledgerService.post(
                event.id(), event.accountId(), code, event.amount(), event.bookedDay(), event.valueDate());
        reversedEventIds.add(original.id());
    }

    private boolean canReverse(Event original) {
        return original.type() == EventType.CREDIT
                || original.type() == EventType.DEBIT
                || original.type() == EventType.SETTLE
                || original.type() == EventType.CREDIT_IN_THREE;
    }

    private boolean originalMovesMoneyOut(Event original) {
        return original.type() == EventType.DEBIT || original.type() == EventType.SETTLE;
    }

    private void postThreeCredits(Event event) {
        Money[] parts = event.amount().splitIntoThree();
        for (Money part : parts) {
            ledgerService.post(
                    event.id(),
                    event.accountId(),
                    MovementCode.CREDIT,
                    part,
                    event.bookedDay(),
                    event.valueDate());
        }
    }

    /**
     * Booked day decides when the event is processed. Input order is kept inside a day.
     * Value date decides which day's balance the posting changes.
     */
    private List<Event> orderByBookedDay(List<Event> inputEvents) {
        List<Event> ordered = new ArrayList<>(inputEvents);
        ordered.sort(Comparator.comparingInt(Event::bookedDay));
        return ordered;
    }

    private DayReport snapshot(int day) {
        DayReport report = new DayReport(day);
        report.errors.addAll(errors);
        report.fees.addAll(feesByDay.getOrDefault(day, List.of()));
        report.feesStillPosted.addAll(feesStillPosted(day));
        for (Account account : accounts.all()) {
            AccountDay view = new AccountDay();
            view.accountId = account.id();
            view.closingLedger = ledgerService.ledgerBalance(account.id(), day);
            view.holds = ledgerService.holdBalance(account.id(), day);
            view.available = ledgerService.availableBalance(account.id(), day);
            report.accounts.add(view);
        }
        for (HoldRecord hold : ledgerService.holdStatusAsOf(day).values()) {
            report.authorizations.add(hold.authorizationId() + " " + hold.status() + " (" + hold.reason() + ")");
        }
        return report;
    }

    public static final class DayReport {
        private final int day;
        private final List<AccountDay> accounts = new ArrayList<>();
        private final List<String> fees = new ArrayList<>();
        private final List<String> feesStillPosted = new ArrayList<>();
        private final List<String> authorizations = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

        public DayReport(int day) {
            this.day = day;
        }

        public int day() {
            return day;
        }

        public List<AccountDay> accounts() {
            return new ArrayList<>(accounts);
        }

        public List<String> fees() {
            return new ArrayList<>(fees);
        }

        public List<String> feesStillPosted() {
            return new ArrayList<>(feesStillPosted);
        }

        public List<String> authorizations() {
            return new ArrayList<>(authorizations);
        }

        public List<String> errors() {
            return new ArrayList<>(errors);
        }
    }

    public static final class AccountDay {
        private String accountId;
        private Money closingLedger;
        private Money holds;
        private Money available;

        public String accountId() {
            return accountId;
        }

        public Money closingLedger() {
            return closingLedger;
        }

        public Money holds() {
            return holds;
        }

        public Money available() {
            return available;
        }
    }

    private List<String> feesStillPosted(int day) {
        List<String> posted = new ArrayList<>();
        for (var entry : ledgerService.ledgerEntries()) {
            if (entry.movementCode() == MovementCode.FEE && entry.valueDate() <= day) {
                posted.add(entry.accountId() + " fee " + entry.amount().toPlainString()
                        + " value date Day " + entry.valueDate());
            }
        }
        return posted;
    }

    public static List<Event> officialStream() {
        List<Event> events = new ArrayList<>();
        events.add(event("E1", 1, EventType.CREDIT, "ACC-001", "1200.00", 1, null, null));
        events.add(event("E2", 1, EventType.DEBIT, "ACC-001", "950.00", 1, null, null));
        events.add(event("E3", 2, EventType.AUTH, "ACC-001", "200.00", 2, "Auth-A", null));
        events.add(event("E4", 3, EventType.CREDIT, "ACC-001", "400.00", 3, null, null));
        events.add(event("E5", 4, EventType.SETTLE, "ACC-001", "185.00", 4, "Auth-A", null));
        events.add(event("E6", 4, EventType.SETTLE, "ACC-001", "180.00", 4, "Auth-Z", null));
        events.add(event("E7", 5, EventType.DEBIT, "ACC-001", "620.00", 2, null, null));
        events.add(event("E8", 5, EventType.AUTH, "ACC-001", "90.00", 5, "Auth-B", null));
        events.add(event("E9", 6, EventType.REVERSAL, "ACC-001", "620.00", 2, null, "E7"));
        events.add(event("E10", 5, EventType.CREDIT_IN_THREE, "ACC-002", "10.000", 5, null, null));
        return events;
    }

    private static Event event(
            String id,
            int booked,
            EventType type,
            String account,
            String amount,
            int valueDate,
            String authId,
            String reversalOf) {
        Currency currency = account.equals("ACC-002") ? Currency.BHD : Currency.AED;
        return new Event(id, booked, type, account, Money.of(currency, amount), valueDate, authId, reversalOf);
    }
}
