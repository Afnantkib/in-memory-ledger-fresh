package ledger.service;

import ledger.model.Account;
import ledger.model.Currency;
import ledger.model.LedgerEntry;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.AccountRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class EndOfDayService {

    public static final Money OVERDRAFT_FEE = Money.of(Currency.AED, "25.00");
    public static final BigDecimal DAILY_INTEREST_RATE = new BigDecimal("0.0004");
    public static final int FIRST_DAY = 1;
    public static final int LAST_DAY = 6;

    private final AccountRepository accounts;
    private final LedgerService ledgerService;

    public EndOfDayService(AccountRepository accounts, LedgerService ledgerService) {
        this.accounts = accounts;
        this.ledgerService = ledgerService;
    }

    /**
     * A back-valued debit can make an earlier day negative after that day has closed.
     * So each evening we re-check every day from Day 1 through today, oldest first.
     */
    public List<String> assessFees(int today) {
        return ledgerService.withLock(() -> assessFeesUnlocked(today));
    }

    private List<String> assessFeesUnlocked(int today) {
        List<String> assessed = new ArrayList<>();
        for (Account account : accounts.all()) {
            if (account.currency() != Currency.AED) {
                // No BHD overdraft fee is defined, so none is charged.
                continue;
            }
            for (int day = FIRST_DAY; day <= today; day++) {
                if (feeAlreadyCharged(account.id(), day)) {
                    continue;
                }
                Money closing = ledgerService.ledgerBalance(account.id(), day);
                if (closing.isNegative()) {
                    String eventId = "FEE-" + account.id() + "-D" + day;
                    ledgerService.post(eventId, account.id(), MovementCode.FEE, OVERDRAFT_FEE, today, day);
                    assessed.add(account.id() + " fee 25.00 value date Day " + day);
                }
            }
        }
        return assessed;
    }

    /**
     * Interest uses the value-dated closing balances known at the end of Day 6.
     * Each day is rounded first, then the rounded values are added, so the credit matches the sum.
     */
    public Money capitalizeInterest(String accountId) {
        return ledgerService.withLock(() -> capitalizeInterestUnlocked(accountId));
    }

    private Money capitalizeInterestUnlocked(String accountId) {
        Account account = ledgerService.requireAccount(accountId);
        Money total = Money.zero(account.currency());
        for (int day = FIRST_DAY; day <= LAST_DAY; day++) {
            Money closing = ledgerService.ledgerBalance(accountId, day);
            if (!closing.isPositive()) {
                continue;
            }
            Money daily = Money.rounded(account.currency(), closing.amount().multiply(DAILY_INTEREST_RATE));
            total = total.add(daily);
        }
        if (interestAlreadyPosted(accountId)) {
            return total;
        }
        if (total.isPositive()) {
            ledgerService.post(
                    "INTEREST-" + accountId,
                    accountId,
                    MovementCode.INTEREST,
                    total,
                    LAST_DAY,
                    LAST_DAY);
        }
        return total;
    }

    private boolean interestAlreadyPosted(String accountId) {
        for (LedgerEntry entry : ledgerService.ledgerEntries()) {
            if (entry.accountId().equals(accountId) && entry.movementCode() == MovementCode.INTEREST) {
                return true;
            }
        }
        return false;
    }

    public boolean feeAlreadyCharged(String accountId, int day) {
        for (LedgerEntry entry : ledgerService.ledgerEntries()) {
            if (entry.accountId().equals(accountId)
                    && entry.movementCode() == MovementCode.FEE
                    && entry.valueDate() == day) {
                return true;
            }
        }
        return false;
    }
}
