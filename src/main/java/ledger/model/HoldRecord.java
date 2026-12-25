package ledger.model;

/**
 * One step in a hold's status history. A new row is appended; old rows stay.
 */
public final class HoldRecord {

    private final String authorizationId;
    private final String accountId;
    private final Money amount;
    private final HoldStatus status;
    private final String reason;
    private final int day;

    public HoldRecord(
            String authorizationId,
            String accountId,
            Money amount,
            HoldStatus status,
            String reason,
            int day) {
        this.authorizationId = authorizationId;
        this.accountId = accountId;
        this.amount = amount;
        this.status = status;
        this.reason = reason;
        this.day = day;
    }

    public String authorizationId() {
        return authorizationId;
    }

    public String accountId() {
        return accountId;
    }

    public Money amount() {
        return amount;
    }

    public HoldStatus status() {
        return status;
    }

    public String reason() {
        return reason;
    }

    public int day() {
        return day;
    }
}
