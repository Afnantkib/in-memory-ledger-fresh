package ledger.service;

import ledger.model.Account;
import ledger.model.HoldRecord;
import ledger.model.HoldStatus;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.HoldRepository;

public final class AuthorizationService {

    public static final int HOLD_EXPIRY_DAYS = 7;

    private final LedgerService ledgerService;
    private final HoldRepository holds;

    public AuthorizationService(LedgerService ledgerService, HoldRepository holds) {
        this.ledgerService = ledgerService;
        this.holds = holds;
    }

    public HoldRecord authorize(String eventId, String authorizationId, String accountId, Money amount, int day) {
        return ledgerService.withLock(() -> authorizeUnlocked(eventId, authorizationId, accountId, amount, day));
    }

    public void settle(String eventId, String authorizationId, String accountId, Money settleAmount, int bookedDay, int valueDate) {
        ledgerService.withLock(() -> settleUnlocked(eventId, authorizationId, accountId, settleAmount, bookedDay, valueDate));
    }

    public void expireHolds(int today) {
        ledgerService.withLock(() -> expireHoldsUnlocked(today));
    }

    public void cancel(String authorizationId, int day) {
        ledgerService.withLock(() -> cancelUnlocked(authorizationId, day));
    }

    public void forceRelease(String authorizationId, String approver, String reason, int day) {
        ledgerService.withLock(() -> forceReleaseUnlocked(authorizationId, approver, reason, day));
    }

    private HoldRecord authorizeUnlocked(String eventId, String authorizationId, String accountId, Money amount, int day) {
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

    private void settleUnlocked(String eventId, String authorizationId, String accountId, Money settleAmount, int bookedDay, int valueDate) {
        Account account = ledgerService.requireAccount(accountId);
        ledgerService.validateAmount(account, settleAmount);

        HoldRecord latest = ledgerService.latestHold(authorizationId);
        if (latest == null) {
            throw new IllegalArgumentException("Unknown authorization: " + authorizationId);
        }
        if (!latest.accountId().equals(accountId)) {
            throw new IllegalArgumentException("Authorization " + authorizationId + " belongs to another account");
        }
        if (latest.status() == HoldStatus.EXPIRED) {
            throw new IllegalArgumentException(
                    "Authorization " + authorizationId + " expired; settlement needs manual review");
        }
        if (latest.status() != HoldStatus.APPROVED) {
            throw new IllegalArgumentException("Authorization " + authorizationId + " is not an active hold");
        }
        if (settleAmount.amount().compareTo(latest.amount().amount()) > 0) {
            throw new IllegalArgumentException("Settlement is above the hold amount");
        }

        // Check hold status and settle inside the same lock.
        // Two rows share this event id, so open it before the first post.
        ledgerService.startEvent(eventId);
        try {
            holds.append(new HoldRecord(
                    authorizationId, accountId, latest.amount(), HoldStatus.SETTLED, "settled", bookedDay));
            ledgerService.post(eventId, accountId, MovementCode.HOLD_RELEASE, latest.amount(), bookedDay, valueDate);
            ledgerService.post(eventId, accountId, MovementCode.SETTLE, settleAmount, bookedDay, valueDate);
            ledgerService.finishEvent(eventId);
        } catch (RuntimeException ex) {
            ledgerService.abandonEvent(eventId);
            throw ex;
        }
    }

    private void expireHoldsUnlocked(int today) {
        for (HoldRecord latest : ledgerService.latestHoldByAuthorization().values()) {
            if (latest.status() != HoldStatus.APPROVED) {
                continue;
            }
            if (today >= latest.day() + HOLD_EXPIRY_DAYS) {
                release(latest, HoldStatus.EXPIRED, "expired after " + HOLD_EXPIRY_DAYS + " days", today);
            }
        }
    }

    private void cancelUnlocked(String authorizationId, int day) {
        HoldRecord latest = ledgerService.latestHold(authorizationId);
        if (latest == null) {
            throw new IllegalArgumentException("Unknown authorization: " + authorizationId);
        }
        if (latest.status() == HoldStatus.CANCELLED) {
            // A repeated cancel posts nothing.
            return;
        }
        if (latest.status() != HoldStatus.APPROVED) {
            throw new IllegalArgumentException("Authorization " + authorizationId + " is not an active hold");
        }
        release(latest, HoldStatus.CANCELLED, "cancelled", day);
    }

    private void forceReleaseUnlocked(String authorizationId, String approver, String reason, int day) {
        if (approver == null || approver.isBlank() || reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Force release requires an approver and a reason");
        }
        HoldRecord latest = ledgerService.latestHold(authorizationId);
        if (latest == null) {
            throw new IllegalArgumentException("Unknown authorization: " + authorizationId);
        }
        if (latest.status() != HoldStatus.APPROVED) {
            throw new IllegalArgumentException("Authorization " + authorizationId + " is not an active hold");
        }
        release(latest, HoldStatus.FORCE_RELEASED, approver + ": " + reason, day);
    }

    private void release(HoldRecord latest, HoldStatus status, String reason, int day) {
        holds.append(new HoldRecord(
                latest.authorizationId(), latest.accountId(), latest.amount(), status, reason, day));
        ledgerService.post(
                status.name() + "-" + latest.authorizationId(),
                latest.accountId(),
                MovementCode.HOLD_RELEASE,
                latest.amount(),
                day,
                day);
    }
}
