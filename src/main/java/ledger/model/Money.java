package ledger.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Money is stored as BigDecimal, never double, so currency fractions stay exact.
 */
public final class Money {

    private final Currency currency;
    private final BigDecimal amount;

    private Money(Currency currency, BigDecimal amount) {
        this.currency = currency;
        this.amount = amount;
    }

    public static Money zero(Currency currency) {
        return of(currency, BigDecimal.ZERO.setScale(currency.scale()));
    }

    public static Money of(Currency currency, String rawAmount) {
        return of(currency, new BigDecimal(rawAmount));
    }

    public static Money of(Currency currency, BigDecimal rawAmount) {
        int scale = currency.scale();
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
    public static Money rounded(Currency currency, BigDecimal rawAmount) {
        return new Money(currency, rawAmount.setScale(currency.scale(), RoundingMode.HALF_UP));
    }

    public Currency currency() {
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
        BigDecimal third = amount.divide(BigDecimal.valueOf(3), currency.scale(), RoundingMode.HALF_UP);
        Money second = new Money(currency, third);
        Money thirdPart = new Money(currency, third);
        Money first = new Money(currency, amount.subtract(third).subtract(third));
        return new Money[] {first, second, thirdPart};
    }

    public String toPlainString() {
        return amount.toPlainString();
    }

    private void requireSameCurrency(Money other) {
        if (currency != other.currency) {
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
        return currency == other.currency && amount.compareTo(other.amount) == 0;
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
