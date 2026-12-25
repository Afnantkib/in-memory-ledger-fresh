package ledger.repo;

import ledger.model.HoldRecord;

import java.util.ArrayList;
import java.util.List;

public final class HoldRepository {

    private final List<HoldRecord> records = new ArrayList<>();

    public synchronized void append(HoldRecord record) {
        records.add(record);
    }

    public synchronized List<HoldRecord> all() {
        return new ArrayList<>(records);
    }
}
