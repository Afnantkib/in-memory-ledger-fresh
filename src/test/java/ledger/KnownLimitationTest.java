package ledger;

import ledger.model.MovementCode;
import ledger.service.ReplayEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * This test is meant to fail.
 * After E9 reverses E7, a reader might expect the overdraft fees caused by E7 to be refunded.
 * The ledger has no refund rule: fees stay posted. Do not disable this test and do not make it pass
 * unless a real refund rule is added on purpose.
 */
class KnownLimitationTest {

    @Test
    void afterE9FeesCausedByE7AreRefunded() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());

        long feeCount = engine.ledgerService().ledgerEntries().stream()
                .filter(entry -> entry.movementCode() == MovementCode.FEE)
                .count();

        // Expected by this limitation test: E9 should undo the three fees caused by E7.
        // Actual design: fees are not refunded automatically after a reversal, so feeCount stays 3.
        assertAll(
                () -> assertEquals(0, feeCount),
                () -> assertEquals(
                        "465.00",
                        engine.ledgerService().ledgerBalance("ACC-001", 6).toPlainString()));
    }
}
