package ledger.service;

import ledger.model.Account;
import ledger.model.Currency;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.AccountRepository;
import ledger.repo.HoldRepository;
import ledger.repo.LedgerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EndOfDayServiceTest {

    private LedgerService ledgerService;
    private EndOfDayService endOfDayService;
    private LedgerRepository ledger;

    @BeforeEach
    void setUp() {
        AccountRepository accounts = new AccountRepository();
        accounts.append(new Account("ACC-001", Currency.AED, Money.of(Currency.AED, "0.00")));
        accounts.append(new Account("ACC-002", Currency.BHD, Money.of(Currency.BHD, "0.000")));
        ledger = new LedgerRepository();
        HoldRepository holds = new HoldRepository();
        ledgerService = new LedgerService(accounts, ledger, holds);
        endOfDayService = new EndOfDayService(accounts, ledgerService);
    }

    @Test
    void chargesAedFeeOncePerNegativeDayAndLooksBack() {
        ledgerService.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "1200.00"), 1, 1);
        ledgerService.post("E2", "ACC-001", MovementCode.DEBIT, Money.of(Currency.AED, "950.00"), 1, 1);
        ledgerService.post("E4", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "400.00"), 3, 3);
        ledgerService.post("E5", "ACC-001", MovementCode.SETTLE, Money.of(Currency.AED, "185.00"), 4, 4);
        ledgerService.post("E7", "ACC-001", MovementCode.DEBIT, Money.of(Currency.AED, "620.00"), 5, 2);

        assertEquals("-370.00", ledgerService.ledgerBalance("ACC-001", 2).toPlainString());

        List<String> fees = endOfDayService.assessFees(5);
        assertEquals(3, fees.size());
        assertTrue(fees.get(0).contains("Day 2"));
        assertTrue(fees.get(1).contains("Day 4"));
        assertTrue(fees.get(2).contains("Day 5"));
        assertEquals("-230.00", ledgerService.ledgerBalance("ACC-001", 5).toPlainString());

        // A second evening must not charge the same days again.
        assertEquals(0, endOfDayService.assessFees(5).size());
    }

    @Test
    void doesNotInventABhdOverdraftFee() {
        ledgerService.post("X1", "ACC-002", MovementCode.DEBIT, Money.of(Currency.BHD, "1.000"), 1, 1);
        assertEquals(0, endOfDayService.assessFees(1).size());
        assertEquals("-1.000", ledgerService.ledgerBalance("ACC-002", 1).toPlainString());
    }

    @Test
    void interestRoundsEachDayThenSums() {
        ledgerService.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "250.00"), 1, 1);
        // Day 1..6 all close at 250.00. 250 * 0.0004 = 0.10 each day, total 0.60.
        Money interest = endOfDayService.capitalizeInterest("ACC-001");
        assertEquals("0.60", interest.toPlainString());
        assertEquals("250.60", ledgerService.ledgerBalance("ACC-001", 6).toPlainString());
    }

    @Test
    void bhdInterestUsesThreeDecimals() {
        ledgerService.post("E10", "ACC-002", MovementCode.CREDIT, Money.of(Currency.BHD, "10.000"), 5, 5);
        // Days 5 and 6: 10.000 * 0.0004 = 0.004 each, total 0.008.
        Money interest = endOfDayService.capitalizeInterest("ACC-002");
        assertEquals("0.008", interest.toPlainString());
        assertEquals("10.008", ledgerService.ledgerBalance("ACC-002", 6).toPlainString());
    }

    @Test
    void feesAreNotRefundedAfterALaterCredit() {
        ledgerService.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "1200.00"), 1, 1);
        ledgerService.post("E2", "ACC-001", MovementCode.DEBIT, Money.of(Currency.AED, "950.00"), 1, 1);
        ledgerService.post("E4", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "400.00"), 3, 3);
        ledgerService.post("E5", "ACC-001", MovementCode.SETTLE, Money.of(Currency.AED, "185.00"), 4, 4);
        ledgerService.post("E7", "ACC-001", MovementCode.DEBIT, Money.of(Currency.AED, "620.00"), 5, 2);
        endOfDayService.assessFees(5);

        ledgerService.post("E9", "ACC-001", MovementCode.REVERSAL_CR, Money.of(Currency.AED, "620.00"), 6, 2);

        int fees = 0;
        for (var entry : ledger.all()) {
            if (entry.movementCode() == MovementCode.FEE) {
                fees++;
            }
        }
        assertEquals(3, fees);
        assertTrue(endOfDayService.feeAlreadyCharged("ACC-001", 2));
    }
}
