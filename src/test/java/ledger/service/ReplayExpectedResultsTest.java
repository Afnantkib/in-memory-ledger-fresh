package ledger.service;

import ledger.model.Currency;
import ledger.model.Event;
import ledger.model.EventType;
import ledger.model.HoldStatus;
import ledger.model.Money;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReplayExpectedResultsTest {

    @Test
    void officialStreamMatchesExpectedClosingsFeesAuthsAndInterest() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());

        assertEquals("250.00", closing(engine, 1, "ACC-001"));
        assertEquals("250.00", closing(engine, 2, "ACC-001"));
        assertEquals("650.00", closing(engine, 3, "ACC-001"));
        assertEquals("465.00", closing(engine, 4, "ACC-001"));
        assertEquals("-230.00", closing(engine, 5, "ACC-001"));
        assertEquals("390.93", closing(engine, 6, "ACC-001"));

        assertEquals(HoldStatus.SETTLED, engine.latestHold("Auth-A").status());
        assertEquals(HoldStatus.DECLINED, engine.latestHold("Auth-B").status());
        assertTrue(engine.errors().stream().anyMatch(error -> error.startsWith("E6:")));

        assertEquals("10.008", closing(engine, 6, "ACC-002"));
    }

    @Test
    void day2BalanceAtEndOfDay5BeforeFeesIsMinus370() {
        ReplayEngine engine = new ReplayEngine();
        List<Event> untilDay5Events = new ArrayList<>();
        for (Event event : ReplayEngine.officialStream()) {
            if (event.bookedDay() <= 5) {
                untilDay5Events.add(event);
            }
        }
        engine.process(find(untilDay5Events, "E1"));
        engine.process(find(untilDay5Events, "E2"));
        engine.process(find(untilDay5Events, "E3"));
        engine.process(find(untilDay5Events, "E4"));
        engine.process(find(untilDay5Events, "E5"));
        engine.process(find(untilDay5Events, "E6"));
        engine.process(find(untilDay5Events, "E7"));

        assertEquals("-370.00", engine.ledgerService().ledgerBalance("ACC-001", 2).toPlainString());
    }

    @Test
    void authBIsDeclinedBeforeDay5Fees() {
        ReplayEngine engine = new ReplayEngine();
        for (Event event : ReplayEngine.officialStream()) {
            if (event.bookedDay() <= 5) {
                engine.process(event);
            }
        }

        assertEquals(HoldStatus.DECLINED, engine.latestHold("Auth-B").status());
        assertEquals("-155.00", engine.ledgerService().ledgerBalance("ACC-001", 5).toPlainString());
        assertEquals("-155.00", engine.ledgerService().availableBalance("ACC-001", 5).toPlainString());
    }

    @Test
    void feesAreValueDatedDays2_4_5() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());

        ReplayEngine.DayReport day5 = engine.reports().get(4);
        assertEquals(3, day5.fees().size());
        assertTrue(day5.fees().get(0).contains("Day 2"));
        assertTrue(day5.fees().get(1).contains("Day 4"));
        assertTrue(day5.fees().get(2).contains("Day 5"));
    }

    @Test
    void duplicateEventPostsNothing() {
        ReplayEngine engine = new ReplayEngine();
        Event e1 = ReplayEngine.officialStream().get(0);
        engine.process(e1);
        engine.process(e1);
        assertEquals("1200.00", engine.ledgerService().ledgerBalance("ACC-001", 1).toPlainString());
        assertTrue(engine.errors().stream().anyMatch(error -> error.contains("duplicate")));
    }

    @Test
    void badInputIsRecordedAndReplayContinues() {
        ReplayEngine engine = new ReplayEngine();
        engine.process(new Event("BAD1", 1, EventType.CREDIT, "ACC-999", Money.of(Currency.AED, "10.00"), 1, null, null));
        engine.process(new Event("BAD2", 1, EventType.CREDIT, "ACC-001", Money.of(Currency.AED, "0.00"), 1, null, null));
        engine.process(ReplayEngine.officialStream().get(0));
        assertEquals("1200.00", engine.ledgerService().ledgerBalance("ACC-001", 1).toPlainString());
        assertEquals(2, engine.errors().size());
    }

    @Test
    void eventCanBeReversedOnlyOnce() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());
        engine.process(new Event("E9B", 6, EventType.REVERSAL, "ACC-001", Money.of(Currency.AED, "620.00"), 2, null, "E7"));
        assertTrue(engine.errors().stream().anyMatch(error -> error.contains("already reversed")));
    }

    @Test
    void reversingRejectedE6PostsNothing() {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());
        String before = closing(engine, 6, "ACC-001");
        engine.process(new Event("E6R", 6, EventType.REVERSAL, "ACC-001", Money.of(Currency.AED, "180.00"), 4, null, "E6"));
        assertEquals(before, engine.ledgerService().ledgerBalance("ACC-001", 6).toPlainString());
        assertTrue(engine.errors().stream().anyMatch(error -> error.contains("E6")));
    }

    private static String closing(ReplayEngine engine, int day, String accountId) {
        for (ReplayEngine.AccountDay account : engine.reports().get(day - 1).accounts()) {
            if (account.accountId().equals(accountId)) {
                return account.closingLedger().toPlainString();
            }
        }
        throw new IllegalStateException("Missing account " + accountId);
    }

    private static Event find(List<Event> events, String id) {
        return events.stream().filter(event -> event.id().equals(id)).findFirst().orElseThrow();
    }
}
