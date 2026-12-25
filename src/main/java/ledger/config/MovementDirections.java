package ledger.config;

/**
 * One YAML row: how this code moves the ledger and the hold.
 */
public final class MovementDirections {

    private final int ledger;
    private final int hold;

    public MovementDirections(int ledger, int hold) {
        this.ledger = ledger;
        this.hold = hold;
    }

    public int ledger() {
        return ledger;
    }

    public int hold() {
        return hold;
    }
}
