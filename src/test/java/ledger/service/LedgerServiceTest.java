package ledger.service;

import ledger.model.Account;
import ledger.model.Currency;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.AccountRepository;
import ledger.repo.LedgerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LedgerServiceTest {

    private LedgerService service;
    private LedgerRepository ledger;

    @BeforeEach
    void setUp() {
        AccountRepository accounts = new AccountRepository();
        accounts.append(new Account("ACC-001", Currency.AED, Money.of(Currency.AED, "0.00")));
        ledger = new LedgerRepository();
        service = new LedgerService(accounts, ledger);
    }

    @Test
    void entriesAreAppendOnly() {
        service.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "1200.00"), 1, 1);
        service.post("E2", "ACC-001", MovementCode.DEBIT, Money.of(Currency.AED, "950.00"), 1, 1);

        assertEquals(2, ledger.all().size());
        assertEquals("E1", ledger.all().get(0).eventId());
        assertEquals("E2", ledger.all().get(1).eventId());

        ledger.all().clear();
        assertEquals(2, ledger.all().size());
        service.ledgerEntries().clear();
        assertEquals(2, service.ledgerEntries().size());
    }

    @Test
    void balanceUsesValueDateNotBookedDay() {
        service.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "1200.00"), 1, 1);
        service.post("E2", "ACC-001", MovementCode.DEBIT, Money.of(Currency.AED, "950.00"), 1, 1);
        // Booked on day 5, but valued on day 2, so day 1 must ignore it.
        service.post("E7", "ACC-001", MovementCode.DEBIT, Money.of(Currency.AED, "620.00"), 5, 2);

        assertEquals("250.00", service.ledgerBalance("ACC-001", 1).toPlainString());
        assertEquals("-370.00", service.ledgerBalance("ACC-001", 2).toPlainString());
        assertEquals("-370.00", service.ledgerBalance("ACC-001", 5).toPlainString());
    }

    @Test
    void duplicateEventIdIsRejectedAndPostsNothing() {
        service.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "1200.00"), 1, 1);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                service.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "1.00"), 1, 1));
        assertTrue(error.getMessage().contains("Duplicate event id"));
        assertEquals(1, ledger.all().size());
        assertEquals("1200.00", service.ledgerBalance("ACC-001", 1).toPlainString());
    }
}
