package ledger.model;

/**
 * The two currencies in this ledger. Scale lives here so AED and BHD cannot be mixed up as strings.
 */
public enum Currency {
    AED(2),
    BHD(3);

    private final int scale;

    Currency(int scale) {
        this.scale = scale;
    }

    public int scale() {
        return scale;
    }
}
