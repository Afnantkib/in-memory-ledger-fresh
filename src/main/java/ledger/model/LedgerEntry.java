package ledger.model;

/**
 * Append-only posting. Balance is always recalculated from these rows.
 */
public final class LedgerEntry {

    private final String entryId;
    private final String eventId;
    private final String accountId;
    private final MovementCode movementCode;
    private final Money amount;
    private final int bookedDay;
    private final int valueDate;

    public LedgerEntry(
            String entryId,
            String eventId,
            String accountId,
            MovementCode movementCode,
            Money amount,
            int bookedDay,
            int valueDate) {
        this.entryId = entryId;
        this.eventId = eventId;
        this.accountId = accountId;
        this.movementCode = movementCode;
        this.amount = amount;
        this.bookedDay = bookedDay;
        this.valueDate = valueDate;
    }

    public String entryId() {
        return entryId;
    }

    public String eventId() {
        return eventId;
    }

    public String accountId() {
        return accountId;
    }

    public MovementCode movementCode() {
        return movementCode;
    }

    public Money amount() {
        return amount;
    }

    public int bookedDay() {
        return bookedDay;
    }

    public int valueDate() {
        return valueDate;
    }
}
