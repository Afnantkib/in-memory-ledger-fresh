package ledger.repo;

import ledger.model.LedgerEntry;

import java.util.ArrayList;
import java.util.List;

public final class LedgerRepository {

    private final List<LedgerEntry> entries = new ArrayList<>();

    public synchronized void append(LedgerEntry entry) {
        entries.add(entry);
    }

    public synchronized List<LedgerEntry> all() {
        return new ArrayList<>(entries);
    }
}
