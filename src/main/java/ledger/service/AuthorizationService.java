package ledger.service;

import ledger.model.Account;
import ledger.model.HoldRecord;
import ledger.model.HoldStatus;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.HoldRepository;

public final class AuthorizationService {

    private final LedgerService ledgerService;
    private final HoldRepository holds;

    public AuthorizationService(LedgerService ledgerService, HoldRepository holds) {
        this.ledgerService = ledgerService;
        this.holds = holds;
    }

    public HoldRecord authorize(String eventId, String authorizationId, String accountId, Money amount, int day) {
        Account account = ledgerService.requireAccount(accountId);
        ledgerService.validateAmount(account, amount);

        if (ledgerService.latestHold(authorizationId) != null) {
            throw new IllegalArgumentException("Authorization already exists: " + authorizationId);
        }

        // Check available and place the hold together so two auths cannot both spend the same money.
        Money availableAfterHold = ledgerService.availableBalance(accountId, day).subtract(amount);
        if (availableAfterHold.isNegative()) {
            HoldRecord declined = new HoldRecord(
                    authorizationId, accountId, amount, HoldStatus.DECLINED, "insufficient available balance", day);
            holds.append(declined);
            ledgerService.post(eventId, accountId, MovementCode.AUTH, amount, day, day);
            return declined;
        }

        HoldRecord approved = new HoldRecord(
                authorizationId, accountId, amount, HoldStatus.APPROVED, "approved", day);
        holds.append(approved);
        ledgerService.post(eventId, accountId, MovementCode.AUTH, amount, day, day);
        return approved;
    }

    public void settle(String eventId, String authorizationId, String accountId, Money settleAmount, int bookedDay, int valueDate) {
        Account account = ledgerService.requireAccount(accountId);
        ledgerService.validateAmount(account, settleAmount);

        HoldRecord latest = ledgerService.latestHold(authorizationId);
        if (latest == null) {
            throw new IllegalArgumentException("Unknown authorization: " + authorizationId);
        }
        if (!latest.accountId().equals(accountId)) {
            throw new IllegalArgumentException("Authorization " + authorizationId + " belongs to another account");
        }
        if (latest.status() != HoldStatus.APPROVED) {
            throw new IllegalArgumentException("Authorization " + authorizationId + " is not an active hold");
        }
        if (settleAmount.amount().compareTo(latest.amount().amount()) > 0) {
            throw new IllegalArgumentException("Settlement is above the hold amount");
        }

        holds.append(new HoldRecord(
                authorizationId, accountId, latest.amount(), HoldStatus.SETTLED, "settled", bookedDay));
        ledgerService.post(eventId, accountId, MovementCode.HOLD_RELEASE, latest.amount(), bookedDay, valueDate);
        ledgerService.post(eventId, accountId, MovementCode.SETTLE, settleAmount, bookedDay, valueDate);
    }
}
