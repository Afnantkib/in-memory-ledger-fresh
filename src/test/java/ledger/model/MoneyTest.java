package ledger.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoneyTest {

    @Test
    void aedKeepsTwoDecimals() {
        Money money = Money.of(Currency.AED, "10.5");
        assertEquals("10.50", money.toPlainString());
        assertEquals(Currency.AED, money.currency());
    }

    @Test
    void bhdKeepsThreeDecimals() {
        Money money = Money.of(Currency.BHD, "10.5");
        assertEquals("10.500", money.toPlainString());
        assertEquals(Currency.BHD, money.currency());
    }

    @Test
    void storesBhdAtCurrencyScaleNotMinorUnits() {
        Money money = Money.of(Currency.BHD, "10.008");
        assertEquals("10.008", money.toPlainString());
    }

    @Test
    void rejectsTooManyDecimalsInsteadOfRoundingInput() {
        assertThrows(IllegalArgumentException.class, () -> Money.of(Currency.AED, "1.001"));
        assertThrows(IllegalArgumentException.class, () -> Money.of(Currency.BHD, "1.0001"));
    }

    @Test
    void halfUpRoundsInterestStyleAmounts() {
        // 0.165 to 2 decimals is the midpoint case: HALF_UP goes away from zero to 0.17.
        Money rounded = Money.rounded(Currency.AED, new BigDecimal("0.165"));
        assertEquals("0.17", rounded.toPlainString());
    }

    @Test
    void halfUpRoundsBhdInterestStyleAmounts() {
        Money rounded = Money.rounded(Currency.BHD, new BigDecimal("0.0045"));
        assertEquals("0.005", rounded.toPlainString());
    }

    @Test
    void threePartSplitSumsToOriginalAndPutsRemainderFirst() {
        Money total = Money.of(Currency.BHD, "10.000");
        Money[] parts = total.splitIntoThree();

        assertEquals("3.334", parts[0].toPlainString());
        assertEquals("3.333", parts[1].toPlainString());
        assertEquals("3.333", parts[2].toPlainString());
        assertEquals(total, parts[0].add(parts[1]).add(parts[2]));
    }

    @Test
    void addAndSubtractStayInCurrencyScale() {
        Money left = Money.of(Currency.AED, "250.00");
        Money right = Money.of(Currency.AED, "25.00");
        assertEquals("225.00", left.subtract(right).toPlainString());
        assertTrue(left.greaterThanOrEqual(right));
    }

    @Test
    void rejectsMixedCurrencies() {
        Money aed = Money.of(Currency.AED, "1.00");
        Money bhd = Money.of(Currency.BHD, "1.000");
        assertThrows(IllegalArgumentException.class, () -> aed.add(bhd));
    }
}
