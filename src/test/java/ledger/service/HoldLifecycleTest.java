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
import static org.junit.jupiter.api.Assertions.assertTrue;

class HoldLifecycleTest {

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
        ledgerService.post("E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "250.00"), 1, 1);
        authorizationService.authorize("E3", "Auth-A", "ACC-001", Money.of(Currency.AED, "200.00"), 2);
    }

    @Test
    void holdExpiresSevenDaysAfterApproval() {
        authorizationService.expireHolds(8);
        assertEquals(HoldStatus.APPROVED, ledgerService.latestHold("Auth-A").status());

        authorizationService.expireHolds(9);
        assertEquals(HoldStatus.EXPIRED, ledgerService.latestHold("Auth-A").status());
        assertEquals("0.00", ledgerService.holdBalance("ACC-001", 9).toPlainString());
    }

    @Test
    void settlementAfterExpiryIsRejectedForManualReview() {
        authorizationService.expireHolds(9);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                authorizationService.settle("E5", "Auth-A", "ACC-001", Money.of(Currency.AED, "185.00"), 9, 9));
        assertTrue(error.getMessage().contains("manual review"));
    }

    @Test
    void cancelReleasesOnceAndRepeatPostsNothing() {
        authorizationService.cancel("Auth-A", 3);
        int afterFirst = ledger.all().size();
        authorizationService.cancel("Auth-A", 3);
        assertEquals(HoldStatus.CANCELLED, ledgerService.latestHold("Auth-A").status());
        assertEquals(afterFirst, ledger.all().size());
        assertEquals("0.00", ledgerService.holdBalance("ACC-001", 3).toPlainString());
    }

    @Test
    void forceReleaseRequiresApproverAndReason() {
        assertThrows(IllegalArgumentException.class, () ->
                authorizationService.forceRelease("Auth-A", "", "fraud", 3));
        authorizationService.forceRelease("Auth-A", "ops-1", "account closure", 3);
        assertEquals(HoldStatus.FORCE_RELEASED, ledgerService.latestHold("Auth-A").status());
        assertEquals("0.00", ledgerService.holdBalance("ACC-001", 3).toPlainString());
    }

    @Test
    void officialReplayDoesNotExpireCancelOrForceRelease() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());
        assertEquals(HoldStatus.SETTLED, engine.latestHold("Auth-A").status());
        assertEquals(HoldStatus.DECLINED, engine.latestHold("Auth-B").status());
    }
}
