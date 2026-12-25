package ledger.service;

import ledger.model.Account;
import ledger.model.Currency;
import ledger.model.HoldStatus;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.AccountRepository;
import ledger.repo.HoldRepository;
import ledger.repo.LedgerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthorizationServiceTest {

    private LedgerService ledgerService;
    private AuthorizationService authorizationService;
    private LedgerRepository ledger;

    @BeforeEach
    void setUp() {
        AccountRepository accounts = new AccountRepository();
        accounts.append(new Account("ACC-001", Currency.AED, Money.of(Currency.AED, "0.00")));
        ledger = new LedgerRepository();
        HoldRepository holds = new HoldRepository();
        ledgerService = new LedgerService(accounts, ledger, holds);
        authorizationService = new AuthorizationService(ledgerService, holds);
        ledgerService.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "1200.00"), 1, 1);
        ledgerService.post("E2", "ACC-001", MovementCode.DEBIT, Money.of(Currency.AED, "950.00"), 1, 1);
    }

    @Test
    void approvedHoldReducesAvailableButNotLedger() {
        authorizationService.authorize("E3", "Auth-A", "ACC-001", Money.of(Currency.AED, "200.00"), 2);

        assertEquals("250.00", ledgerService.ledgerBalance("ACC-001", 2).toPlainString());
        assertEquals("200.00", ledgerService.holdBalance("ACC-001", 2).toPlainString());
        assertEquals("50.00", ledgerService.availableBalance("ACC-001", 2).toPlainString());
        assertEquals(HoldStatus.APPROVED, ledgerService.latestHold("Auth-A").status());
    }

    @Test
    void declinedHoldNeverBecomesActive() {
        authorizationService.authorize("E8", "Auth-B", "ACC-001", Money.of(Currency.AED, "300.00"), 2);

        assertEquals(HoldStatus.DECLINED, ledgerService.latestHold("Auth-B").status());
        assertEquals("0.00", ledgerService.holdBalance("ACC-001", 2).toPlainString());
        assertEquals("250.00", ledgerService.availableBalance("ACC-001", 2).toPlainString());
    }

    @Test
    void settlementReleasesWholeHoldAndPostsSettledAmount() {
        authorizationService.authorize("E3", "Auth-A", "ACC-001", Money.of(Currency.AED, "200.00"), 2);
        ledgerService.post("E4", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "400.00"), 3, 3);

        authorizationService.settle("E5", "Auth-A", "ACC-001", Money.of(Currency.AED, "185.00"), 4, 4);

        assertEquals(HoldStatus.SETTLED, ledgerService.latestHold("Auth-A").status());
        assertEquals("0.00", ledgerService.holdBalance("ACC-001", 4).toPlainString());
        assertEquals("465.00", ledgerService.ledgerBalance("ACC-001", 4).toPlainString());
        // Day 2 still shows the hold, because settlement happened later.
        assertEquals("200.00", ledgerService.holdBalance("ACC-001", 2).toPlainString());
    }

    @Test
    void unknownSettlementIsRejectedAndPostsNothing() {
        int before = ledger.all().size();
        assertThrows(IllegalArgumentException.class, () ->
                authorizationService.settle("E6", "Auth-Z", "ACC-001", Money.of(Currency.AED, "180.00"), 4, 4));
        assertEquals(before, ledger.all().size());
        assertEquals("250.00", ledgerService.ledgerBalance("ACC-001", 4).toPlainString());
    }

    @Test
    void settlementAboveHoldIsRejected() {
        authorizationService.authorize("E3", "Auth-A", "ACC-001", Money.of(Currency.AED, "200.00"), 2);
        assertThrows(IllegalArgumentException.class, () ->
                authorizationService.settle("E5", "Auth-A", "ACC-001", Money.of(Currency.AED, "200.01"), 4, 4));
        assertEquals(HoldStatus.APPROVED, ledgerService.latestHold("Auth-A").status());
    }
}
