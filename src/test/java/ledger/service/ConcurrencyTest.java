package ledger.service;

import ledger.model.Account;
import ledger.model.Currency;
import ledger.model.Event;
import ledger.model.EventType;
import ledger.model.HoldStatus;
import ledger.model.Money;
import ledger.model.MovementCode;
import ledger.repo.AccountRepository;
import ledger.repo.HoldRepository;
import ledger.repo.LedgerRepository;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrencyTest {

    @Test
    void oneHundredAuthorizationsOfTenAgainstBalanceOneHundredApproveExactlyTen() throws Exception {
        AccountRepository accounts = new AccountRepository();
        accounts.append(new Account("ACC-001", Currency.AED, Money.of(Currency.AED, "0.00")));
        HoldRepository holds = new HoldRepository();
        LedgerService ledgerService = new LedgerService(accounts, new LedgerRepository(), holds);
        AuthorizationService authorizationService = new AuthorizationService(ledgerService, holds);
        ledgerService.post("SEED", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "100.00"), 1, 1);

        int threads = 100;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger approved = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            int n = i;
            pool.submit(() -> {
                try {
                    start.await();
                    HoldStatus status = authorizationService.authorize(
                            "AUTH-" + n, "Auth-" + n, "ACC-001", Money.of(Currency.AED, "10.00"), 1).status();
                    if (status == HoldStatus.APPROVED) {
                        approved.incrementAndGet();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(10, approved.get());
        assertEquals("0.00", ledgerService.availableBalance("ACC-001", 1).toPlainString());
    }

    @Test
    void balanceReadsDuringAuthorizationsStayConsistent() throws Exception {
        AccountRepository accounts = new AccountRepository();
        accounts.append(new Account("ACC-001", Currency.AED, Money.of(Currency.AED, "0.00")));
        HoldRepository holds = new HoldRepository();
        LedgerService ledgerService = new LedgerService(accounts, new LedgerRepository(), holds);
        AuthorizationService authorizationService = new AuthorizationService(ledgerService, holds);
        ledgerService.post("SEED", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "100.00"), 1, 1);

        int writers = 20;
        int readers = 20;
        ExecutorService pool = Executors.newFixedThreadPool(writers + readers);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(writers + readers);

        for (int i = 0; i < writers; i++) {
            int n = i;
            pool.submit(() -> {
                try {
                    start.await();
                    authorizationService.authorize(
                            "AUTH-" + n, "Auth-" + n, "ACC-001", Money.of(Currency.AED, "10.00"), 1);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        for (int i = 0; i < readers; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    ledgerService.ledgerBalance("ACC-001", 1);
                    ledgerService.holdBalance("ACC-001", 1);
                    ledgerService.availableBalance("ACC-001", 1);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals("100.00", ledgerService.ledgerBalance("ACC-001", 1).toPlainString());
        assertEquals("100.00", ledgerService.holdBalance("ACC-001", 1).toPlainString());
        assertEquals("0.00", ledgerService.availableBalance("ACC-001", 1).toPlainString());
    }

    @Test
    void sameEventIdFromTwentyThreadsPostsOnce() throws Exception {
        ReplayEngine engine = new ReplayEngine();
        Event event = new Event("E-DUP", 1, EventType.CREDIT, "ACC-001", Money.of(Currency.AED, "50.00"), 1, null, null);

        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    engine.process(event);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals("50.00", engine.ledgerService().ledgerBalance("ACC-001", 1).toPlainString());
        assertEquals(1, engine.ledgerService().ledgerEntries().size());
    }

    @Test
    void settleAndCancelRaceLetsExactlyOneWin() throws Exception {
        AccountRepository accounts = new AccountRepository();
        accounts.append(new Account("ACC-001", Currency.AED, Money.of(Currency.AED, "0.00")));
        HoldRepository holds = new HoldRepository();
        LedgerService ledgerService = new LedgerService(accounts, new LedgerRepository(), holds);
        AuthorizationService authorizationService = new AuthorizationService(ledgerService, holds);
        ledgerService.post("SEED", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "250.00"), 1, 1);
        authorizationService.authorize("E3", "Auth-A", "ACC-001", Money.of(Currency.AED, "200.00"), 2);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();

        results.add(pool.submit(() -> {
            start.await();
            try {
                authorizationService.settle("E5", "Auth-A", "ACC-001", Money.of(Currency.AED, "185.00"), 4, 4);
                return true;
            } catch (RuntimeException ex) {
                return false;
            }
        }));
        results.add(pool.submit(() -> {
            start.await();
            try {
                authorizationService.cancel("Auth-A", 4);
                return ledgerService.latestHold("Auth-A").status() == HoldStatus.CANCELLED;
            } catch (RuntimeException ex) {
                return false;
            }
        }));

        start.countDown();
        boolean first = results.get(0).get(5, TimeUnit.SECONDS);
        boolean second = results.get(1).get(5, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertEquals(1, (first ? 1 : 0) + (second ? 1 : 0));
        HoldStatus status = ledgerService.latestHold("Auth-A").status();
        assertTrue(status == HoldStatus.SETTLED || status == HoldStatus.CANCELLED);
        assertEquals("0.00", ledgerService.holdBalance("ACC-001", 4).toPlainString());
    }
}
