package ledger.service;

import ledger.model.Currency;
import ledger.model.Event;
import ledger.model.EventType;
import ledger.model.HoldStatus;
import ledger.model.Money;
import ledger.model.MovementCode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReviewFixesTest {

    @Test
    void reversingFailedSettlementPostsNothing() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());
        engine.process(new Event("RX", 6, EventType.REVERSAL, "ACC-001", Money.of(Currency.AED, "180.00"), 4, null, "E6"));

        assertEquals("390.93", engine.ledgerService().ledgerBalance("ACC-001", 6).toPlainString());
        assertTrue(engine.errors().stream().anyMatch(error -> error.startsWith("RX:")));
    }

    @Test
    void reversingDeclinedAuthPostsNothing() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());
        engine.process(new Event("RB", 6, EventType.REVERSAL, "ACC-001", Money.of(Currency.AED, "90.00"), 5, null, "E8"));

        assertEquals("390.93", engine.ledgerService().ledgerBalance("ACC-001", 6).toPlainString());
        assertTrue(engine.errors().stream().anyMatch(error -> error.contains("cannot be reversed")));
    }

    @Test
    void reversalMustMatchOriginalAmountAndAccount() {
        ReplayEngine engine = new ReplayEngine();
        engine.process(ReplayEngine.officialStream().get(0));
        engine.process(new Event("R1", 1, EventType.REVERSAL, "ACC-001", Money.of(Currency.AED, "1.00"), 1, null, "E1"));

        assertEquals("1200.00", engine.ledgerService().ledgerBalance("ACC-001", 1).toPlainString());
        assertTrue(engine.errors().stream().anyMatch(error -> error.contains("amount does not match")));
    }

    @Test
    void reversingThreePartCreditRemovesTheFullAmount() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());
        engine.process(new Event("R10", 6, EventType.REVERSAL, "ACC-002", Money.of(Currency.BHD, "10.000"), 5, null, "E10"));

        assertEquals("0.008", engine.ledgerService().ledgerBalance("ACC-002", 6).toPlainString());
    }

    @Test
    void failedEventIdCanBeRetried() {
        ReplayEngine engine = new ReplayEngine();
        engine.process(new Event("E1", 1, EventType.CREDIT, "ACC-999", Money.of(Currency.AED, "10.00"), 1, null, null));
        engine.process(ReplayEngine.officialStream().get(0));

        assertEquals("1200.00", engine.ledgerService().ledgerBalance("ACC-001", 1).toPlainString());
    }

    @Test
    void secondInterestPostDoesNothing() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());
        engine.endOfDayService().capitalizeInterest("ACC-001");
        engine.endOfDayService().capitalizeInterest("ACC-002");

        long interestRows = engine.ledgerService().ledgerEntries().stream()
                .filter(entry -> entry.movementCode() == MovementCode.INTEREST)
                .count();
        assertEquals(2, interestRows);
        assertEquals("390.93", engine.ledgerService().ledgerBalance("ACC-001", 6).toPlainString());
        assertEquals("10.008", engine.ledgerService().ledgerBalance("ACC-002", 6).toPlainString());
    }

    @Test
    void outOfWindowEventIsRecorded() {
        ReplayEngine engine = new ReplayEngine();
        List<Event> events = new ArrayList<>(ReplayEngine.officialStream());
        events.add(new Event("E99", 7, EventType.CREDIT, "ACC-001", Money.of(Currency.AED, "1.00"), 7, null, null));
        engine.replay(events);

        assertTrue(engine.errors().stream().anyMatch(error -> error.contains("outside Day 1 to Day 6")));
        assertTrue(engine.reports().get(5).errors().stream().anyMatch(error -> error.contains("E99")));
        assertEquals("390.93", closing(engine, 6, "ACC-001"));
    }

    @Test
    void bookedDayBeforeTheWindowIsRecorded() {
        ReplayEngine engine = new ReplayEngine();
        List<Event> events = new ArrayList<>(ReplayEngine.officialStream());
        events.add(new Event("E0", 0, EventType.CREDIT, "ACC-001", Money.of(Currency.AED, "1.00"), 1, null, null));
        engine.replay(events);

        assertTrue(engine.errors().stream().anyMatch(error -> error.startsWith("E0:")));
        assertTrue(engine.reports().get(0).errors().stream().anyMatch(error -> error.startsWith("E0:")));
        assertEquals("250.00", closing(engine, 1, "ACC-001"));
        assertEquals("390.93", closing(engine, 6, "ACC-001"));
    }

    @Test
    void directProcessRejectsDayOutsideTheWindow() {
        ReplayEngine engine = new ReplayEngine();
        engine.process(new Event("E99", 7, EventType.CREDIT, "ACC-001", Money.of(Currency.AED, "1.00"), 7, null, null));

        assertEquals("0.00", engine.ledgerService().ledgerBalance("ACC-001", 6).toPlainString());
        assertTrue(engine.errors().stream().anyMatch(error -> error.contains("outside Day 1 to Day 6")));
        assertEquals(0, engine.ledgerService().ledgerEntries().size());
    }

    @Test
    void valueDateOutsideTheWindowPostsNothing() {
        ReplayEngine engine = new ReplayEngine();
        engine.process(new Event("E0", 1, EventType.CREDIT, "ACC-001", Money.of(Currency.AED, "10.00"), 0, null, null));

        assertEquals("0.00", engine.ledgerService().ledgerBalance("ACC-001", 1).toPlainString());
        assertTrue(engine.errors().stream().anyMatch(error -> error.contains("value date")));
        assertEquals(0, engine.ledgerService().ledgerEntries().size());
    }

    @Test
    void day3HoldRemainsVisibleAfterLaterSettlement() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());

        assertEquals("200.00", engine.ledgerService().holdBalance("ACC-001", 3).toPlainString());
        assertEquals("0.00", engine.ledgerService().holdBalance("ACC-001", 4).toPlainString());
        assertEquals(HoldStatus.SETTLED, engine.latestHold("Auth-A").status());
    }

    @Test
    void directPostAfterReplayRejectsDuplicateEventId() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                engine.ledgerService().post(
                        "E1", "ACC-001", MovementCode.CREDIT, Money.of(Currency.AED, "1.00"), 1, 1));
        assertTrue(error.getMessage().contains("Duplicate event id"));
        assertEquals("250.00", engine.ledgerService().ledgerBalance("ACC-001", 1).toPlainString());
        assertEquals("390.93", engine.ledgerService().ledgerBalance("ACC-001", 6).toPlainString());
        assertEquals(17, engine.ledgerService().ledgerEntries().size());
    }

    @Test
    void secondReplayOnTheSameEngineIsRejected() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());

        IllegalStateException error = assertThrows(IllegalStateException.class, () ->
                engine.replay(ReplayEngine.officialStream()));
        assertTrue(error.getMessage().contains("already ran"));
        assertEquals(6, engine.reports().size());
        assertEquals("390.93", closing(engine, 6, "ACC-001"));
        assertEquals("10.008", closing(engine, 6, "ACC-002"));
    }

    @Test
    void reportCopiesCannotChangeEngineState() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());

        engine.reports().get(4).fees().clear();
        engine.reports().clear();
        engine.errors().clear();

        assertEquals(3, engine.reports().get(4).fees().size());
        assertEquals(6, engine.reports().size());
        assertTrue(engine.errors().stream().anyMatch(error -> error.startsWith("E6:")));
        assertEquals("390.93", closing(engine, 6, "ACC-001"));
        assertEquals("10.008", closing(engine, 6, "ACC-002"));
    }

    @Test
    void day6StillShowsTheThreeFees() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());

        assertEquals(3, engine.reports().get(5).feesStillPosted().size());
        assertEquals("0.93", interestTotal(engine, "ACC-001"));
        assertEquals("0.008", interestTotal(engine, "ACC-002"));
    }

    private static String closing(ReplayEngine engine, int day, String accountId) {
        for (ReplayEngine.AccountDay account : engine.reports().get(day - 1).accounts()) {
            if (account.accountId().equals(accountId)) {
                return account.closingLedger().toPlainString();
            }
        }
        throw new IllegalStateException("Missing account " + accountId);
    }

    private static String interestTotal(ReplayEngine engine, String accountId) {
        return engine.ledgerService().ledgerEntries().stream()
                .filter(entry -> entry.accountId().equals(accountId) && entry.movementCode() == MovementCode.INTEREST)
                .findFirst()
                .orElseThrow()
                .amount()
                .toPlainString();
    }
}
