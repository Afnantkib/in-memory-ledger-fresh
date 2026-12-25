package ledger.model;

/**
 * Incoming event. The record is never changed after it is created.
 */
public final class Event {

    private final String id;
    private final int bookedDay;
    private final EventType type;
    private final String accountId;
    private final Money amount;
    private final int valueDate;
    private final String authorizationId;
    private final String reversalOfEventId;

    public Event(
            String id,
            int bookedDay,
            EventType type,
            String accountId,
            Money amount,
            int valueDate,
            String authorizationId,
            String reversalOfEventId) {
        this.id = id;
        this.bookedDay = bookedDay;
        this.type = type;
        this.accountId = accountId;
        this.amount = amount;
        this.valueDate = valueDate;
        this.authorizationId = authorizationId;
        this.reversalOfEventId = reversalOfEventId;
    }

    public String id() {
        return id;
    }

    public int bookedDay() {
        return bookedDay;
    }

    public EventType type() {
        return type;
    }

    public String accountId() {
        return accountId;
    }

    public Money amount() {
        return amount;
    }

    public int valueDate() {
        return valueDate;
    }

    public String authorizationId() {
        return authorizationId;
    }

    public String reversalOfEventId() {
        return reversalOfEventId;
    }
}
