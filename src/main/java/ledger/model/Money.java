package ledger.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Money is stored as BigDecimal, never double, so currency fractions stay exact.
 */
public final class Money {

    public static final String AED = "AED";
    public static final String BHD = "BHD";

    private final String currency;
    private final BigDecimal amount;

    private Money(String currency, BigDecimal amount) {
        this.currency = currency;
        this.amount = amount;
    }

    public static int scaleOf(String currency) {
        if (AED.equals(currency)) {
            return 2;
        }
        if (BHD.equals(currency)) {
            return 3;
        }
        throw new IllegalArgumentException("Unknown currency: " + currency);
    }

    public static Money zero(String currency) {
        return of(currency, BigDecimal.ZERO.setScale(scaleOf(currency)));
    }

    public static Money of(String currency, String rawAmount) {
        return of(currency, new BigDecimal(rawAmount));
    }

    public static Money of(String currency, BigDecimal rawAmount) {
        int scale = scaleOf(currency);
        // Input must already fit the currency. Silent rounding would hide bad events.
        if (rawAmount.stripTrailingZeros().scale() > scale) {
            throw new IllegalArgumentException(
                    "Amount " + rawAmount.toPlainString() + " has more than " + scale + " decimals for " + currency);
        }
        return new Money(currency, rawAmount.setScale(scale, RoundingMode.HALF_UP));
    }

    /**
     * Used after a calculation such as interest, where extra digits must be rounded.
     */
    public static Money rounded(String currency, BigDecimal rawAmount) {
        return new Money(currency, rawAmount.setScale(scaleOf(currency), RoundingMode.HALF_UP));
    }

    public String currency() {
        return currency;
    }

    public BigDecimal amount() {
        return amount;
    }

    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(currency, amount.add(other.amount));
    }

    public Money subtract(Money other) {
        requireSameCurrency(other);
        return new Money(currency, amount.subtract(other.amount));
    }

    public Money negate() {
        return new Money(currency, amount.negate());
    }

    public Money times(int direction) {
        return new Money(currency, amount.multiply(BigDecimal.valueOf(direction)));
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean greaterThanOrEqual(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) >= 0;
    }

    public boolean lessThan(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) < 0;
    }

    /**
     * Split into 3 parts that add back to this amount.
     * The first part takes any leftover fils so we do not lose money.
     */
    public Money[] splitIntoThree() {
        BigDecimal third = amount.divide(BigDecimal.valueOf(3), scaleOf(currency), RoundingMode.HALF_UP);
        Money second = new Money(currency, third);
        Money thirdPart = new Money(currency, third);
        Money first = new Money(currency, amount.subtract(third).subtract(third));
        return new Money[] {first, second, thirdPart};
    }

    public String toPlainString() {
        return amount.toPlainString();
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Currency mismatch: " + currency + " vs " + other.currency);
        }
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof Money other)) {
            return false;
        }
        return currency.equals(other.currency) && amount.compareTo(other.amount) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(currency, amount.stripTrailingZeros());
    }

    @Override
    public String toString() {
        return currency + " " + amount.toPlainString();
    }
}
